package com.smartbiz.core.billing;

import com.smartbiz.core.billing.dto.CancelInvoiceRequest;
import com.smartbiz.core.billing.dto.CheckoutLineItemRequest;
import com.smartbiz.core.billing.dto.CheckoutRequest;
import com.smartbiz.core.billing.dto.InitialPaymentRequest;
import com.smartbiz.core.billing.dto.InvoiceItemResponse;
import com.smartbiz.core.billing.dto.InvoiceResponse;
import com.smartbiz.core.billing.dto.PaymentResponse;
import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.DateFilterUtils;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.Customer;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentStatus;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.SupplyType;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CustomerRepository;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.InvoiceItemRepository;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.PaymentRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BillingService {

    private final BusinessRepository businessRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final PaymentRepository paymentRepository;
    private final InventoryTransactionRepository inventoryTransactionRepository;
    private final UserRepository userRepository;
    private final TaxCalculator taxCalculator;
    private final InvoicePdfGenerator pdfGenerator;

    public BillingService(
            BusinessRepository businessRepository,
            CustomerRepository customerRepository,
            ProductRepository productRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            PaymentRepository paymentRepository,
            InventoryTransactionRepository inventoryTransactionRepository,
            UserRepository userRepository,
            TaxCalculator taxCalculator,
            InvoicePdfGenerator pdfGenerator
    ) {
        this.businessRepository = businessRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.paymentRepository = paymentRepository;
        this.inventoryTransactionRepository = inventoryTransactionRepository;
        this.userRepository = userRepository;
        this.taxCalculator = taxCalculator;
        this.pdfGenerator = pdfGenerator;
    }

    @Transactional
    public InvoiceResponse posCheckout(
            UUID businessId,
            UUID actorUserId,
            Role actorRole,
            CheckoutRequest request
    ) {
        if (request.status() == InvoiceStatus.DRAFT) {
            throw new BadRequestException("POS checkout cannot create draft invoices.");
        }
        return executeCreateInvoice(businessId, actorUserId, actorRole, request, false);
    }

    @Transactional
    public InvoiceResponse createInvoice(
            UUID businessId,
            UUID actorUserId,
            Role actorRole,
            CheckoutRequest request
    ) {
        boolean asDraft = request.status() == InvoiceStatus.DRAFT;
        if (request.status() != null
                && request.status() != InvoiceStatus.DRAFT
                && request.status() != InvoiceStatus.ISSUED) {
            throw new BadRequestException("New invoices can only be created as DRAFT or ISSUED.");
        }
        return executeCreateInvoice(businessId, actorUserId, actorRole, request, asDraft);
    }

    @Transactional
    public InvoiceResponse issueDraftInvoice(UUID businessId, UUID actorUserId, UUID invoiceId) {
        return issueDraftInvoice(businessId, actorUserId, invoiceId, true);
    }

    @Transactional
    public InvoiceResponse issueDraftInvoice(UUID businessId, UUID actorUserId, UUID invoiceId, boolean includeCost) {
        Invoice invoice = invoiceRepository.findByIdAndBusinessIdForUpdate(invoiceId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found."));
        if (invoice.getStatus() != InvoiceStatus.DRAFT) {
            throw new ConflictException("Only DRAFT invoices can be issued.");
        }
        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceId(invoiceId);
        deductStockForInvoiceItems(businessId, actorUserId, invoice, items);
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setIssuedAt(Instant.now());
        invoice.setStockDeducted(true);
        invoice = invoiceRepository.save(invoice);
        return toDetailedResponse(invoice, items, includeCost);
    }

    @Transactional
    public InvoiceResponse cancelInvoice(
            UUID businessId,
            UUID actorUserId,
            UUID invoiceId,
            CancelInvoiceRequest request
    ) {
        Invoice invoice = invoiceRepository.findByIdAndBusinessIdForUpdate(invoiceId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found."));

        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.VOID) {
            throw new ConflictException("Invoice is already cancelled.");
        }

        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceId(invoiceId);
        if (invoice.isStockDeducted()) {
            restoreStockForCancelledInvoice(businessId, actorUserId, invoice, items, request.reason().trim());
            invoice.setStockDeducted(false);
        }

        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoice.setCancelledAt(Instant.now());
        invoice.setCancelledByUserId(actorUserId);
        invoice.setCancellationReason(request.reason().trim());
        invoice.setBalanceDue(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        invoice = invoiceRepository.save(invoice);
        return toDetailedResponse(invoice, items);
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> listInvoices(
            UUID businessId,
            String search,
            InvoiceStatus status,
            UUID customerId,
            String from,
            String to,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "issuedAt")
        );

        Instant fromInstant = DateFilterUtils.parseDateBound(from, true);
        Instant toInstant = DateFilterUtils.parseDateBound(to, false);

        Specification<Invoice> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (fromInstant != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("issuedAt"), fromInstant));
            }
            if (toInstant != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("issuedAt"), toInstant));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("invoiceNumber")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("customerNameSnapshot"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("customerPhoneSnapshot"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<InvoiceResponse> mapped = invoiceRepository.findAll(spec, pageable)
                .map(invoice -> toSummaryResponse(invoice));
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID businessId, UUID invoiceId) {
        return getInvoice(businessId, invoiceId, true);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID businessId, UUID invoiceId, boolean includeCost) {
        Invoice invoice = invoiceRepository.findByIdAndBusinessId(invoiceId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found."));
        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceId(invoiceId);
        return toDetailedResponse(invoice, items, includeCost);
    }

    @Transactional(readOnly = true)
    public byte[] generateInvoicePdf(UUID businessId, UUID invoiceId) {
        Invoice invoice = invoiceRepository.findByIdAndBusinessId(invoiceId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found."));
        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceId(invoiceId);
        return pdfGenerator.render(invoice, items);
    }

    private InvoiceResponse executeCreateInvoice(
            UUID businessId,
            UUID actorUserId,
            Role actorRole,
            CheckoutRequest request,
            boolean asDraft
    ) {
        String idempotencyKey = trimToNull(request.idempotencyKey());
        Business business = businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));

        if (idempotencyKey != null) {
            Optional<Invoice> existing = invoiceRepository.findByBusinessIdAndIdempotencyKey(businessId, idempotencyKey);
            if (existing.isPresent()) {
                Invoice found = existing.get();
                return toDetailedResponse(found, invoiceItemRepository.findAllByInvoiceId(found.getId()));
            }
        }

        if (asDraft && request.initialPayment() != null) {
            throw new BadRequestException("Cannot record payment on a draft invoice.");
        }

        validateDiscountPermission(actorRole, request);

        Customer customer = null;
        if (request.customerId() != null) {
            customer = customerRepository.findByIdAndBusinessId(request.customerId(), businessId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
            if (!customer.isActive()) {
                throw new ConflictException("Selected customer is inactive.");
            }
        }

        Map<UUID, Product> lockedProducts = lockAndLoadProducts(businessId, request.items(), !asDraft);

        List<TaxCalculator.LineInput> lineInputs = request.items().stream()
                .map(item -> {
                    Product product = lockedProducts.get(item.productId());
                    return new TaxCalculator.LineInput(product, item.quantity(), item.discountAmount());
                })
                .toList();

        SupplyType supplyType = taxCalculator.resolveSupplyType(
                business.getStateCode(),
                customer != null ? customer.getStateCode() : null,
                request.supplyStateCode()
        );
        TaxCalculator.CalculatedInvoice calculated = taxCalculator.calculate(
                lineInputs, request.discountAmount(), supplyType
        );

        long seq = business.getNextInvoiceNumber();
        business.setNextInvoiceNumber(seq + 1);
        businessRepository.save(business);

        String prefix = (business.getInvoicePrefix() != null && !business.getInvoicePrefix().isBlank())
                ? business.getInvoicePrefix()
                : "INV";
        String invoiceNumber = String.format("%s-%05d", prefix, seq);

        Invoice invoice = new Invoice();
        invoice.setBusinessId(businessId);
        invoice.setCustomerId(customer != null ? customer.getId() : null);
        invoice.setCreatedByUserId(actorUserId);
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setCurrencyCode(business.getCurrencyCode());
        invoice.setIdempotencyKey(idempotencyKey);
        invoice.setSupplyType(calculated.supplyType());
        invoice.setSubtotal(calculated.subtotal());
        invoice.setDiscountAmount(calculated.discountAmount());
        invoice.setTaxableAmount(calculated.taxableAmount());
        invoice.setCgstAmount(calculated.cgstAmount());
        invoice.setSgstAmount(calculated.sgstAmount());
        invoice.setIgstAmount(calculated.igstAmount());
        invoice.setTaxAmount(calculated.taxAmount());
        invoice.setTotalAmount(calculated.totalAmount());
        invoice.setPaidAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        invoice.setBalanceDue(calculated.totalAmount());
        invoice.setStatus(asDraft ? InvoiceStatus.DRAFT : InvoiceStatus.ISSUED);
        invoice.setStockDeducted(!asDraft);
        invoice.setIssuedAt(Instant.now());
        invoice.setNotes(trimToNull(request.notes()));

        snapshotBusinessAndCustomer(invoice, business, customer, request.supplyStateCode());
        invoice = invoiceRepository.save(invoice);

        List<InvoiceItem> savedItems = new ArrayList<>(calculated.lines().size());
        for (TaxCalculator.CalculatedLine calcLine : calculated.lines()) {
            InvoiceItem item = new InvoiceItem();
            item.setInvoice(invoice);
            item.setProductId(calcLine.product().getId());
            item.setProductNameSnapshot(calcLine.product().getName());
            item.setSkuSnapshot(calcLine.product().getSku());
            item.setUnitSnapshot(calcLine.product().getUnit());
            item.setUnitPriceSnapshot(calcLine.unitPrice());
            item.setCostPriceSnapshot(calcLine.product().getCostPrice());
            item.setTaxInclusive(calcLine.taxInclusive());
            item.setTaxRatePercent(calcLine.taxRatePercent());
            item.setDiscountAmount(calcLine.discountAmount());
            item.setTaxableAmount(calcLine.taxableAmount());
            item.setCgstAmount(calcLine.cgstAmount());
            item.setSgstAmount(calcLine.sgstAmount());
            item.setIgstAmount(calcLine.igstAmount());
            item.setTaxAmount(calcLine.taxAmount());
            item.setQuantity(calcLine.quantity());
            item.setLineTotal(calcLine.lineTotal());
            savedItems.add(invoiceItemRepository.save(item));
        }

        if (!asDraft) {
            deductStockWithLockedProducts(businessId, actorUserId, invoice, savedItems, lockedProducts);
            applyInitialPaymentIfPresent(businessId, actorUserId, invoice, request.initialPayment());
            invoice = invoiceRepository.save(invoice);
        }

        boolean includeCost = actorRole != Role.STAFF;
        return toDetailedResponse(invoice, savedItems, includeCost);
    }

    private void validateDiscountPermission(Role actorRole, CheckoutRequest request) {
        boolean hasInvoiceDiscount = request.discountAmount() != null
                && request.discountAmount().compareTo(BigDecimal.ZERO) > 0;
        boolean hasLineDiscount = request.items().stream()
                .anyMatch(i -> i.discountAmount() != null && i.discountAmount().compareTo(BigDecimal.ZERO) > 0);
        if ((hasInvoiceDiscount || hasLineDiscount) && actorRole == Role.STAFF) {
            throw new AccessDeniedException("Only OWNER or ADMIN users are authorized to apply discounts.");
        }
    }

    private Map<UUID, Product> lockAndLoadProducts(
            UUID businessId,
            List<CheckoutLineItemRequest> items,
            boolean verifyStock
    ) {
        Map<UUID, Integer> totalRequestedByProduct = new HashMap<>();
        for (CheckoutLineItemRequest item : items) {
            totalRequestedByProduct.merge(item.productId(), item.quantity(), BillingService::safeAddQuantity);
        }

        List<UUID> sortedIds = totalRequestedByProduct.keySet().stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();

        Map<UUID, Product> productsById = new HashMap<>();
        for (UUID productId : sortedIds) {
            Product product = (verifyStock
                    ? productRepository.findByIdAndBusinessIdForUpdate(productId, businessId)
                    : productRepository.findByIdAndBusinessId(productId, businessId))
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

            if (!product.isActive()) {
                throw new ConflictException("Product is inactive and cannot be billed: " + product.getName());
            }
            if (verifyStock) {
                int needed = totalRequestedByProduct.get(productId);
                if (product.getStockQuantity() < needed) {
                    throw new ConflictException(
                            "Insufficient stock for " + product.getName()
                                    + ": requested " + needed
                                    + ", available " + product.getStockQuantity() + "."
                    );
                }
            }
            productsById.put(productId, product);
        }
        return productsById;
    }

    private void deductStockForInvoiceItems(
            UUID businessId,
            UUID actorUserId,
            Invoice invoice,
            List<InvoiceItem> items
    ) {
        List<CheckoutLineItemRequest> pseudoRequests = items.stream()
                .map(i -> new CheckoutLineItemRequest(i.getProductId(), i.getQuantity(), BigDecimal.ZERO))
                .toList();
        Map<UUID, Product> lockedProducts = lockAndLoadProducts(businessId, pseudoRequests, true);
        deductStockWithLockedProducts(businessId, actorUserId, invoice, items, lockedProducts);
    }

    private void deductStockWithLockedProducts(
            UUID businessId,
            UUID actorUserId,
            Invoice invoice,
            List<InvoiceItem> items,
            Map<UUID, Product> lockedProducts
    ) {
        Map<UUID, Integer> qtyByProduct = new HashMap<>();
        for (InvoiceItem item : items) {
            qtyByProduct.merge(item.getProductId(), item.getQuantity(), BillingService::safeAddQuantity);
        }

        List<UUID> sortedIds = qtyByProduct.keySet().stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();

        for (UUID productId : sortedIds) {
            int qty = qtyByProduct.get(productId);
            Product product = lockedProducts.get(productId);
            int previousQty = product.getStockQuantity();
            int nextQty = previousQty - qty;
            if (nextQty < 0) {
                throw new ConflictException("Insufficient stock for product: " + product.getName());
            }
            product.setStockQuantity(nextQty);
            productRepository.save(product);

            InventoryTransaction tx = new InventoryTransaction();
            tx.setBusinessId(businessId);
            tx.setProductId(product.getId());
            tx.setPerformedByUserId(actorUserId);
            tx.setTransactionType(InventoryTransactionType.STOCK_OUT);
            tx.setPreviousQuantity(previousQty);
            tx.setQuantityDelta(-qty);
            tx.setBalanceAfter(nextQty);
            tx.setReferenceType("INVOICE");
            tx.setReferenceId(invoice.getId());
            tx.setNote("Stock deducted for invoice " + invoice.getInvoiceNumber());
            inventoryTransactionRepository.save(tx);
        }
    }

    private void restoreStockForCancelledInvoice(
            UUID businessId,
            UUID actorUserId,
            Invoice invoice,
            List<InvoiceItem> items,
            String reason
    ) {
        Map<UUID, Integer> qtyByProduct = new HashMap<>();
        for (InvoiceItem item : items) {
            qtyByProduct.merge(item.getProductId(), item.getQuantity(), BillingService::safeAddQuantity);
        }

        List<UUID> sortedIds = qtyByProduct.keySet().stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();

        for (UUID productId : sortedIds) {
            int qty = qtyByProduct.get(productId);
            Product product = productRepository.findByIdAndBusinessIdForUpdate(productId, businessId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found for stock restoration."));
            int previousQty = product.getStockQuantity();
            int nextQty = previousQty + qty;
            product.setStockQuantity(nextQty);
            productRepository.save(product);

            InventoryTransaction tx = new InventoryTransaction();
            tx.setBusinessId(businessId);
            tx.setProductId(product.getId());
            tx.setPerformedByUserId(actorUserId);
            tx.setTransactionType(InventoryTransactionType.RETURN);
            tx.setPreviousQuantity(previousQty);
            tx.setQuantityDelta(qty);
            tx.setBalanceAfter(nextQty);
            tx.setReferenceType("INVOICE_CANCEL");
            tx.setReferenceId(invoice.getId());
            tx.setNote("Stock restored on invoice " + invoice.getInvoiceNumber() + " cancellation: " + reason);
            inventoryTransactionRepository.save(tx);
        }
    }

    private void applyInitialPaymentIfPresent(
            UUID businessId,
            UUID actorUserId,
            Invoice invoice,
            InitialPaymentRequest paymentReq
    ) {
        if (paymentReq == null) {
            return;
        }
        BigDecimal paymentAmount = paymentReq.amount().setScale(2, RoundingMode.HALF_UP);
        if (paymentAmount.compareTo(invoice.getTotalAmount()) > 0) {
            throw new BadRequestException("Initial payment cannot exceed invoice total amount.");
        }

        Payment payment = new Payment();
        payment.setBusinessId(businessId);
        payment.setInvoiceId(invoice.getId());
        payment.setRecordedByUserId(actorUserId);
        payment.setAmount(paymentAmount);
        payment.setPaymentMethod(paymentReq.paymentMethod());
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setReferenceCode(trimToNull(paymentReq.referenceCode()));
        payment.setNotes(trimToNull(paymentReq.notes()));
        payment.setPaidAt(Instant.now());
        paymentRepository.save(payment);

        BigDecimal remaining = invoice.getTotalAmount().subtract(paymentAmount).setScale(2, RoundingMode.HALF_UP);
        invoice.setPaidAmount(paymentAmount);
        invoice.setBalanceDue(remaining);
        invoice.setStatus(remaining.compareTo(BigDecimal.ZERO) == 0
                ? InvoiceStatus.PAID
                : InvoiceStatus.PARTIALLY_PAID);
    }

    private void snapshotBusinessAndCustomer(
            Invoice invoice,
            Business business,
            Customer customer,
            String overrideStateCode
    ) {
        invoice.setBusinessNameSnapshot(business.getName());
        invoice.setBusinessAddressSnapshot(business.getAddress());
        invoice.setBusinessPhoneSnapshot(business.getPhone());
        invoice.setBusinessEmailSnapshot(business.getEmail());
        invoice.setBusinessGstinSnapshot(business.getGstin());
        invoice.setBusinessStateSnapshot(business.getStateCode());

        if (customer != null) {
            invoice.setCustomerNameSnapshot(customer.getName());
            invoice.setCustomerPhoneSnapshot(customer.getPhone());
            invoice.setCustomerEmailSnapshot(customer.getEmail());
            invoice.setCustomerAddressSnapshot(customer.getAddress());
            invoice.setCustomerGstinSnapshot(customer.getGstin());
            invoice.setCustomerStateSnapshot(
                    trimToNull(overrideStateCode) != null ? overrideStateCode.trim().toUpperCase(Locale.ROOT) : customer.getStateCode()
            );
        } else {
            invoice.setCustomerNameSnapshot("Walk-in Customer");
            invoice.setCustomerStateSnapshot(
                    trimToNull(overrideStateCode) != null ? overrideStateCode.trim().toUpperCase(Locale.ROOT) : null
            );
        }
    }

    private InvoiceResponse toSummaryResponse(Invoice invoice) {
        return buildResponse(invoice, List.of(), List.of());
    }

    private InvoiceResponse toDetailedResponse(Invoice invoice, List<InvoiceItem> items) {
        return toDetailedResponse(invoice, items, true);
    }

    private InvoiceResponse toDetailedResponse(Invoice invoice, List<InvoiceItem> items, boolean includeCost) {
        List<Payment> payments = paymentRepository.findAllByInvoiceIdAndBusinessIdOrderByPaidAtDesc(
                invoice.getId(), invoice.getBusinessId()
        );
        Map<UUID, String> userNames = resolveUserNames(payments);

        List<InvoiceItemResponse> itemDtos = items.stream()
                .map(i -> new InvoiceItemResponse(
                        i.getId(),
                        i.getProductId(),
                        i.getProductNameSnapshot(),
                        i.getSkuSnapshot(),
                        i.getUnitSnapshot(),
                        i.getUnitPriceSnapshot(),
                        includeCost ? i.getCostPriceSnapshot() : null,
                        i.getQuantity(),
                        i.isTaxInclusive(),
                        i.getTaxRatePercent(),
                        i.getDiscountAmount(),
                        i.getTaxableAmount(),
                        i.getCgstAmount(),
                        i.getSgstAmount(),
                        i.getIgstAmount(),
                        i.getTaxAmount(),
                        i.getLineTotal()
                ))
                .toList();

        List<PaymentResponse> paymentDtos = payments.stream()
                .map(p -> PaymentResponse.from(
                        p,
                        invoice,
                        userNames.getOrDefault(p.getRecordedByUserId(), "User")
                ))
                .toList();

        return buildResponse(invoice, itemDtos, paymentDtos);
    }

    private InvoiceResponse buildResponse(
            Invoice invoice,
            List<InvoiceItemResponse> items,
            List<PaymentResponse> payments
    ) {
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getStatus(),
                invoice.getSupplyType(),
                invoice.getCurrencyCode(),
                invoice.getCustomerId(),
                invoice.getBusinessNameSnapshot(),
                invoice.getBusinessAddressSnapshot(),
                invoice.getBusinessPhoneSnapshot(),
                invoice.getBusinessEmailSnapshot(),
                invoice.getBusinessGstinSnapshot(),
                invoice.getBusinessStateSnapshot(),
                invoice.getCustomerNameSnapshot(),
                invoice.getCustomerPhoneSnapshot(),
                invoice.getCustomerEmailSnapshot(),
                invoice.getCustomerAddressSnapshot(),
                invoice.getCustomerGstinSnapshot(),
                invoice.getCustomerStateSnapshot(),
                invoice.getSubtotal(),
                invoice.getDiscountAmount(),
                invoice.getTaxableAmount(),
                invoice.getCgstAmount(),
                invoice.getSgstAmount(),
                invoice.getIgstAmount(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                invoice.getPaidAmount(),
                invoice.getBalanceDue(),
                invoice.isStockDeducted(),
                invoice.getIdempotencyKey(),
                invoice.getNotes(),
                invoice.getIssuedAt(),
                invoice.getCancelledAt(),
                invoice.getCancellationReason(),
                invoice.getCreatedAt(),
                invoice.getUpdatedAt(),
                items,
                payments
        );
    }

    private Map<UUID, String> resolveUserNames(List<Payment> payments) {
        List<UUID> userIds = payments.stream().map(Payment::getRecordedByUserId).distinct().toList();
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private static int safeAddQuantity(int a, int b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Requested product quantity exceeds maximum supported total.");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
