package com.smartbiz.core.inventory;

import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import com.smartbiz.core.inventory.dto.InventoryOverviewResponse;
import com.smartbiz.core.inventory.dto.InventoryTransactionResponse;
import com.smartbiz.core.inventory.dto.StockAdjustmentRequest;
import com.smartbiz.core.inventory.dto.StockMovementRequest;
import com.smartbiz.core.product.ProductService;
import com.smartbiz.core.product.dto.ProductResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final ProductService productService;

    public InventoryService(
            ProductRepository productRepository,
            InventoryTransactionRepository transactionRepository,
            UserRepository userRepository,
            ProductService productService
    ) {
        this.productRepository = productRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.productService = productService;
    }

    @Transactional(readOnly = true)
    public InventoryOverviewResponse getInventoryOverview(
            UUID businessId,
            String search,
            UUID categoryId,
            Boolean lowStockOnly,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        return getInventoryOverview(businessId, search, categoryId, lowStockOnly, page, size, sortBy, sortDir, true);
    }

    @Transactional(readOnly = true)
    public InventoryOverviewResponse getInventoryOverview(
            UUID businessId,
            String search,
            UUID categoryId,
            Boolean lowStockOnly,
            int page,
            int size,
            String sortBy,
            String sortDir,
            boolean includeCost
    ) {
        List<Product> activeProducts = productRepository.findAllByBusinessIdAndActiveTrueOrderByNameAsc(businessId);

        long totalActiveProducts = activeProducts.size();
        long lowStockCount = activeProducts.stream().filter(Product::isLowStock).count();
        long outOfStockCount = activeProducts.stream().filter(p -> p.getStockQuantity() == 0).count();
        long totalUnitsOnHand = activeProducts.stream().mapToLong(Product::getStockQuantity).sum();

        BigDecimal totalSellingValue = BigDecimal.ZERO;
        BigDecimal totalCostValue = includeCost ? BigDecimal.ZERO : null;
        for (Product product : activeProducts) {
            BigDecimal qty = BigDecimal.valueOf(product.getStockQuantity());
            totalSellingValue = totalSellingValue.add(product.getUnitPrice().multiply(qty));
            if (includeCost && product.getCostPrice() != null) {
                totalCostValue = totalCostValue.add(product.getCostPrice().multiply(qty));
            }
        }

        PageResponse<ProductResponse> pagedProducts = productService.listProducts(
                businessId,
                search,
                categoryId,
                true,
                lowStockOnly,
                page,
                size,
                sortBy,
                sortDir,
                includeCost
        );

        return new InventoryOverviewResponse(
                totalActiveProducts,
                lowStockCount,
                outOfStockCount,
                totalUnitsOnHand,
                totalSellingValue.setScale(2, RoundingMode.HALF_UP),
                totalCostValue != null ? totalCostValue.setScale(2, RoundingMode.HALF_UP) : null,
                pagedProducts
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryTransactionResponse> listTransactions(
            UUID businessId,
            UUID productId,
            InventoryTransactionType type,
            String fromRaw,
            String toRaw,
            int page,
            int size
    ) {
        Instant fromInstant = parseDateBound(fromRaw, false);
        Instant toInstant = parseDateBound(toRaw, true);

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<InventoryTransaction> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (productId != null) {
                predicates.add(cb.equal(root.get("productId"), productId));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("transactionType"), type));
            }
            if (fromInstant != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromInstant));
            }
            if (toInstant != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toInstant));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<InventoryTransaction> txPage = transactionRepository.findAll(spec, pageable);
        List<InventoryTransaction> transactions = txPage.getContent();

        Set<UUID> productIds = transactions.stream()
                .map(InventoryTransaction::getProductId)
                .collect(Collectors.toSet());
        Set<UUID> userIds = transactions.stream()
                .map(InventoryTransaction::getPerformedByUserId)
                .collect(Collectors.toSet());

        Map<UUID, Product> productsById = productRepository.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<UUID, String> userNamesById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));

        Page<InventoryTransactionResponse> mapped = txPage.map(tx -> toResponse(
                tx,
                productsById.get(tx.getProductId()),
                userNamesById.get(tx.getPerformedByUserId())
        ));
        return PageResponse.from(mapped);
    }

    @Transactional
    public InventoryTransactionResponse stockIn(UUID businessId, UUID actorUserId, StockMovementRequest request) {
        Product product = lockActiveProduct(businessId, request.productId());
        int previousQuantity = product.getStockQuantity();
        int newQuantity;
        try {
            newQuantity = Math.addExact(previousQuantity, request.quantity());
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Stock quantity exceeds maximum supported limit.");
        }

        product.setStockQuantity(newQuantity);
        productRepository.save(product);

        return saveAndMapTransaction(
                businessId,
                product,
                actorUserId,
                InventoryTransactionType.STOCK_IN,
                request.quantity(),
                previousQuantity,
                newQuantity,
                request.reason(),
                defaultReferenceType(request.referenceType(), "MANUAL_STOCK_IN"),
                request.referenceId()
        );
    }

    @Transactional
    public InventoryTransactionResponse stockOut(UUID businessId, UUID actorUserId, StockMovementRequest request) {
        Product product = lockActiveProduct(businessId, request.productId());
        int previousQuantity = product.getStockQuantity();

        if (previousQuantity < request.quantity()) {
            throw new ConflictException(
                    "Insufficient stock for product '%s'. Available: %d, requested: %d."
                            .formatted(product.getName(), previousQuantity, request.quantity())
            );
        }

        int newQuantity = previousQuantity - request.quantity();
        product.setStockQuantity(newQuantity);
        productRepository.save(product);

        return saveAndMapTransaction(
                businessId,
                product,
                actorUserId,
                InventoryTransactionType.STOCK_OUT,
                -request.quantity(),
                previousQuantity,
                newQuantity,
                request.reason(),
                defaultReferenceType(request.referenceType(), "MANUAL_STOCK_OUT"),
                request.referenceId()
        );
    }

    @Transactional
    public InventoryTransactionResponse adjustStock(UUID businessId, UUID actorUserId, StockAdjustmentRequest request) {
        Product product = lockActiveProduct(businessId, request.productId());
        int previousQuantity = product.getStockQuantity();
        int newQuantity = request.newQuantity();

        if (newQuantity == previousQuantity) {
            throw new BadRequestException("New quantity must differ from the current stock quantity.");
        }

        int delta = newQuantity - previousQuantity;
        product.setStockQuantity(newQuantity);
        productRepository.save(product);

        return saveAndMapTransaction(
                businessId,
                product,
                actorUserId,
                InventoryTransactionType.ADJUSTMENT,
                delta,
                previousQuantity,
                newQuantity,
                request.reason(),
                defaultReferenceType(request.referenceType(), "MANUAL_ADJUSTMENT"),
                request.referenceId()
        );
    }

    private Product lockActiveProduct(UUID businessId, UUID productId) {
        Product product = productRepository.findByIdAndBusinessIdForUpdate(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));
        if (!product.isActive()) {
            throw new ConflictException("Cannot update inventory for an inactive product.");
        }
        return product;
    }

    private InventoryTransactionResponse saveAndMapTransaction(
            UUID businessId,
            Product product,
            UUID actorUserId,
            InventoryTransactionType type,
            int quantityDelta,
            int previousQuantity,
            int newQuantity,
            String reason,
            String referenceType,
            UUID referenceId
    ) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setBusinessId(businessId);
        tx.setProductId(product.getId());
        tx.setPerformedByUserId(actorUserId);
        tx.setTransactionType(type);
        tx.setQuantityDelta(quantityDelta);
        tx.setPreviousQuantity(previousQuantity);
        tx.setBalanceAfter(newQuantity);
        tx.setNote(reason.trim());
        tx.setReferenceType(referenceType);
        tx.setReferenceId(referenceId);

        tx = transactionRepository.save(tx);
        String actorName = userRepository.findById(actorUserId).map(User::getFullName).orElse(null);
        return toResponse(tx, product, actorName);
    }

    private InventoryTransactionResponse toResponse(
            InventoryTransaction tx,
            Product product,
            String actorName
    ) {
        return new InventoryTransactionResponse(
                tx.getId(),
                tx.getProductId(),
                product != null ? product.getName() : null,
                product != null ? product.getSku() : null,
                tx.getTransactionType(),
                Math.abs(tx.getQuantityDelta()),
                tx.getQuantityDelta(),
                tx.getPreviousQuantity(),
                tx.getBalanceAfter(),
                tx.getNote(),
                tx.getReferenceType(),
                tx.getReferenceId(),
                tx.getPerformedByUserId(),
                actorName,
                tx.getCreatedAt()
        );
    }

    private String defaultReferenceType(String provided, String fallback) {
        if (provided == null || provided.isBlank()) {
            return fallback;
        }
        return provided.trim();
    }

    private Instant parseDateBound(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            if (trimmed.length() == 10) {
                LocalDate date = LocalDate.parse(trimmed);
                return endOfDay
                        ? date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minus(1, ChronoUnit.MICROS)
                        : date.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("Invalid date format. Expected ISO-8601 date (YYYY-MM-DD) or timestamp.");
        }
    }
}
