package com.smartbiz.core.analytics;

import com.smartbiz.core.analytics.DateRangeResolver.DateRangePreset;
import com.smartbiz.core.analytics.DateRangeResolver.ResolvedDateRange;
import com.smartbiz.core.analytics.dto.CustomerAnalyticsResponse;
import com.smartbiz.core.analytics.dto.CustomerAnalyticsResponse.TopCustomerRow;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse.MovementTrendBucket;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse.ProductVelocityItem;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse.StockAlertItem;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.Category;
import com.smartbiz.core.domain.model.Customer;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.CustomerRepository;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class InventoryCustomerAnalyticsService {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final AnalyticsService analyticsService;
    private final DateRangeResolver dateRangeResolver;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;
    private final InvoiceRepository invoiceRepository;

    public InventoryCustomerAnalyticsService(
            AnalyticsService analyticsService,
            DateRangeResolver dateRangeResolver,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            InventoryTransactionRepository transactionRepository,
            CustomerRepository customerRepository,
            InvoiceRepository invoiceRepository
    ) {
        this.analyticsService = analyticsService;
        this.dateRangeResolver = dateRangeResolver;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
        this.invoiceRepository = invoiceRepository;
    }

    public InventoryAnalyticsResponse getInventoryAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            boolean includeCostValuation
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<Product> activeProducts = productRepository.findAllByBusinessIdAndActiveTrueOrderByNameAsc(businessId);
        Map<UUID, String> categoryNames = categoryRepository.findAllByBusinessIdOrderByNameAsc(businessId)
                .stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));

        List<InventoryTransaction> transactions = transactionRepository
                .findAllByBusinessIdAndCreatedAtBetweenOrderByCreatedAtDesc(
                        businessId, range.fromInstant(), range.toInstant()
                );

        long totalUnits = 0;
        long lowStockCount = 0;
        long outOfStockCount = 0;
        BigDecimal retailValuation = BigDecimal.ZERO;
        BigDecimal costValuation = BigDecimal.ZERO;
        int withCostCount = 0;

        List<StockAlertItem> lowStockItems = new ArrayList<>();
        List<StockAlertItem> outOfStockItems = new ArrayList<>();

        for (Product product : activeProducts) {
            int qty = product.getStockQuantity();
            totalUnits += qty;
            BigDecimal qtyBd = BigDecimal.valueOf(qty);
            retailValuation = retailValuation.add(product.getUnitPrice().multiply(qtyBd));

            if (product.getCostPrice() != null) {
                withCostCount++;
                costValuation = costValuation.add(product.getCostPrice().multiply(qtyBd));
            }

            String catName = product.getCategoryId() != null
                    ? categoryNames.getOrDefault(product.getCategoryId(), "Uncategorized")
                    : "Uncategorized";
            BigDecimal exposedCost = includeCostValuation ? product.getCostPrice() : null;

            if (qty == 0) {
                outOfStockCount++;
                outOfStockItems.add(toAlertItem(product, catName, exposedCost));
            } else if (product.isLowStock()) {
                lowStockCount++;
                lowStockItems.add(toAlertItem(product, catName, exposedCost));
            }
        }

        BigDecimal costCoverage = activeProducts.isEmpty()
                ? ONE_HUNDRED.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(withCostCount)
                        .multiply(ONE_HUNDRED)
                        .divide(BigDecimal.valueOf(activeProducts.size()), 2, RoundingMode.HALF_UP);

        BigDecimal finalCostValuation = (includeCostValuation && withCostCount > 0)
                ? costValuation.setScale(2, RoundingMode.HALF_UP)
                : null;

        long stockInTotal = 0;
        long stockOutTotal = 0;
        long adjustmentCount = 0;
        long returnTotal = 0;

        Map<UUID, Long> outUnitsByProduct = new HashMap<>();
        Map<String, long[]> trendMap = new TreeMap<>();

        for (InventoryTransaction tx : transactions) {
            String day = ZonedDateTime.ofInstant(tx.getCreatedAt(), range.zoneId()).toLocalDate().toString();
            long[] bucket = trendMap.computeIfAbsent(day, k -> new long[4]); // [in, out, return, adj]

            InventoryTransactionType type = tx.getTransactionType();
            int absDelta = Math.abs(tx.getQuantityDelta());
            if (type == InventoryTransactionType.STOCK_IN
                    || type == InventoryTransactionType.RESTOCK
                    || type == InventoryTransactionType.INITIAL) {
                stockInTotal += absDelta;
                bucket[0] += absDelta;
            } else if (type == InventoryTransactionType.STOCK_OUT
                    || type == InventoryTransactionType.SALE) {
                stockOutTotal += absDelta;
                bucket[1] += absDelta;
                outUnitsByProduct.merge(tx.getProductId(), (long) absDelta, Long::sum);
            } else if (type == InventoryTransactionType.RETURN) {
                returnTotal += absDelta;
                bucket[2] += absDelta;
            } else if (type == InventoryTransactionType.ADJUSTMENT) {
                adjustmentCount++;
                bucket[3]++;
            }
        }

        boolean movementSufficient = stockOutTotal > 0;
        String movementNote = movementSufficient
                ? null
                : "No outbound stock movements (STOCK_OUT or SALE) were recorded in this period.";

        List<ProductVelocityItem> allVelocities = new ArrayList<>();
        for (Product product : activeProducts) {
            String catName = product.getCategoryId() != null
                    ? categoryNames.getOrDefault(product.getCategoryId(), "Uncategorized")
                    : "Uncategorized";
            long outUnits = outUnitsByProduct.getOrDefault(product.getId(), 0L);
            BigDecimal retailVal = product.getUnitPrice()
                    .multiply(BigDecimal.valueOf(product.getStockQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            allVelocities.add(new ProductVelocityItem(
                    product.getId(),
                    product.getName(),
                    product.getSku(),
                    catName,
                    outUnits,
                    product.getStockQuantity(),
                    retailVal
            ));
        }

        List<ProductVelocityItem> fastMoving = movementSufficient
                ? allVelocities.stream()
                        .filter(v -> v.unitsOutInPeriod() > 0)
                        .sorted(Comparator.comparingLong(ProductVelocityItem::unitsOutInPeriod).reversed())
                        .limit(10)
                        .toList()
                : List.of();

        List<ProductVelocityItem> slowMoving = activeProducts.isEmpty()
                ? List.of()
                : allVelocities.stream()
                        .filter(v -> v.currentStock() > 0)
                        .sorted(Comparator.comparingLong(ProductVelocityItem::unitsOutInPeriod)
                                .thenComparing(ProductVelocityItem::retailValueOnHand, Comparator.reverseOrder()))
                        .limit(10)
                        .toList();

        List<MovementTrendBucket> movementTrends = trendMap.entrySet().stream()
                .map(e -> new MovementTrendBucket(
                        e.getKey(),
                        e.getValue()[0],
                        e.getValue()[1],
                        e.getValue()[2],
                        e.getValue()[3]
                ))
                .toList();

        return new InventoryAnalyticsResponse(
                business.getCurrencyCode(),
                analyticsService.toMetadata(range),
                activeProducts.size(),
                totalUnits,
                lowStockCount,
                outOfStockCount,
                retailValuation.setScale(2, RoundingMode.HALF_UP),
                finalCostValuation,
                includeCostValuation ? withCostCount : null,
                includeCostValuation ? costCoverage : null,
                stockInTotal,
                stockOutTotal,
                adjustmentCount,
                returnTotal,
                movementSufficient,
                movementNote,
                lowStockItems,
                outOfStockItems,
                fastMoving,
                slowMoving,
                movementTrends
        );
    }

    public CustomerAnalyticsResponse getCustomerAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            int page,
            int size
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<Customer> allCustomers = customerRepository.findAllByBusinessIdOrderByNameAsc(businessId);
        Map<UUID, Customer> customerById = allCustomers.stream()
                .collect(Collectors.toMap(Customer::getId, c -> c));
        long activeCustomersCount = allCustomers.stream().filter(Customer::isActive).count();

        List<Invoice> allRevenueInvoices = invoiceRepository.findAllByBusinessIdAndStatusIn(
                businessId, AnalyticsService.REVENUE_STATUSES
        );

        Map<UUID, Long> lifetimeOrders = new HashMap<>();
        Map<UUID, Instant> firstOrderTime = new HashMap<>();
        Map<UUID, List<Invoice>> periodOrdersByCustomer = new HashMap<>();
        BigDecimal walkInSpend = BigDecimal.ZERO;
        BigDecimal totalIdentifiedSpend = BigDecimal.ZERO;
        long totalCustomerOrdersInPeriod = 0;

        for (Invoice inv : allRevenueInvoices) {
            UUID custId = inv.getCustomerId();
            if (custId != null) {
                lifetimeOrders.merge(custId, 1L, Long::sum);
                firstOrderTime.merge(custId, inv.getIssuedAt(),
                        (a, b) -> a.isBefore(b) ? a : b);
            }

            boolean inPeriod = !inv.getIssuedAt().isBefore(range.fromInstant())
                    && !inv.getIssuedAt().isAfter(range.toInstant());
            if (inPeriod) {
                if (custId != null) {
                    periodOrdersByCustomer.computeIfAbsent(custId, k -> new ArrayList<>()).add(inv);
                    totalIdentifiedSpend = totalIdentifiedSpend.add(inv.getTotalAmount());
                    totalCustomerOrdersInPeriod++;
                } else {
                    walkInSpend = walkInSpend.add(inv.getTotalAmount());
                }
            }
        }

        Set<UUID> customersInPeriod = periodOrdersByCustomer.keySet();
        long repeatCount = 0;
        long oneTimeCount = 0;
        long newInPeriod = 0;
        long returningInPeriod = 0;

        List<TopCustomerRow> rows = new ArrayList<>();
        for (UUID custId : customersInPeriod) {
            List<Invoice> custPeriodInvoices = periodOrdersByCustomer.get(custId);
            long lifetime = lifetimeOrders.getOrDefault(custId, (long) custPeriodInvoices.size());
            boolean isRepeat = lifetime >= 2;
            if (isRepeat) {
                repeatCount++;
            } else {
                oneTimeCount++;
            }

            Instant firstAt = firstOrderTime.get(custId);
            boolean firstInThisPeriod = firstAt != null
                    && !firstAt.isBefore(range.fromInstant())
                    && !firstAt.isAfter(range.toInstant());
            if (firstInThisPeriod) {
                newInPeriod++;
            } else {
                returningInPeriod++;
            }

            BigDecimal spend = custPeriodInvoices.stream()
                    .map(Invoice::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal outstanding = custPeriodInvoices.stream()
                    .map(Invoice::getBalanceDue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal aov = spend.divide(
                    BigDecimal.valueOf(custPeriodInvoices.size()), 2, RoundingMode.HALF_UP
            );
            Instant lastAt = custPeriodInvoices.stream()
                    .map(Invoice::getIssuedAt)
                    .max(Instant::compareTo)
                    .orElse(null);

            Customer customer = customerById.get(custId);
            String fallbackName = custPeriodInvoices.get(0).getCustomerNameSnapshot();
            rows.add(new TopCustomerRow(
                    custId,
                    customer != null ? customer.getCustomerCode() : null,
                    customer != null ? customer.getName() : (fallbackName != null ? fallbackName : "Customer"),
                    customer != null ? customer.getPhone() : custPeriodInvoices.get(0).getCustomerPhoneSnapshot(),
                    customer != null ? customer.getGstin() : custPeriodInvoices.get(0).getCustomerGstinSnapshot(),
                    custPeriodInvoices.size(),
                    lifetime,
                    spend,
                    aov,
                    outstanding,
                    lastAt,
                    isRepeat
            ));
        }

        // Also include lifetime repeat vs one-time across all customers with orders if period had none? Keep period-scoped here for consistency with selected filter!
        rows.sort(Comparator.comparing(TopCustomerRow::totalSpendInPeriod).reversed()
                .thenComparing(TopCustomerRow::orderCountInPeriod, Comparator.reverseOrder()));

        BigDecimal avgCustomerOrderValue = totalCustomerOrdersInPeriod > 0
                ? totalIdentifiedSpend.divide(BigDecimal.valueOf(totalCustomerOrdersInPeriod), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        // Ensure unique count matches customersInPeriod
        Set<UUID> seen = new HashSet<>(customersInPeriod);

        return new CustomerAnalyticsResponse(
                business.getCurrencyCode(),
                analyticsService.toMetadata(range),
                activeCustomersCount,
                seen.size(),
                repeatCount,
                oneTimeCount,
                newInPeriod,
                returningInPeriod,
                totalIdentifiedSpend.setScale(2, RoundingMode.HALF_UP),
                walkInSpend.setScale(2, RoundingMode.HALF_UP),
                avgCustomerOrderValue,
                analyticsService.paginateList(rows, page, size)
        );
    }

    private StockAlertItem toAlertItem(Product p, String catName, BigDecimal exposedCost) {
        return new StockAlertItem(
                p.getId(),
                p.getName(),
                p.getSku(),
                catName,
                p.getStockQuantity(),
                p.getReorderLevel(),
                p.getUnit(),
                p.getUnitPrice(),
                exposedCost
        );
    }
}
