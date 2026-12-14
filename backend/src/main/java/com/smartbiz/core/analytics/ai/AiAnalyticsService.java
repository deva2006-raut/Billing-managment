package com.smartbiz.core.analytics.ai;

import com.smartbiz.core.analytics.AnalyticsService;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiForecastApiResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiInsightsApiResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.DailyMetricPoint;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.ProductDemandInput;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyForecastRequest;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.PyInsightsRequest;
import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.ExpenseRepository;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.InvoiceItemRepository;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AiAnalyticsService {

    private final AnalyticsService analyticsService;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductRepository productRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final AiServiceClient aiServiceClient;

    public AiAnalyticsService(
            AnalyticsService analyticsService,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            ExpenseRepository expenseRepository,
            ProductRepository productRepository,
            InventoryTransactionRepository transactionRepository,
            AiServiceClient aiServiceClient
    ) {
        this.analyticsService = analyticsService;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.expenseRepository = expenseRepository;
        this.productRepository = productRepository;
        this.transactionRepository = transactionRepository;
        this.aiServiceClient = aiServiceClient;
    }

    public AiForecastApiResponse getForecast(UUID businessId, int horizonDays, int lookbackDays, String tz) {
        if (horizonDays < 1 || horizonDays > 90) {
            throw new BadRequestException("horizonDays must be between 1 and 90.");
        }
        AggregatedInput input = buildAggregatedInput(businessId, lookbackDays, tz);
        PyForecastRequest req = new PyForecastRequest(
                businessId.toString(),
                input.currencyCode(),
                horizonDays,
                input.dailySeries(),
                input.products()
        );
        return aiServiceClient.fetchForecast(req);
    }

    public AiInsightsApiResponse getInsights(UUID businessId, int lookbackDays, String tz) {
        AggregatedInput input = buildAggregatedInput(businessId, lookbackDays, tz);
        PyInsightsRequest req = new PyInsightsRequest(
                businessId.toString(),
                input.currencyCode(),
                input.dailySeries(),
                input.products(),
                input.profitAvailable(),
                input.costCoveragePercent()
        );
        return aiServiceClient.fetchInsights(req);
    }

    private record AggregatedInput(
            String currencyCode,
            List<DailyMetricPoint> dailySeries,
            List<ProductDemandInput> products,
            boolean profitAvailable,
            BigDecimal costCoveragePercent
    ) {
    }

    private AggregatedInput buildAggregatedInput(UUID businessId, int lookbackDays, String tz) {
        if (lookbackDays < 7 || lookbackDays > 365) {
            throw new BadRequestException("lookbackDays must be between 7 and 365.");
        }
        ZoneId zoneId = resolveZone(tz);
        Business business = analyticsService.loadBusiness(businessId);

        LocalDate endDate = LocalDate.now(zoneId);
        LocalDate startDate = endDate.minusDays(lookbackDays - 1L);
        Instant fromInstant = startDate.atStartOfDay(zoneId).toInstant();
        Instant toInstant = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().minusNanos(1);

        List<Invoice> invoices = invoiceRepository
                .findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
                        businessId, AnalyticsService.REVENUE_STATUSES, fromInstant, toInstant
                );
        List<InvoiceItem> items = invoiceItemRepository.findAnalyticsItemsByBusinessAndPeriod(
                businessId, AnalyticsService.REVENUE_STATUSES, fromInstant, toInstant
        );
        List<Expense> activeExpenses = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, startDate, endDate
                );
        List<Product> products = productRepository.findAllByBusinessIdAndActiveTrueOrderByNameAsc(businessId);
        List<InventoryTransaction> transactions = transactionRepository
                .findAllByBusinessIdAndCreatedAtBetweenOrderByCreatedAtDesc(businessId, fromInstant, toInstant);

        Map<LocalDate, DailyAccumulator> byDate = new TreeMap<>();
        for (Invoice inv : invoices) {
            LocalDate day = ZonedDateTime.ofInstant(inv.getIssuedAt(), zoneId).toLocalDate();
            DailyAccumulator acc = byDate.computeIfAbsent(day, d -> new DailyAccumulator());
            acc.netRevenue = acc.netRevenue.add(inv.getTaxableAmount());
            acc.grossSales = acc.grossSales.add(inv.getTotalAmount());
            acc.invoiceCount++;
        }
        for (Expense exp : activeExpenses) {
            DailyAccumulator acc = byDate.computeIfAbsent(exp.getIncurredOn(), d -> new DailyAccumulator());
            acc.activeExpenses = acc.activeExpenses.add(exp.getAmount());
        }

        List<DailyMetricPoint> series = byDate.entrySet().stream()
                .map(e -> new DailyMetricPoint(
                        e.getKey(),
                        e.getValue().netRevenue.setScale(2, RoundingMode.HALF_UP),
                        e.getValue().grossSales.setScale(2, RoundingMode.HALF_UP),
                        e.getValue().invoiceCount,
                        e.getValue().activeExpenses.setScale(2, RoundingMode.HALF_UP)
                ))
                .toList();

        // Compute effective observed window days from earliest invoice/transaction when data exists
        LocalDate earliestActivity = byDate.isEmpty() ? endDate : byDate.keySet().iterator().next();
        int effectiveWindowDays = Math.max(1, (int) ChronoUnit.DAYS.between(earliestActivity, endDate) + 1);
        if (byDate.size() < 7) {
            effectiveWindowDays = byDate.size() > 0 ? byDate.size() : 1;
        }

        Map<UUID, Long> unitsOutByProduct = new HashMap<>();
        for (InventoryTransaction tx : transactions) {
            if (tx.getTransactionType() == InventoryTransactionType.STOCK_OUT
                    || tx.getTransactionType() == InventoryTransactionType.SALE) {
                unitsOutByProduct.merge(tx.getProductId(), (long) Math.abs(tx.getQuantityDelta()), Long::sum);
            }
        }

        List<ProductDemandInput> productInputs = new ArrayList<>(products.size());
        for (Product product : products) {
            productInputs.add(new ProductDemandInput(
                    product.getId().toString(),
                    product.getSku(),
                    product.getName(),
                    product.getStockQuantity(),
                    product.getReorderLevel(),
                    unitsOutByProduct.getOrDefault(product.getId(), 0L),
                    effectiveWindowDays
            ));
        }

        int totalItems = items.size();
        int withCost = (int) items.stream().filter(i -> i.getCostPriceSnapshot() != null).count();
        boolean profitAvailable = totalItems == 0 || withCost == totalItems;
        BigDecimal costCoverage = totalItems == 0
                ? BigDecimal.valueOf(100).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(withCost * 100.0 / totalItems).setScale(2, RoundingMode.HALF_UP);

        return new AggregatedInput(business.getCurrencyCode(), series, productInputs, profitAvailable, costCoverage);
    }

    private ZoneId resolveZone(String tz) {
        if (tz == null || tz.isBlank()) {
            return ZoneId.of("UTC");
        }
        try {
            return ZoneId.of(tz.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid timezone identifier: " + tz);
        }
    }

    private static final class DailyAccumulator {
        BigDecimal netRevenue = BigDecimal.ZERO;
        BigDecimal grossSales = BigDecimal.ZERO;
        long invoiceCount = 0;
        BigDecimal activeExpenses = BigDecimal.ZERO;
    }
}
