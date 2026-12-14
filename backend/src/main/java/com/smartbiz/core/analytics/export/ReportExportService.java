package com.smartbiz.core.analytics.export;

import com.smartbiz.core.analytics.AnalyticsService;
import com.smartbiz.core.analytics.DateRangeResolver;
import com.smartbiz.core.analytics.DateRangeResolver.DateRangePreset;
import com.smartbiz.core.analytics.DateRangeResolver.ResolvedDateRange;
import com.smartbiz.core.analytics.InventoryCustomerAnalyticsService;
import com.smartbiz.core.analytics.dto.CustomerAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ExpenseAnalyticsResponse;
import com.smartbiz.core.analytics.dto.GstAnalyticsResponse;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ProfitAnalyticsResponse;
import com.smartbiz.core.analytics.dto.SalesAnalyticsResponse;
import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.ExpenseRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ReportExportService {

    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private final AnalyticsService analyticsService;
    private final InventoryCustomerAnalyticsService inventoryCustomerAnalyticsService;
    private final DateRangeResolver dateRangeResolver;
    private final ExpenseRepository expenseRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ReportPdfGenerator pdfGenerator;
    private final ExcelReportExporter excelExporter;

    public ReportExportService(
            AnalyticsService analyticsService,
            InventoryCustomerAnalyticsService inventoryCustomerAnalyticsService,
            DateRangeResolver dateRangeResolver,
            ExpenseRepository expenseRepository,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            ReportPdfGenerator pdfGenerator,
            ExcelReportExporter excelExporter
    ) {
        this.analyticsService = analyticsService;
        this.inventoryCustomerAnalyticsService = inventoryCustomerAnalyticsService;
        this.dateRangeResolver = dateRangeResolver;
        this.expenseRepository = expenseRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.pdfGenerator = pdfGenerator;
        this.excelExporter = excelExporter;
    }

    public record ExportedReport(
            String fileName,
            String contentType,
            byte[] bytes
    ) {
    }

    public ExportedReport exportReport(
            UUID businessId,
            String reportTypeRaw,
            String formatRaw,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            boolean includeCostValuation
    ) {
        String reportType = reportTypeRaw.trim().toLowerCase(Locale.ROOT);
        String format = formatRaw.trim().toLowerCase(Locale.ROOT);

        ReportTableModel model = switch (reportType) {
            case "sales" -> buildSalesModel(businessId, preset, from, to, tz);
            case "profit" -> buildProfitModel(businessId, preset, from, to, tz);
            case "gst" -> buildGstModel(businessId, preset, from, to, tz);
            case "inventory" -> buildInventoryModel(businessId, preset, from, to, tz, includeCostValuation);
            case "expenses" -> buildExpenseModel(businessId, preset, from, to, tz);
            case "customers" -> buildCustomerModel(businessId, preset, from, to, tz);
            default -> throw new BadRequestException(
                    "Unsupported reportType '" + reportTypeRaw + "'. Expected sales, profit, gst, inventory, expenses, or customers."
            );
        };

        String baseName = "smartbiz-" + reportType + "-report";
        return switch (format) {
            case "pdf" -> new ExportedReport(
                    baseName + ".pdf",
                    "application/pdf",
                    pdfGenerator.render(model)
            );
            case "xlsx" -> new ExportedReport(
                    baseName + ".xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    excelExporter.export(model)
            );
            default -> throw new BadRequestException(
                    "Unsupported export format '" + formatRaw + "'. Expected pdf or xlsx."
            );
        };
    }

    private ReportTableModel buildSalesModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        SalesAnalyticsResponse sales = analyticsService.getSalesAnalytics(businessId, preset, from, to, tz);
        String subtitle = buildSubtitle(business, sales.period().fromDate().toString(),
                sales.period().toDate().toString(), sales.period().timezone());

        List<String> summary = List.of(
                "Total Sales (Incl. Tax): " + sales.totalSales() + " " + sales.currencyCode()
                        + " | Net Revenue (Excl. Tax): " + sales.netRevenue() + " " + sales.currencyCode(),
                "Invoices: " + sales.totalInvoices() + " | Cancelled: " + sales.cancelledInvoices()
                        + " | Avg Order Value: " + sales.averageOrderValue() + " " + sales.currencyCode()
        );

        List<String> headers = List.of("Date", "Invoices", "Net Revenue", "Tax", "Total Sales");
        List<List<Object>> rows = sales.dailySales().stream()
                .map(b -> List.<Object>of(
                        b.periodLabel(),
                        b.invoiceCount(),
                        b.netRevenue(),
                        b.taxAmount(),
                        b.grossSales()
                ))
                .toList();

        return new ReportTableModel("Sales Report", "SmartBiz Sales Report", subtitle, headers, rows, summary);
    }

    private ReportTableModel buildGstModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        GstAnalyticsResponse gst = analyticsService.getGstAnalytics(businessId, preset, from, to, tz, 0, 10_000);
        java.time.ZoneId reportZone = dateRangeResolver.resolveZone(tz);
        DateTimeFormatter issuedFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(reportZone);
        String subtitle = buildSubtitle(business, gst.period().fromDate().toString(),
                gst.period().toDate().toString(), gst.period().timezone());

        List<String> summary = List.of(
                "Taxable: " + gst.totalTaxableAmount() + " | CGST: " + gst.totalCgstAmount()
                        + " | SGST: " + gst.totalSgstAmount() + " | IGST: " + gst.totalIgstAmount(),
                "Total Tax Collected: " + gst.totalTaxCollected() + " " + gst.currencyCode()
                        + " | Invoice Total: " + gst.totalInvoiceAmount() + " " + gst.currencyCode()
        );

        List<String> headers = List.of(
                "Invoice #", "Issued At", "Customer", "Supply", "Taxable", "CGST", "SGST", "IGST", "Total"
        );
        List<List<Object>> rows = gst.invoices().content().stream()
                .map(r -> List.<Object>of(
                        r.invoiceNumber(),
                        issuedFormatter.format(r.issuedAt()),
                        r.customerName(),
                        r.supplyType(),
                        r.taxableAmount(),
                        r.cgstAmount(),
                        r.sgstAmount(),
                        r.igstAmount(),
                        r.totalAmount()
                ))
                .toList();

        return new ReportTableModel("GST Report", "SmartBiz GST Tax Report", subtitle, headers, rows, summary);
    }

    private ReportTableModel buildInventoryModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz,
            boolean includeCostValuation
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        InventoryAnalyticsResponse inv = inventoryCustomerAnalyticsService.getInventoryAnalytics(
                businessId, preset, from, to, tz, includeCostValuation
        );
        String subtitle = buildSubtitle(business, inv.period().fromDate().toString(),
                inv.period().toDate().toString(), inv.period().timezone());

        String costText = includeCostValuation && inv.totalCostValuation() != null
                ? inv.totalCostValuation() + " " + inv.currencyCode()
                : "Unavailable / Restricted";
        List<String> summary = List.of(
                "Active Products: " + inv.totalActiveProducts() + " | Units On Hand: " + inv.totalUnitsOnHand()
                        + " | Low Stock: " + inv.lowStockCount() + " | Out of Stock: " + inv.outOfStockCount(),
                "Retail Valuation: " + inv.totalRetailValuation() + " " + inv.currencyCode()
                        + " | Cost Valuation: " + costText
        );

        Map<UUID, String> categoryNames = categoryRepository.findAllByBusinessIdOrderByNameAsc(businessId)
                .stream()
                .collect(Collectors.toMap(c -> c.getId(), c -> c.getName()));
        List<Product> products = productRepository.findAllByBusinessIdAndActiveTrueOrderByNameAsc(businessId);

        List<String> headers = includeCostValuation
                ? List.of("SKU", "Product", "Category", "Stock", "Threshold", "Selling Price", "Cost Price", "Retail Value")
                : List.of("SKU", "Product", "Category", "Stock", "Threshold", "Selling Price", "Retail Value");

        List<List<Object>> rows = new ArrayList<>();
        for (Product p : products) {
            String cat = p.getCategoryId() != null
                    ? categoryNames.getOrDefault(p.getCategoryId(), "Uncategorized")
                    : "Uncategorized";
            BigDecimal retailVal = p.getUnitPrice().multiply(BigDecimal.valueOf(p.getStockQuantity()));
            if (includeCostValuation) {
                rows.add(List.of(
                        p.getSku(),
                        p.getName(),
                        cat,
                        p.getStockQuantity(),
                        p.getReorderLevel(),
                        p.getUnitPrice(),
                        p.getCostPrice() != null ? p.getCostPrice() : "-",
                        retailVal
                ));
            } else {
                rows.add(List.of(
                        p.getSku(),
                        p.getName(),
                        cat,
                        p.getStockQuantity(),
                        p.getReorderLevel(),
                        p.getUnitPrice(),
                        retailVal
                ));
            }
        }

        return new ReportTableModel("Inventory Report", "SmartBiz Inventory Valuation Report", subtitle, headers, rows, summary);
    }

    private ReportTableModel buildExpenseModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        ResolvedDateRange range = dateRangeResolver.resolve(preset, from, to, tz);
        ExpenseAnalyticsResponse expSummary = analyticsService.getExpenseAnalytics(businessId, preset, from, to, tz);
        List<Expense> activeRows = expenseRepository
                .findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
                        businessId, ExpenseStatus.ACTIVE, range.fromDate(), range.toDate()
                );

        String subtitle = buildSubtitle(business, range.fromDate().toString(),
                range.toDate().toString(), range.zoneId().getId());

        List<String> summary = List.of(
                "Total Active Expenses: " + expSummary.totalActiveExpenses() + " " + expSummary.currencyCode()
                        + " | Active Entries: " + expSummary.activeExpenseCount()
                        + " | Excluded Cancelled: " + expSummary.cancelledExpenseCount()
        );

        List<String> headers = List.of("Date", "Category", "Title", "Amount", "Notes");
        List<List<Object>> rows = activeRows.stream()
                .map(e -> List.<Object>of(
                        e.getIncurredOn().toString(),
                        e.getCategory(),
                        e.getTitle(),
                        e.getAmount(),
                        e.getNotes() != null ? e.getNotes() : ""
                ))
                .toList();

        return new ReportTableModel("Expense Report", "SmartBiz Active Expense Report", subtitle, headers, rows, summary);
    }

    private ReportTableModel buildProfitModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        ProfitAnalyticsResponse profit = analyticsService.getProfitAnalytics(businessId, preset, from, to, tz);
        String subtitle = buildSubtitle(business, profit.period().fromDate().toString(),
                profit.period().toDate().toString(), profit.period().timezone());

        List<String> summary = List.of(
                "Net Revenue: " + profit.netRevenue() + " " + profit.currencyCode()
                        + " | Active Expenses: " + profit.totalExpenses() + " " + profit.currencyCode(),
                profit.profitAvailable()
                        ? "COGS: " + profit.cogs() + " | Gross Profit: " + profit.grossProfit()
                        + " | Net Profit: " + profit.netProfit()
                        : "Profit Unavailable (" + profit.costCoveragePercent() + "% cost coverage)"
        );

        List<String> headers = List.of("Month", "Net Revenue", "COGS", "Expenses", "Gross Profit", "Net Profit");
        List<List<Object>> rows = profit.monthlyComparison().stream()
                .map(m -> List.<Object>of(
                        m.monthLabel(),
                        m.netRevenue(),
                        m.profitAvailable() && m.cogs() != null ? m.cogs() : "Unavailable",
                        m.expenses(),
                        m.profitAvailable() && m.grossProfit() != null ? m.grossProfit() : "Unavailable",
                        m.profitAvailable() && m.netProfit() != null ? m.netProfit() : "Unavailable"
                ))
                .toList();

        return new ReportTableModel("Profit Report", "SmartBiz Profit & Loss Report", subtitle, headers, rows, summary);
    }

    private ReportTableModel buildCustomerModel(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        Business business = analyticsService.loadBusiness(businessId);
        CustomerAnalyticsResponse cust = inventoryCustomerServiceHelper(businessId, preset, from, to, tz);
        String subtitle = buildSubtitle(business, cust.period().fromDate().toString(),
                cust.period().toDate().toString(), cust.period().timezone());

        List<String> summary = List.of(
                "Active Customers: " + cust.totalActiveCustomers()
                        + " | Ordering Customers: " + cust.customersWithOrdersInPeriod()
                        + " | Repeat: " + cust.repeatCustomersCount(),
                "Identified Customer Spend: " + cust.totalIdentifiedCustomerSpend() + " " + cust.currencyCode()
                        + " | Walk-in Spend: " + cust.walkInSpend() + " " + cust.currencyCode()
        );

        List<String> headers = List.of("Code", "Customer", "Orders", "Lifetime Orders", "Total Spend", "AOV", "Outstanding");
        List<List<Object>> rows = cust.topCustomers().content().stream()
                .map(c -> List.<Object>of(
                        c.customerCode() != null ? c.customerCode() : "-",
                        c.customerName(),
                        c.orderCountInPeriod(),
                        c.lifetimeOrderCount(),
                        c.totalSpendInPeriod(),
                        c.averageOrderValue(),
                        c.outstandingBalance()
                ))
                .toList();

        return new ReportTableModel("Customer Report", "SmartBiz Customer Analytics Report", subtitle, headers, rows, summary);
    }

    private CustomerAnalyticsResponse inventoryCustomerServiceHelper(
            UUID businessId,
            DateRangePreset preset,
            String from,
            String to,
            String tz
    ) {
        return inventoryCustomerAnalyticsService.getCustomerAnalytics(businessId, preset, from, to, tz, 0, 10_000);
    }

    private String buildSubtitle(Business business, String from, String to, String tz) {
        String gstinPart = business.getGstin() != null ? " | GSTIN: " + business.getGstin() : "";
        return "Business: " + business.getName() + gstinPart + " | Period: " + from + " to " + to + " (" + tz + ")";
    }
}
