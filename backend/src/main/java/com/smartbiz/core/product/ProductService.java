package com.smartbiz.core.product;

import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Category;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import com.smartbiz.core.product.dto.CreateProductRequest;
import com.smartbiz.core.product.dto.ProductResponse;
import com.smartbiz.core.product.dto.UpdateProductRequest;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final InventoryTransactionRepository inventoryTransactionRepository;
    private final BusinessRepository businessRepository;

    public ProductService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            InventoryTransactionRepository inventoryTransactionRepository,
            BusinessRepository businessRepository
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.inventoryTransactionRepository = inventoryTransactionRepository;
        this.businessRepository = businessRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listProducts(
            UUID businessId,
            String search,
            UUID categoryId,
            Boolean active,
            Boolean lowStockOnly,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        return listProducts(businessId, search, categoryId, active, lowStockOnly, page, size, sortBy, sortDir, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listProducts(
            UUID businessId,
            String search,
            UUID categoryId,
            Boolean active,
            Boolean lowStockOnly,
            int page,
            int size,
            String sortBy,
            String sortDir,
            boolean includeCost
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        String sortField = resolveSortField(sortBy);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, sortField));

        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (Boolean.TRUE.equals(lowStockOnly)) {
                predicates.add(cb.lessThanOrEqualTo(root.get("stockQuantity"), root.get("reorderLevel")));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("barcode"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Map<UUID, String> categoryNames = categoryRepository.findAllByBusinessIdOrderByNameAsc(businessId)
                .stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));

        Page<ProductResponse> mapped = productRepository.findAll(spec, pageable)
                .map(product -> toResponse(product, categoryNames.get(product.getCategoryId()), includeCost));
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(UUID businessId, UUID productId) {
        return getProduct(businessId, productId, true);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(UUID businessId, UUID productId, boolean includeCost) {
        Product product = productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));
        return toResponse(product, resolveCategoryName(businessId, product.getCategoryId()), includeCost);
    }

    @Transactional
    public ProductResponse createProduct(UUID businessId, UUID actorUserId, CreateProductRequest request) {
        lockBusinessForIdentifierGeneration(businessId);
        String normalizedSku = request.sku().trim();
        String normalizedBarcode = trimToNull(request.barcode());

        if (productRepository.existsByBusinessIdAndSkuIgnoreCase(businessId, normalizedSku)) {
            throw new ConflictException("A product with this SKU already exists in your business.");
        }
        if (normalizedBarcode != null
                && productRepository.existsByBusinessIdAndBarcodeIgnoreCase(businessId, normalizedBarcode)) {
            throw new ConflictException("A product with this barcode already exists in your business.");
        }

        Category category = validateCategoryAssignment(businessId, request.categoryId(), null);

        int initialStock = request.stockQuantity() != null ? request.stockQuantity() : 0;
        int threshold = request.lowStockThreshold() != null ? request.lowStockThreshold() : 5;
        String unit = request.unit() != null && !request.unit().isBlank()
                ? request.unit().trim().toUpperCase(Locale.ROOT)
                : "PCS";

        Product product = new Product();
        product.setBusinessId(businessId);
        product.setCategoryId(category != null ? category.getId() : null);
        product.setName(request.name().trim());
        product.setDescription(trimToNull(request.description()));
        product.setSku(normalizedSku);
        product.setBarcode(normalizedBarcode);
        product.setCostPrice(scaleMoney(request.costPrice()));
        product.setUnitPrice(scaleMoney(request.sellingPrice()));
        product.setTaxRatePercent(request.taxRatePercent() != null
                ? scaleMoney(request.taxRatePercent())
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        product.setTaxInclusive(Boolean.TRUE.equals(request.taxInclusive()));
        product.setStockQuantity(initialStock);
        product.setReorderLevel(threshold);
        product.setUnit(unit);
        product.setActive(true);
        product.setArchived(false);

        product = productRepository.save(product);

        if (initialStock > 0) {
            InventoryTransaction tx = new InventoryTransaction();
            tx.setBusinessId(businessId);
            tx.setProductId(product.getId());
            tx.setPerformedByUserId(actorUserId);
            tx.setTransactionType(InventoryTransactionType.STOCK_IN);
            tx.setPreviousQuantity(0);
            tx.setQuantityDelta(initialStock);
            tx.setBalanceAfter(initialStock);
            tx.setReferenceType("PRODUCT_CREATION");
            tx.setReferenceId(product.getId());
            tx.setNote("Initial stock recorded on product creation");
            inventoryTransactionRepository.save(tx);
        }

        return toResponse(product, category != null ? category.getName() : null);
    }

    @Transactional
    public ProductResponse updateProduct(UUID businessId, UUID productId, UpdateProductRequest request) {
        lockBusinessForIdentifierGeneration(businessId);
        Product product = productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        String normalizedSku = request.sku().trim();
        String normalizedBarcode = trimToNull(request.barcode());

        if (productRepository.existsByBusinessIdAndSkuIgnoreCaseAndIdNot(businessId, normalizedSku, productId)) {
            throw new ConflictException("A product with this SKU already exists in your business.");
        }
        if (normalizedBarcode != null
                && productRepository.existsByBusinessIdAndBarcodeIgnoreCaseAndIdNot(
                        businessId, normalizedBarcode, productId)) {
            throw new ConflictException("A product with this barcode already exists in your business.");
        }

        Category category = validateCategoryAssignment(businessId, request.categoryId(), product.getCategoryId());

        product.setCategoryId(category != null ? category.getId() : null);
        product.setName(request.name().trim());
        product.setDescription(trimToNull(request.description()));
        product.setSku(normalizedSku);
        product.setBarcode(normalizedBarcode);
        product.setCostPrice(scaleMoney(request.costPrice()));
        product.setUnitPrice(scaleMoney(request.sellingPrice()));
        if (request.lowStockThreshold() != null) {
            product.setReorderLevel(request.lowStockThreshold());
        }
        if (request.unit() != null && !request.unit().isBlank()) {
            product.setUnit(request.unit().trim().toUpperCase(Locale.ROOT));
        }
        if (request.taxRatePercent() != null) {
            product.setTaxRatePercent(scaleMoney(request.taxRatePercent()));
        }
        if (request.taxInclusive() != null) {
            product.setTaxInclusive(request.taxInclusive());
        }
        if (request.active() != null) {
            product.setActive(request.active());
            product.setArchived(!request.active());
        }

        product = productRepository.save(product);
        return toResponse(product, category != null ? category.getName() : null);
    }

    @Transactional
    public ProductResponse deactivateProduct(UUID businessId, UUID productId) {
        Product product = productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        if (product.isActive()) {
            product.setActive(false);
            product.setArchived(true);
            product = productRepository.save(product);
        }
        return toResponse(product, resolveCategoryName(businessId, product.getCategoryId()));
    }

    private void lockBusinessForIdentifierGeneration(UUID businessId) {
        businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
    }

    private Category validateCategoryAssignment(UUID businessId, UUID requestedCategoryId, UUID currentCategoryId) {
        if (requestedCategoryId == null) {
            return null;
        }
        Category category = categoryRepository.findByIdAndBusinessId(requestedCategoryId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));
        boolean unchangedCategory = requestedCategoryId.equals(currentCategoryId);
        if (!category.isActive() && !unchangedCategory) {
            throw new ConflictException("Cannot assign product to an inactive category.");
        }
        return category;
    }

    private String resolveCategoryName(UUID businessId, UUID categoryId) {
        if (categoryId == null) {
            return null;
        }
        return categoryRepository.findByIdAndBusinessId(categoryId, businessId)
                .map(Category::getName)
                .orElse(null);
    }

    private ProductResponse toResponse(Product product, String categoryName) {
        return toResponse(product, categoryName, true);
    }

    private ProductResponse toResponse(Product product, String categoryName, boolean includeCost) {
        return new ProductResponse(
                product.getId(),
                product.getCategoryId(),
                categoryName,
                product.getName(),
                product.getDescription(),
                product.getSku(),
                product.getBarcode(),
                includeCost ? product.getCostPrice() : null,
                product.getUnitPrice(),
                product.getTaxRatePercent(),
                product.isTaxInclusive(),
                product.getStockQuantity(),
                product.getReorderLevel(),
                product.isLowStock(),
                product.getUnit(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    private String resolveSortField(String sortBy) {
        if (sortBy == null) {
            return "name";
        }
        return switch (sortBy) {
            case "sku" -> "sku";
            case "sellingPrice", "unitPrice" -> "unitPrice";
            case "stockQuantity" -> "stockQuantity";
            case "createdAt" -> "createdAt";
            case "updatedAt" -> "updatedAt";
            default -> "name";
        };
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return value != null ? value.setScale(2, RoundingMode.HALF_UP) : null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
