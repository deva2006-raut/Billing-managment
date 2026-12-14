package com.smartbiz.core.analytics.ai.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class AiPayloads {

    private AiPayloads() {
    }

    public record DailyMetricPoint(
            @JsonProperty("metric_date")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
            LocalDate metricDate,
            @JsonProperty("net_revenue") BigDecimal netRevenue,
            @JsonProperty("gross_sales") BigDecimal grossSales,
            @JsonProperty("invoice_count") long invoiceCount,
            @JsonProperty("active_expenses") BigDecimal activeExpenses
    ) {
    }

    public record ProductDemandInput(
            @JsonProperty("product_ref") String productRef,
            @JsonProperty("sku") String sku,
            @JsonProperty("product_name") String productName,
            @JsonProperty("current_stock") int currentStock,
            @JsonProperty("reorder_level") int reorderLevel,
            @JsonProperty("units_sold_in_window") long unitsSoldInWindow,
            @JsonProperty("window_days") int windowDays
    ) {
    }

    public record PyForecastRequest(
            @JsonProperty("business_ref") String businessRef,
            @JsonProperty("currency_code") String currencyCode,
            @JsonProperty("forecast_horizon_days") int forecastHorizonDays,
            @JsonProperty("daily_series") List<DailyMetricPoint> dailySeries,
            @JsonProperty("products") List<ProductDemandInput> products
    ) {
    }

    public record PyInsightsRequest(
            @JsonProperty("business_ref") String businessRef,
            @JsonProperty("currency_code") String currencyCode,
            @JsonProperty("daily_series") List<DailyMetricPoint> dailySeries,
            @JsonProperty("products") List<ProductDemandInput> products,
            @JsonProperty("profit_available") boolean profitAvailable,
            @JsonProperty("cost_coverage_percent") BigDecimal costCoveragePercent
    ) {
    }

    public record ForecastPointDto(
            @JsonProperty("forecast_date")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
            LocalDate forecastDate,
            @JsonProperty("predicted_revenue") BigDecimal predictedRevenue,
            @JsonProperty("lower_bound") BigDecimal lowerBound,
            @JsonProperty("upper_bound") BigDecimal upperBound,
            @JsonProperty("predicted_orders") int predictedOrders
    ) {
    }

    public record ProductDemandPredictionDto(
            @JsonProperty("product_ref") String productRef,
            @JsonProperty("sku") String sku,
            @JsonProperty("product_name") String productName,
            @JsonProperty("current_stock") int currentStock,
            @JsonProperty("reorder_level") int reorderLevel,
            @JsonProperty("avg_daily_demand") BigDecimal avgDailyDemand,
            @JsonProperty("predicted_demand_horizon") Integer predictedDemandHorizon,
            @JsonProperty("estimated_days_to_stockout") BigDecimal estimatedDaysToStockout,
            @JsonProperty("low_stock_risk") String lowStockRisk,
            @JsonProperty("recommended_reorder_qty") int recommendedReorderQty
    ) {
    }

    public record PyForecastResponse(
            @JsonProperty("status") String status,
            @JsonProperty("business_ref") String businessRef,
            @JsonProperty("currency_code") String currencyCode,
            @JsonProperty("forecast_period") String forecastPeriod,
            @JsonProperty("data_period_used") String dataPeriodUsed,
            @JsonProperty("data_points_count") int dataPointsCount,
            @JsonProperty("methodology") String methodology,
            @JsonProperty("confidence_level") String confidenceLevel,
            @JsonProperty("trend_direction") String trendDirection,
            @JsonProperty("predicted_total_revenue") BigDecimal predictedTotalRevenue,
            @JsonProperty("predictions") List<ForecastPointDto> predictions,
            @JsonProperty("product_predictions") List<ProductDemandPredictionDto> productPredictions,
            @JsonProperty("insufficient_data_reason") String insufficientDataReason,
            @JsonProperty("limitations") List<String> limitations
    ) {
    }

    public record AnomalyItemDto(
            @JsonProperty("anomaly_date")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
            LocalDate anomalyDate,
            @JsonProperty("metric") String metric,
            @JsonProperty("observed_value") BigDecimal observedValue,
            @JsonProperty("expected_baseline") BigDecimal expectedBaseline,
            @JsonProperty("z_score") BigDecimal zScore,
            @JsonProperty("severity") String severity,
            @JsonProperty("direction") String direction,
            @JsonProperty("summary") String summary
    ) {
    }

    public record InsightItemDto(
            @JsonProperty("code") String code,
            @JsonProperty("category") String category,
            @JsonProperty("severity") String severity,
            @JsonProperty("title") String title,
            @JsonProperty("message") String message,
            @JsonProperty("supporting_metric") String supportingMetric
    ) {
    }

    public record PyInsightsResponse(
            @JsonProperty("status") String status,
            @JsonProperty("business_ref") String businessRef,
            @JsonProperty("currency_code") String currencyCode,
            @JsonProperty("data_period_used") String dataPeriodUsed,
            @JsonProperty("data_points_count") int dataPointsCount,
            @JsonProperty("sales_trend_direction") String salesTrendDirection,
            @JsonProperty("sales_trend_percent") BigDecimal salesTrendPercent,
            @JsonProperty("anomaly_detection_ready") boolean anomalyDetectionReady,
            @JsonProperty("anomaly_insufficient_reason") String anomalyInsufficientReason,
            @JsonProperty("anomalies") List<AnomalyItemDto> anomalies,
            @JsonProperty("low_stock_alerts") List<ProductDemandPredictionDto> lowStockAlerts,
            @JsonProperty("insights") List<InsightItemDto> insights,
            @JsonProperty("limitations") List<String> limitations
    ) {
    }

    public record AiForecastApiResponse(
            boolean aiServiceAvailable,
            String status,
            String serviceNotice,
            String currencyCode,
            String forecastPeriod,
            String dataPeriodUsed,
            int dataPointsCount,
            String methodology,
            String confidenceLevel,
            String trendDirection,
            BigDecimal predictedTotalRevenue,
            List<ForecastPointDto> predictions,
            List<ProductDemandPredictionDto> productPredictions,
            String insufficientDataReason,
            List<String> limitations
    ) {
    }

    public record AiInsightsApiResponse(
            boolean aiServiceAvailable,
            String status,
            String serviceNotice,
            String currencyCode,
            String dataPeriodUsed,
            int dataPointsCount,
            String salesTrendDirection,
            BigDecimal salesTrendPercent,
            boolean anomalyDetectionReady,
            String anomalyInsufficientReason,
            List<AnomalyItemDto> anomalies,
            List<ProductDemandPredictionDto> lowStockAlerts,
            List<InsightItemDto> insights,
            List<String> limitations
    ) {
    }
}
