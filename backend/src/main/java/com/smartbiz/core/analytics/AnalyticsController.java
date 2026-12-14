package com.smartbiz.core.analytics;

import com.smartbiz.core.analytics.DateRangeResolver.DateRangePreset;
import com.smartbiz.core.analytics.ai.AiAnalyticsService;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiForecastApiResponse;
import com.smartbiz.core.analytics.ai.dto.AiPayloads.AiInsightsApiResponse;
import com.smartbiz.core.analytics.dto.AnalyticsOverviewResponse;
import com.smartbiz.core.analytics.dto.CustomerAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ExpenseAnalyticsResponse;
import com.smartbiz.core.analytics.dto.GstAnalyticsResponse;
import com.smartbiz.core.analytics.dto.InventoryAnalyticsResponse;
import com.smartbiz.core.analytics.dto.ProfitAnalyticsResponse;
import com.smartbiz.core.analytics.dto.RevenueTrendsResponse;
import com.smartbiz.core.analytics.dto.SalesAnalyticsResponse;
import com.smartbiz.core.analytics.dto.TopProductsAnalyticsResponse;
import com.smartbiz.core.analytics.export.ReportExportService;
import com.smartbiz.core.analytics.export.ReportExportService.ExportedReport;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.SmartBizPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final InventoryCustomerAnalyticsService inventoryCustomerService;
    private final ReportExportService exportService;
    private final AiAnalyticsService aiAnalyticsService;
    private final BusinessAccessGuard accessGuard;

    public AnalyticsController(
            AnalyticsService analyticsService,
            InventoryCustomerAnalyticsService inventoryCustomerService,
            ReportExportService exportService,
            AiAnalyticsService aiAnalyticsService,
            BusinessAccessGuard accessGuard
    ) {
        this.analyticsService = analyticsService;
        this.inventoryCustomerService = inventoryCustomerService;
        this.exportService = exportService;
        this.aiAnalyticsService = aiAnalyticsService;
        this.accessGuard = accessGuard;
    }

    @GetMapping("/overview")
    public ResponseEntity<AnalyticsOverviewResponse> getOverview(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getOverview(m.getBusiness().getId(), preset, from, to, tz)
        );
    }

    @GetMapping("/sales")
    public ResponseEntity<SalesAnalyticsResponse> getSalesAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getSalesAnalytics(m.getBusiness().getId(), preset, from, to, tz)
        );
    }

    @GetMapping("/revenue-trends")
    public ResponseEntity<RevenueTrendsResponse> getRevenueTrends(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "DAILY") String granularity
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getRevenueTrends(m.getBusiness().getId(), preset, from, to, tz, granularity)
        );
    }

    @GetMapping("/top-products")
    public ResponseEntity<TopProductsAnalyticsResponse> getTopProducts(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getTopProducts(m.getBusiness().getId(), preset, from, to, tz, page, size)
        );
    }

    @GetMapping("/profit")
    public ResponseEntity<ProfitAnalyticsResponse> getProfitAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getProfitAnalytics(m.getBusiness().getId(), preset, from, to, tz)
        );
    }

    @GetMapping("/expenses")
    public ResponseEntity<ExpenseAnalyticsResponse> getExpenseAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getExpenseAnalytics(m.getBusiness().getId(), preset, from, to, tz)
        );
    }

    @GetMapping("/gst")
    public ResponseEntity<GstAnalyticsResponse> getGstAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                analyticsService.getGstAnalytics(m.getBusiness().getId(), preset, from, to, tz, page, size)
        );
    }

    @GetMapping("/inventory")
    public ResponseEntity<InventoryAnalyticsResponse> getInventoryAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusiness(principal);
        boolean includeCost = m.getRole() != Role.STAFF;
        return ResponseEntity.ok(
                inventoryCustomerService.getInventoryAnalytics(
                        m.getBusiness().getId(), preset, from, to, tz, includeCost
                )
        );
    }

    @GetMapping("/customers")
    public ResponseEntity<CustomerAnalyticsResponse> getCustomerAnalytics(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                inventoryCustomerService.getCustomerAnalytics(
                        m.getBusiness().getId(), preset, from, to, tz, page, size
                )
        );
    }

    @GetMapping("/exports/{reportType}")
    public ResponseEntity<byte[]> exportReport(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable String reportType,
            @RequestParam(defaultValue = "pdf") String format,
            @RequestParam(required = false) DateRangePreset preset,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String tz
    ) {
        String normalizedType = reportType.trim().toLowerCase(Locale.ROOT);
        BusinessMembership m = "inventory".equals(normalizedType)
                ? accessGuard.requireActiveBusiness(principal)
                : accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);

        boolean includeCost = m.getRole() != Role.STAFF;
        ExportedReport exported = exportService.exportReport(
                m.getBusiness().getId(),
                reportType,
                format,
                preset,
                from,
                to,
                tz,
                includeCost
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(exported.contentType()));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(exported.fileName()).build()
        );
        return new ResponseEntity<>(exported.bytes(), headers, HttpStatus.OK);
    }

    @GetMapping("/ai/forecast")
    public ResponseEntity<AiForecastApiResponse> getAiForecast(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(defaultValue = "14") int horizonDays,
            @RequestParam(defaultValue = "60") int lookbackDays,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                aiAnalyticsService.getForecast(m.getBusiness().getId(), horizonDays, lookbackDays, tz)
        );
    }

    @GetMapping("/ai/insights")
    public ResponseEntity<AiInsightsApiResponse> getAiInsights(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(defaultValue = "60") int lookbackDays,
            @RequestParam(required = false) String tz
    ) {
        BusinessMembership m = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                aiAnalyticsService.getInsights(m.getBusiness().getId(), lookbackDays, tz)
        );
    }
}
