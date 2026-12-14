package com.smartbiz.core.analytics;

import com.smartbiz.core.analytics.DateRangeResolver.DateRangePreset;
import com.smartbiz.core.analytics.DateRangeResolver.ResolvedDateRange;
import com.smartbiz.core.analytics.dto.AnalyticsOverviewResponse;
import com.smartbiz.core.analytics.dto.AnalyticsOverviewResponse.PaymentStatusSlice;
import com.smartbiz.core.analytics.dto.DateRangeMetadata;
import com.smartbiz.core.analytics.dto.ExpenseAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ExpenseAnalyticsResponse.CategoryBreakdown;
import com.smartbiz.core.analytics.dto.ExpenseAnalyticsResponse.MonthlyExpenseTrend;
import com.smartbiz.core.analytics.dto.GstAnalyticsResponse;
import com.smartbiz.core.analytics.dto.GstAnalyticsResponse.InvoiceTaxRow;
import com.smartbiz.core.analytics.dto.GstAnalyticsResponse.RateSlabSummary;
import com.smartbiz.core.analytics.dto.ProfitAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ProfitAnalyticsResponse.MonthlyProfitComparison;
import com.smartbiz.core.analytics.dto.RevenueTrendsResponse;
import com.smartbiz.core.analytics.dto.RevenueTrendsResponse.TrendPoint;
import com.smartbiz.core.analytics.dto.SalesAnalyticsResponse;
import com.smartbiz.core.analytics.dto.SalesAnalyticsResponse.CategoryPerformance;
import com.smartbiz.core.analytics.dto.SalesAnalyticsResponse.SalesBucket;
import com.smartbiz.core.analytics.dto.TopProductsAnalyticsResponse;
import com.smartbiz.core.analytics.dto.TopProductsAnalyticsResponse.ProductPerformance;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.Category;
import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentStatus;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.ExpenseRepository;
import com.smartbiz.core.domain.repository.InvoiceItemRepository;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.PaymentRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    public static final Set<InvoiceStatus> REVENUE_STATUSES = EnumSet.of(
            InvoiceStatus.ISSUED,
            InvoiceStatus.PARTIALLY_PAID,
            InvoiceStatus.PAID
    );

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final BusinessRepository businessRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final DateRangeResolver dateRangeResolver;

    public AnalyticsService(
            BusinessRepository businessRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            PaymentRepository paymentRepository,
            ExpenseRepository expenseRepository,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            DateRangeResolver dateRangeResolver
    ) {
        this.businessRepository = businessRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.paymentRepository = paymentRepository;
        this.expenseRepository = expenseRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.dateRangeResolver = dateRangeResolver;
    }

    public AnalyticsOverviewResponse getOverview(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<Invoice> allPeriodInvoices = invoiceRepository.findAllByBusinessIdAndIssuedAtBetweenOrderByIssuedAtDesc(
                businessId, range.fromInstant(), range.toInstant()
        );
        List<Invoice> revenueInvoices = filterRevenueInvoices(allPeriodInvoices);
        List<Invoice> prevRevenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.prevFromInstant(), range.prevToInstant()
                );

        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );
        List<Expense> activeExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.fromDate(), range.toDate()
                );
        List<Payment> periodPayments = paymentRepository.findActivePaymentsByBusinessAndPeriod(
                businessId, PaymentStatus.COMPLETED, range.fromInstant(), range.toInstant()
        );

        BigDecimal totalRevenue = sumInvoices(revenueInvoices, Invoice::getTaxableAmount);
        BigDecimal totalSales = sumInvoices(revenueInvoices, Invoice::getTotalAmount);
        BigDecimal taxCollected = sumInvoices(revenueInvoices, Invoice::getTaxAmount);
        BigDecimal paidAmount = sumInvoices(revenueInvoices, Invoice::getPaidAmount);
        BigDecimal pendingAmount = sumInvoices(revenueInvoices, Invoice::getBalanceDue);
        BigDecimal totalExpenses = sumExpenses(activeExpenses);
        BigDecimal cashCollected = periodPayments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal previousTotalSales = sumInvoices(prevRevenueInvoices, Invoice::getTotalAmount);
        BigDecimal growthPercent = computeGrowthPercent(totalSales, previousTotalSales);

        long totalInvoices = revenueInvoices.size();
        long cancelledCount = allPeriodInvoices.stream()
                .filter(i -> i.getStatus() == InvoiceStatus.CANCELLED || i.getStatus() == InvoiceStatus.VOID)
                .count();
        BigDecimal averageOrderValue = totalInvoices > 0
                ? totalSales.divide(BigDecimal.valueOf(totalInvoices), 2, RoundingMode.HALF_UP)
                : zero();

        ProfitSummary profitSummary = computeProfitSummary(soldItems, totalRevenue, totalExpenses);

        Map<InvoiceStatus, List<Invoice>> byStatus = allPeriodInvoices.stream()
                .collect(Collectors.groupingBy(Invoice::getStatus, () -> new EnumMap<>(InvoiceStatus.class), Collectors.toList()));
        List<PaymentStatusSlice> distribution = new ArrayList<>();
        for (InvoiceStatus status : InvoiceStatus.values()) {
            List<Invoice> group = byStatus.get(status);
            if (group != null && !group.isEmpty()) {
                distribution.add(new PaymentStatusSlice(
                        status.name(),
                        group.size(),
                        sumInvoices(group, Invoice::getTotalAmount)
                ));
            }
        }

        return new AnalyticsOverviewResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                totalRevenue,
                totalSales,
                taxCollected,
                totalExpenses,
                profitSummary.cogs(),
                profitSummary.grossProfit(),
                profitSummary.netProfit(),
                profitSummary.profitAvailable(),
                profitSummary.costCoveragePercent(),
                profitSummary.unavailableReason(),
                averageOrderValue,
                totalInvoices,
                cancelledCount,
                paidAmount,
                pendingAmount,
                cashCollected,
                previousTotalSales,
                growthPercent,
                distribution
        );
    }

    public SalesAnalyticsResponse getSalesAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<Invoice> allPeriodInvoices = invoiceRepository.findAllByBusinessIdAndIssuedAtBetweenOrderByIssuedAtDesc(
                businessId, range.fromInstant(), range.toInstant()
        );
        List<Invoice> revenueInvoices = filterRevenueInvoices(allPeriodInvoices);
        List<Invoice> cancelledInvoicesList = allPeriodInvoices.stream()
                .filter(i -> i.getStatus() == InvoiceStatus.CANCELLED || i.getStatus() == InvoiceStatus.VOID)
                .toList();

        List<Invoice> prevRevenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.prevFromInstant(), range.prevToInstant()
                );

        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );

        BigDecimal totalSales = sumInvoices(revenueInvoices, Invoice::getTotalAmount);
        BigDecimal netRevenue = sumInvoices(revenueInvoices, Invoice::getTaxableAmount);
        BigDecimal taxAmount = sumInvoices(revenueInvoices, Invoice::getTaxAmount);
        BigDecimal discountAmount = sumInvoices(revenueInvoices, Invoice::getDiscountAmount);
        BigDecimal cancelledTotal = sumInvoices(cancelledInvoicesList, Invoice::getTotalAmount);
        BigDecimal previousTotalSales = sumInvoices(prevRevenueInvoices, Invoice::getTotalAmount);

        long totalCount = revenueInvoices.size();
        long paidCount = revenueInvoices.stream().filter(i -> i.getStatus() == InvoiceStatus.PAID).count();
        long partialCount = revenueInvoices.stream().filter(i -> i.getStatus() == InvoiceStatus.PARTIALLY_PAID).count();
        long unpaidCount = revenueInvoices.stream().filter(i -> i.getStatus() == InvoiceStatus.ISSUED).count();

        BigDecimal aov = totalCount > 0
                ? totalSales.divide(BigDecimal.valueOf(totalCount), 2, RoundingMode.HALF_UP)
                : zero();

        List<CategoryPerformance> categoryPerf = computeCategoryPerformance(businessId, soldItems);

        ZoneId zone = range.zoneId();
        List<SalesBucket> daily = aggregateSalesBuckets(revenueInvoices, i -> toLocalDate(i, zone).toString());
        List<SalesBucket> weekly = aggregateSalesBuckets(revenueInvoices,
                i -> toLocalDate(i, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString());
        List<SalesBucket> monthly = aggregateSalesBuckets(revenueInvoices,
                i -> YearMonth.from(toLocalDate(i, zone)).toString());

        return new SalesAnalyticsResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                totalSales,
                netRevenue,
                taxAmount,
                discountAmount,
                aov,
                totalCount,
                paidCount,
                partialCount,
                unpaidCount,
                cancelledInvoicesList.size(),
                cancelledTotal,
                previousTotalSales,
                computeGrowthPercent(totalSales, previousTotalSales),
                categoryPerf,
                daily,
                weekly,
                monthly
        );
    }

    public RevenueTrendsResponse getRevenueTrends(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            String granularityRaw
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);
        String granularity = "MONTHLY".equalsIgnoreCase(granularityRaw) ? "MONTHLY" : "DAILY";
        ZoneId zone = range.zoneId();

        List<Invoice> revenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
                );
        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );
        List<Expense> activeExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.fromDate(), range.toDate()
                );

        Map<String, List<Invoice>> invoicesByBucket = new TreeMap<>();
        for (Invoice inv : revenueInvoices) {
            String key = formatBucketKey(toLocalDate(inv, zone), granularity);
            invoicesByBucket.computeIfAbsent(key, k -> new ArrayList<>()).add(inv);
        }

        Map<String, List<InvoiceItem>> itemsByBucket = new HashMap<>();
        for (InvoiceItem item : soldItems) {
            String key = formatBucketKey(toLocalDate(item.getInvoice(), zone), granularity);
            itemsByBucket.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
        }

        Map<String, BigDecimal> expensesByBucket = new HashMap<>();
        for (Expense exp : activeExpenses) {
            String key = formatBucketKey(exp.getIncurredOn(), granularity);
            expensesByBucket.merge(key, exp.getAmount(), BigDecimal::add);
        }

        TreeMap<String, Boolean> allKeys = new TreeMap<>();
        invoicesByBucket.keySet().forEach(k -> allKeys.put(k, Boolean.TRUE));
        expensesByBucket.keySet().forEach(k -> allKeys.put(k, Boolean.TRUE));

        List<TrendPoint> points = new ArrayList<>();
        for (String key : allKeys.keySet()) {
            List<Invoice> bucketInvoices = invoicesByBucket.getOrDefault(key, List.of());
            List<InvoiceItem> bucketItems = itemsByBucket.getOrDefault(key, List.of());
            BigDecimal netRev = sumInvoices(bucketInvoices, Invoice::getTaxableAmount);
            BigDecimal grossSales = sumInvoices(bucketInvoices, Invoice::getTotalAmount);
            BigDecimal expTotal = expensesByBucket.getOrDefault(key, BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            ProfitSummary ps = computeProfitSummary(bucketItems, netRev, expTotal);

            points.add(new TrendPoint(
                    key,
                    netRev,
                    grossSales,
                    expTotal,
                    ps.grossProfit(),
                    ps.netProfit(),
                    ps.profitAvailable(),
                    bucketInvoices.size()
            ));
        }

        return new RevenueTrendsResponse(business.getCurrencyCode(), toMetadata(range), granularity, points);
    }

    public TopProductsAnalyticsResponse getTopProducts(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            int page,
            int size
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );
        Map<UUID, String> productCategoryNames = loadProductCategoryNames(businessId);

        Map<UUID, List<InvoiceItem>> itemsByProduct = new LinkedHashMap<>();
        for (InvoiceItem item : soldItems) {
            itemsByProduct.computeIfAbsent(item.getProductId(), k -> new ArrayList<>()).add(item);
        }

        List<ProductPerformance> ranked = new ArrayList<>();
        for (Map.Entry<UUID, List<InvoiceItem>> entry : itemsByProduct.entrySet()) {
            UUID productId = entry.getKey();
            List<InvoiceItem> rows = entry.getValue();
            InvoiceItem sample = rows.get(0);

            long unitsSold = rows.stream().mapToLong(InvoiceItem::getQuantity).sum();
            BigDecimal netRev = rows.stream()
                    .map(InvoiceItem::getTaxableAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal tax = rows.stream()
                    .map(InvoiceItem::getTaxAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal gross = rows.stream()
                    .map(InvoiceItem::getLineTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);

            ProfitSummary ps = computeProfitSummary(rows, netRev, zero());
            ranked.add(new ProductPerformance(
                    productId,
                    sample.getProductNameSnapshot(),
                    sample.getSkuSnapshot(),
                    productCategoryNames.getOrDefault(productId, "Uncategorized"),
                    unitsSold,
                    netRev,
                    tax,
                    gross,
                    ps.cogs(),
                    ps.grossProfit(),
                    ps.profitAvailable()
            ));
        }

        ranked.sort(Comparator.comparing(ProductPerformance::netRevenue).reversed()
                .thenComparing(ProductPerformance::unitsSold, Comparator.reverseOrder()));

        return new TopProductsAnalyticsResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                paginateList(ranked, page, size)
        );
    }

    public ProfitAnalyticsResponse getProfitAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);
        ZoneId zone = range.zoneId();

        List<Invoice> revenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
                );
        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );
        List<Expense> activeExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.fromDate(), range.toDate()
                );

        BigDecimal netRevenue = sumInvoices(revenueInvoices, Invoice::getTaxableAmount);
        BigDecimal grossSales = sumInvoices(revenueInvoices, Invoice::getTotalAmount);
        BigDecimal totalExpenses = sumExpenses(activeExpenses);
        ProfitSummary summary = computeProfitSummary(soldItems, netRevenue, totalExpenses);

        BigDecimal grossMargin = null;
        BigDecimal netMargin = null;
        if (summary.profitAvailable() && netRevenue.compareTo(BigDecimal.ZERO) > 0) {
            grossMargin = summary.grossProfit().multiply(ONE_HUNDRED)
                    .divide(netRevenue, 2, RoundingMode.HALF_UP);
            netMargin = summary.netProfit().multiply(ONE_HUNDRED)
                    .divide(netRevenue, 2, RoundingMode.HALF_UP);
        }

        // Monthly breakdown
        Map<String, List<Invoice>> invoicesByMonth = new TreeMap<>();
        for (Invoice inv : revenueInvoices) {
            invoicesByMonth.computeIfAbsent(YearMonth.from(toLocalDate(inv, zone)).toString(), k -> new ArrayList<>())
                    .add(inv);
        }
        Map<String, List<InvoiceItem>> itemsByMonth = new HashMap<>();
        for (InvoiceItem item : soldItems) {
            itemsByMonth.computeIfAbsent(YearMonth.from(toLocalDate(item.getInvoice(), zone)).toString(),
                    k -> new ArrayList<>()).add(item);
        }
        Map<String, BigDecimal> expByMonth = new HashMap<>();
        for (Expense exp : activeExpenses) {
            expByMonth.merge(YearMonth.from(exp.getIncurredOn()).toString(), exp.getAmount(), BigDecimal::add);
        }

        TreeMap<String, Boolean> months = new TreeMap<>();
        invoicesByMonth.keySet().forEach(m -> months.put(m, Boolean.TRUE));
        expByMonth.keySet().forEach(m -> months.put(m, Boolean.TRUE));

        List<MonthlyProfitComparison> monthly = new ArrayList<>();
        for (String m : months.keySet()) {
            BigDecimal mNetRev = sumInvoices(invoicesByMonth.getOrDefault(m, List.of()), Invoice::getTaxableAmount);
            BigDecimal mExp = expByMonth.getOrDefault(m, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            ProfitSummary mProfit = computeProfitSummary(itemsByMonth.getOrDefault(m, List.of()), mNetRev, mExp);
            monthly.add(new MonthlyProfitComparison(
                    m,
                    mNetRev,
                    mProfit.cogs(),
                    mExp,
                    mProfit.grossProfit(),
                    mProfit.netProfit(),
                    mProfit.profitAvailable()
            ));
        }

        List<String> methodologyNotes = List.of(
                "Revenue base excludes tax (sum of invoice.taxable_amount) across ISSUED, PARTIALLY_PAID, and PAID invoices; DRAFT, CANCELLED, and VOID invoices are excluded.",
                "COGS is computed strictly from invoice_items.cost_price_snapshot captured at the time of sale; current products.cost_price is never backfilled or substituted.",
                "When any sold line item in the queried range lacks cost_price_snapshot, grossProfit and netProfit are reported as unavailable (null).",
                "Operating expenses include only ACTIVE expense records; CANCELLED expenses are excluded."
        );

        return new ProfitAnalyticsResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                netRevenue,
                grossSales,
                summary.cogs(),
                summary.grossProfit(),
                totalExpenses,
                summary.netProfit(),
                grossMargin,
                netMargin,
                summary.profitAvailable(),
                summary.totalItems(),
                summary.itemsWithCost(),
                summary.costCoveragePercent(),
                summary.unavailableReason(),
                methodologyNotes,
                monthly
        );
    }

    public ExpenseAnalyticsResponse getExpenseAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);
        ZoneId zone = range.zoneId();

        List<Expense> activeExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.fromDate(), range.toDate()
                );
        List<Expense> cancelledExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.CANCELLED, range.fromDate(), range.toDate()
                );
        List<Expense> prevActiveExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.prevFromDate(), range.prevToDate()
                );
        List<Invoice> revenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
                );

        BigDecimal totalActive = sumExpenses(activeExpenses);
        BigDecimal totalCancelled = sumExpenses(cancelledExpenses);
        BigDecimal prevTotal = sumExpenses(prevActiveExpenses);

        Map<String, List<Expense>> byCategory = new LinkedHashMap<>();
        for (Expense e : activeExpenses) {
            byCategory.computeIfAbsent(e.getCategory(), k -> new ArrayList<>()).add(e);
        }

        List<CategoryBreakdown> breakdown = new ArrayList<>();
        for (Map.Entry<String, List<Expense>> entry : byCategory.entrySet()) {
            BigDecimal catTotal = sumExpenses(entry.getValue());
            BigDecimal share = totalActive.compareTo(BigDecimal.ZERO) > 0
                    ? catTotal.multiply(ONE_HUNDRED).divide(totalActive, 2, RoundingMode.HALF_UP)
                    : zero();
            breakdown.add(new CategoryBreakdown(
                    entry.getKey(),
                    entry.getValue().size(),
                    catTotal,
                    share
            ));
        }
        breakdown.sort(Comparator.comparing(CategoryBreakdown::totalAmount).reversed());

        Map<String, BigDecimal> expByMonth = new TreeMap<>();
        for (Expense e : activeExpenses) {
            expByMonth.merge(YearMonth.from(e.getIncurredOn()).toString(), e.getAmount(), BigDecimal::add);
        }
        Map<String, BigDecimal> revByMonth = new HashMap<>();
        for (Invoice inv : revenueInvoices) {
            revByMonth.merge(YearMonth.from(toLocalDate(inv, zone)).toString(), inv.getTaxableAmount(), BigDecimal::add);
        }
        TreeMap<String, Boolean> allMonths = new TreeMap<>();
        expByMonth.keySet().forEach(m -> allMonths.put(m, Boolean.TRUE));
        revByMonth.keySet().forEach(m -> allMonths.put(m, Boolean.TRUE));

        List<MonthlyExpenseTrend> monthlyTrends = new ArrayList<>();
        for (String month : allMonths.keySet()) {
            monthlyTrends.add(new MonthlyExpenseTrend(
                    month,
                    expByMonth.getOrDefault(month, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP),
                    revByMonth.getOrDefault(month, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
            ));
        }

        return new ExpenseAnalyticsResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                totalActive,
                activeExpenses.size(),
                cancelledExpenses.size(),
                totalCancelled,
                prevTotal,
                computeGrowthPercent(totalActive, prevTotal),
                breakdown,
                monthlyTrends
        );
    }

    public GstAnalyticsResponse getGstAnalytics(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            int page,
            int size
    ) {
        Business business = loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);

        List<Invoice> revenueInvoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
                );
        List<InvoiceItem> soldItems = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, REVENUE_STATUSES, range.fromInstant(), range.toInstant()
        );

        BigDecimal totalTaxable = sumInvoices(revenueInvoices, Invoice::getTaxableAmount);
        BigDecimal totalCgst = sumInvoices(revenueInvoices, Invoice::getCgstAmount);
        BigDecimal totalSgst = sumInvoices(revenueInvoices, Invoice::getSgstAmount);
        BigDecimal totalIgst = sumInvoices(revenueInvoices, Invoice::getIgstAmount);
        BigDecimal totalTax = sumInvoices(revenueInvoices, Invoice::getTaxAmount);
        BigDecimal totalAmount = sumInvoices(revenueInvoices, Invoice::getTotalAmount);

        Map<BigDecimal, List<InvoiceItem>> byRate = new TreeMap<>();
        for (InvoiceItem item : soldItems) {
            BigDecimal rate = item.getTaxRatePercent().setScale(2, RoundingMode.HALF_UP);
            byRate.computeIfAbsent(rate, k -> new ArrayList<>()).add(item);
        }

        List<RateSlabSummary> slabs = new ArrayList<>();
        for (Map.Entry<BigDecimal, List<InvoiceItem>> entry : byRate.entrySet()) {
            List<InvoiceItem> rows = entry.getValue();
            slabs.add(new RateSlabSummary(
                    entry.getKey(),
                    sumItems(rows, InvoiceItem::getTaxableAmount),
                    sumItems(rows, InvoiceItem::getCgstAmount),
                    sumItems(rows, InvoiceItem::getSgstAmount),
                    sumItems(rows, InvoiceItem::getIgstAmount),
                    sumItems(rows, InvoiceItem::getTaxAmount)
            ));
        }

        List<InvoiceTaxRow> taxRows = revenueInvoices.stream()
                .map(inv -> new InvoiceTaxRow(
                        inv.getId(),
                        inv.getInvoiceNumber(),
                        inv.getIssuedAt(),
                        inv.getCustomerNameSnapshot() != null ? inv.getCustomerNameSnapshot() : "Walk-in Customer",
                        inv.getCustomerGstinSnapshot(),
                        inv.getSupplyType().name(),
                        inv.getStatus().name(),
                        inv.getTaxableAmount(),
                        inv.getCgstAmount(),
                        inv.getSgstAmount(),
                        inv.getIgstAmount(),
                        inv.getTaxAmount(),
                        inv.getTotalAmount()
                ))
                .toList();

        return new GstAnalyticsResponse(
                business.getCurrencyCode(),
                toMetadata(range),
                revenueInvoices.size(),
                totalTaxable,
                totalCgst,
                totalSgst,
                totalIgst,
                totalTax,
                totalAmount,
                slabs,
                paginateList(taxRows, page, size)
        );
    }

    public Business loadBusiness(UUID businessId) {
        return businessRepository.findById(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
    }

    public DateRangeMetadata toMetadata(ResolvedDateRange range) {
        return new DateRangeMetadata(
                range.preset().name(),
                range.zoneId().getId(),
                range.fromDate(),
                range.toDate(),
                range.prevFromDate(),
                range.prevToDate()
        );
    }

    public <T> PageResponse<T> paginateList(List<T> all, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int totalElements = all.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalElements);
        int toIndex = Math.min(fromIndex + safeSize, totalElements);
        List<T> slice = all.subList(fromIndex, toIndex);
        return new PageResponse<>(
                slice,
                safePage,
                safeSize,
                totalElements,
                totalPages,
                safePage == 0,
                totalPages == 0 || safePage >= totalPages - 1
        );
    }

    private record ProfitSummary(
            BigDecimal cogs,
            BigDecimal grossProfit,
            BigDecimal netProfit,
            boolean profitAvailable,
            int totalItems,
            int itemsWithCost,
            BigDecimal costCoveragePercent,
            String unavailableReason
    ) {
    }

    private ProfitSummary computeProfitSummary(
            List<InvoiceItem> items,
            BigDecimal netRevenue,
            BigDecimal activeExpenses
    ) {
        int totalItems = items.size();
        if (totalItems == 0) {
            BigDecimal zero = zero();
            BigDecimal gross = netRevenue.setScale(2, RoundingMode.HALF_UP);
            BigDecimal net = gross.subtract(activeExpenses).setScale(2, RoundingMode.HALF_UP);
            return new ProfitSummary(zero, gross, net, true, 0, 0,
                    ONE_HUNDRED.setScale(2, RoundingMode.HALF_UP), null);
        }

        int withCost = 0;
        BigDecimal cogs = BigDecimal.ZERO;
        for (InvoiceItem item : items) {
            if (item.getCostPriceSnapshot() != null) {
                withCost++;
                cogs = cogs.add(
                        item.getCostPriceSnapshot().multiply(BigDecimal.valueOf(item.getQuantity()))
                );
            }
        }

        BigDecimal coverage = BigDecimal.valueOf(withCost)
                .multiply(ONE_HUNDRED)
                .divide(BigDecimal.valueOf(totalItems), 2, RoundingMode.HALF_UP);

        if (withCost < totalItems) {
            int missing = totalItems - withCost;
            return new ProfitSummary(
                    null,
                    null,
                    null,
                    false,
                    totalItems,
                    withCost,
                    coverage,
                    "Profit is unavailable because " + missing + " of " + totalItems
                            + " sold item line(s) lack a recorded cost snapshot."
            );
        }

        BigDecimal scaledCogs = cogs.setScale(2, RoundingMode.HALF_UP);
        BigDecimal grossProfit = netRevenue.subtract(scaledCogs).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netProfit = grossProfit.subtract(activeExpenses).setScale(2, RoundingMode.HALF_UP);
        return new ProfitSummary(scaledCogs, grossProfit, netProfit, true, totalItems, withCost, coverage, null);
    }

    private List<CategoryPerformance> computeCategoryPerformance(UUID businessId, List<InvoiceItem> soldItems) {
        Map<UUID, String> productCategoryNames = loadProductCategoryNames(businessId);
        Map<String, List<InvoiceItem>> byCat = new LinkedHashMap<>();
        for (InvoiceItem item : soldItems) {
            String catName = productCategoryNames.getOrDefault(item.getProductId(), "Uncategorized");
            byCat.computeIfAbsent(catName, k -> new ArrayList<>()).add(item);
        }

        List<CategoryPerformance> result = new ArrayList<>();
        for (Map.Entry<String, List<InvoiceItem>> entry : byCat.entrySet()) {
            long units = entry.getValue().stream().mapToLong(InvoiceItem::getQuantity).sum();
            BigDecimal netRev = sumItems(entry.getValue(), InvoiceItem::getTaxableAmount);
            BigDecimal gross = sumItems(entry.getValue(), InvoiceItem::getLineTotal);
            result.add(new CategoryPerformance(entry.getKey(), units, netRev, gross));
        }
        result.sort(Comparator.comparing(CategoryPerformance::netRevenue).reversed());
        return result;
    }

    private Map<UUID, String> loadProductCategoryNames(UUID businessId) {
        Map<UUID, String> categories = categoryRepository.findAllByBusinessIdOrderByNameAsc(businessId)
                .stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
        Map<UUID, String> productCats = new HashMap<>();
        for (Product product : productRepository.findAllByBusinessIdOrderByNameAsc(businessId)) {
            String catName = product.getCategoryId() != null
                    ? categories.getOrDefault(product.getCategoryId(), "Uncategorized")
                    : "Uncategorized";
            productCats.put(product.getId(), catName);
        }
        return productCats;
    }

    private List<SalesBucket> aggregateSalesBuckets(
            List<Invoice> invoices,
            java.util.function.Function<Invoice, String> bucketFn
    ) {
        Map<String, List<Invoice>> grouped = new TreeMap<>();
        for (Invoice inv : invoices) {
            grouped.computeIfAbsent(bucketFn.apply(inv), k -> new ArrayList<>()).add(inv);
        }
        List<SalesBucket> buckets = new ArrayList<>();
        for (Map.Entry<String, List<Invoice>> entry : grouped.entrySet()) {
            List<Invoice> rows = entry.getValue();
            buckets.add(new SalesBucket(
                    entry.getKey(),
                    rows.size(),
                    sumInvoices(rows, Invoice::getTaxableAmount),
                    sumInvoices(rows, Invoice::getTotalAmount),
                    sumInvoices(rows, Invoice::getTaxAmount)
            ));
        }
        return buckets;
    }

    private List<Invoice> filterRevenueInvoices(List<Invoice> all) {
        return all.stream()
                .filter(i -> REVENUE_STATUSES.contains(i.getStatus()))
                .toList();
    }

    private BigDecimal sumInvoices(List<Invoice> invoices, java.util.function.Function<Invoice, BigDecimal> getter) {
        return invoices.stream()
                .map(getter)
                .filter(v -> v != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal sumItems(List<InvoiceItem> items, java.util.function.Function<InvoiceItem, BigDecimal> getter) {
        return items.stream()
                .map(getter)
                .filter(v -> v != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal sumExpenses(List<Expense> expenses) {
        return expenses.stream()
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal computeGrowthPercent(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(ONE_HUNDRED)
                .divide(previous, 2, RoundingMode.HALF_UP);
    }

    private LocalDate toLocalDate(Invoice invoice, ZoneId zone) {
        return ZonedDateTime.ofInstant(invoice.getIssuedAt(), zone).toLocalDate();
    }

    private String formatBucketKey(LocalDate date, String granularity) {
        return "MONTHLY".equals(granularity) ? YearMonth.from(date).toString() : date.toString();
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
