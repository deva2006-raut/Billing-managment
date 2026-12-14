"""Deterministic statistical forecasting, demand prediction, and anomaly detection."""

from datetime import timedelta
import math
import statistics
from app.schemas.ai import (
    AnomalyItem,
    DailyMetricPoint,
    ForecastPoint,
    ForecastRequest,
    ForecastResponse,
    InsightItem,
    InsightsRequest,
    InsightsResponse,
    ProductDemandInput,
    ProductDemandPrediction,
)

MIN_FORECAST_POINTS = 7
MIN_ANOMALY_POINTS = 14
CONFIDENCE_Z_90 = 1.645

FORECAST_LIMITATIONS = [
    "Forecasts are statistical estimates derived solely from historical aggregated business totals and do not represent guaranteed future outcomes.",
    "Short-horizon linear trend + weighted moving average models do not automatically capture unscheduled promotions, holidays, or external market shifts.",
    "Confidence intervals assume historical daily variance remains approximately stationary over the forecast horizon.",
]

INSIGHT_LIMITATIONS = [
    "Insights reflect aggregated historical activity within the authorized business workspace only and exclude customer personal data.",
    "Anomaly detection requires at least 14 historical days with non-zero variance and flags statistical outliers (|z-score| >= 2.0) rather than root causes.",
]


def _fit_linear_regression(values: list[float]) -> tuple[float, float]:
    """Return (intercept, slope) for equally spaced indices 0..n-1."""
    n = len(values)
    if n < 2:
        return (values[0] if values else 0.0), 0.0
    x_mean = (n - 1) / 2.0
    y_mean = sum(values) / n
    numerator = sum((idx - x_mean) * (val - y_mean) for idx, val in enumerate(values))
    denominator = sum((idx - x_mean) ** 2 for idx in range(n))
    slope = numerator / denominator if denominator > 0 else 0.0
    intercept = y_mean - slope * x_mean
    return intercept, slope


def _weighted_recent_average(values: list[float], window: int = 7) -> float:
    recent = values[-window:]
    weights = list(range(1, len(recent) + 1))
    return sum(v * w for v, w in zip(recent, weights)) / sum(weights)


def _predict_product_demand(
    products: list[ProductDemandInput],
    horizon_days: int,
) -> list[ProductDemandPrediction]:
    predictions: list[ProductDemandPrediction] = []
    for item in products:
        if item.current_stock == 0:
            avg_daily = (
                round(item.units_sold_in_window / item.window_days, 2)
                if item.window_days >= MIN_FORECAST_POINTS
                else None
            )
            horizon_demand = (
                math.ceil((item.units_sold_in_window / item.window_days) * horizon_days)
                if avg_daily is not None
                else None
            )
            reorder_qty = max(item.reorder_level * 2, horizon_demand or 0, 1)
            predictions.append(
                ProductDemandPrediction(
                    product_ref=item.product_ref,
                    sku=item.sku,
                    product_name=item.product_name,
                    current_stock=0,
                    reorder_level=item.reorder_level,
                    avg_daily_demand=avg_daily,
                    predicted_demand_horizon=horizon_demand,
                    estimated_days_to_stockout=0.0,
                    low_stock_risk="OUT_OF_STOCK",
                    recommended_reorder_qty=reorder_qty,
                )
            )
            continue

        if item.window_days < MIN_FORECAST_POINTS:
            predictions.append(
                ProductDemandPrediction(
                    product_ref=item.product_ref,
                    sku=item.sku,
                    product_name=item.product_name,
                    current_stock=item.current_stock,
                    reorder_level=item.reorder_level,
                    avg_daily_demand=None,
                    predicted_demand_horizon=None,
                    estimated_days_to_stockout=None,
                    low_stock_risk="INSUFFICIENT_DATA",
                    recommended_reorder_qty=max(0, (item.reorder_level * 2) - item.current_stock),
                )
            )
            continue

        avg_daily = item.units_sold_in_window / item.window_days
        horizon_demand = math.ceil(avg_daily * horizon_days)

        if avg_daily <= 0:
            risk = "HIGH" if item.current_stock <= item.reorder_level else "LOW"
            reorder_qty = max(0, (item.reorder_level * 2) - item.current_stock) if risk == "HIGH" else 0
            predictions.append(
                ProductDemandPrediction(
                    product_ref=item.product_ref,
                    sku=item.sku,
                    product_name=item.product_name,
                    current_stock=item.current_stock,
                    reorder_level=item.reorder_level,
                    avg_daily_demand=0.0,
                    predicted_demand_horizon=0,
                    estimated_days_to_stockout=None,
                    low_stock_risk=risk,
                    recommended_reorder_qty=reorder_qty,
                )
            )
            continue

        days_to_stockout = round(item.current_stock / avg_daily, 1)
        if days_to_stockout <= 7 or item.current_stock <= item.reorder_level:
            risk = "HIGH"
        elif days_to_stockout <= horizon_days:
            risk = "MEDIUM"
        else:
            risk = "LOW"

        target_stock = max(item.reorder_level * 2, horizon_demand)
        reorder_qty = max(0, target_stock - item.current_stock) if risk in ("HIGH", "MEDIUM") else 0

        predictions.append(
            ProductDemandPrediction(
                product_ref=item.product_ref,
                sku=item.sku,
                product_name=item.product_name,
                current_stock=item.current_stock,
                reorder_level=item.reorder_level,
                avg_daily_demand=round(avg_daily, 2),
                predicted_demand_horizon=horizon_demand,
                estimated_days_to_stockout=days_to_stockout,
                low_stock_risk=risk,
                recommended_reorder_qty=reorder_qty,
            )
        )

    risk_order = {"OUT_OF_STOCK": 0, "HIGH": 1, "MEDIUM": 2, "INSUFFICIENT_DATA": 3, "LOW": 4}
    predictions.sort(
        key=lambda p: (
            risk_order[p.low_stock_risk],
            p.estimated_days_to_stockout if p.estimated_days_to_stockout is not None else 9999.0,
        )
    )
    return predictions


def compute_forecast(req: ForecastRequest) -> ForecastResponse:
    """Compute blended linear-trend + weighted-moving-average forecast with uncertainty bounds."""
    series = sorted(req.daily_series, key=lambda d: d.metric_date)
    product_predictions = _predict_product_demand(req.products, req.forecast_horizon_days)

    if len(series) < MIN_FORECAST_POINTS:
        data_period = (
            f"{series[0].metric_date} to {series[-1].metric_date}" if series else "No historical data"
        )
        return ForecastResponse(
            status="INSUFFICIENT_DATA",
            business_ref=req.business_ref,
            currency_code=req.currency_code,
            forecast_period="Unavailable",
            data_period_used=data_period,
            data_points_count=len(series),
            methodology="Blended OLS linear trend + 7-day weighted moving average",
            confidence_level="N/A (Insufficient Data)",
            trend_direction="INSUFFICIENT_DATA",
            predicted_total_revenue=None,
            predictions=[],
            product_predictions=product_predictions,
            insufficient_data_reason=(
                f"At least {MIN_FORECAST_POINTS} daily historical data points are required for revenue forecasting "
                f"(received {len(series)})."
            ),
            limitations=FORECAST_LIMITATIONS,
        )

    revenues = [float(p.net_revenue) for p in series]
    orders = [float(p.invoice_count) for p in series]
    n = len(revenues)

    intercept, slope = _fit_linear_regression(revenues)
    wma_rev = _weighted_recent_average(revenues, window=7)
    _, order_slope = _fit_linear_regression(orders)
    wma_orders = _weighted_recent_average(orders, window=7)

    residuals = [revenues[i] - max(0.0, intercept + slope * i) for i in range(n)]
    sigma = statistics.stdev(residuals) if n >= 3 else 0.0

    last_date = series[-1].metric_date
    forecast_start = last_date + timedelta(days=1)
    forecast_end = last_date + timedelta(days=req.forecast_horizon_days)

    points: list[ForecastPoint] = []
    predicted_total = 0.0
    for h in range(1, req.forecast_horizon_days + 1):
        target_date = last_date + timedelta(days=h)
        ols_val = max(0.0, intercept + slope * (n - 1 + h))
        blended_rev = max(0.0, 0.6 * ols_val + 0.4 * wma_rev)
        margin = CONFIDENCE_Z_90 * sigma * math.sqrt(1.0 + (h / max(n, 1)))
        lower = round(max(0.0, blended_rev - margin), 2)
        upper = round(max(blended_rev, blended_rev + margin), 2)
        pred_rev = round(blended_rev, 2)
        pred_orders = max(0, round(0.5 * max(0.0, wma_orders + order_slope * h) + 0.5 * wma_orders))

        predicted_total += pred_rev
        points.append(
            ForecastPoint(
                forecast_date=target_date,
                predicted_revenue=pred_rev,
                lower_bound=lower,
                upper_bound=upper,
                predicted_orders=pred_orders,
            )
        )

    mean_rev = sum(revenues) / n if n > 0 else 0.0
    if mean_rev > 0 and abs(slope) / mean_rev >= 0.005:
        trend_direction = "UP" if slope > 0 else "DOWN"
    else:
        trend_direction = "FLAT"

    return ForecastResponse(
        status="READY",
        business_ref=req.business_ref,
        currency_code=req.currency_code,
        forecast_period=f"{forecast_start} to {forecast_end}",
        data_period_used=f"{series[0].metric_date} to {last_date}",
        data_points_count=n,
        methodology="Blended OLS linear trend (60%) + 7-day weighted moving average (40%)",
        confidence_level="90% empirical residual prediction interval",
        trend_direction=trend_direction,
        predicted_total_revenue=round(predicted_total, 2),
        predictions=points,
        product_predictions=product_predictions,
        insufficient_data_reason=None,
        limitations=FORECAST_LIMITATIONS,
    )


def _detect_series_anomalies(
    series: list[DailyMetricPoint],
    metric_name: str,
) -> list[AnomalyItem]:
    values = [p.net_revenue if metric_name == "REVENUE" else p.active_expenses for p in series]
    non_zero_count = sum(1 for v in values if v > 0)
    if non_zero_count < 3:
        return []

    mean_val = statistics.mean(values)
    std_val = statistics.stdev(values)
    if std_val <= 1e-6:
        return []

    anomalies: list[AnomalyItem] = []
    for pt, val in zip(series, values):
        z = (val - mean_val) / std_val
        if abs(z) >= 2.0:
            severity = "HIGH" if abs(z) >= 3.0 else "MEDIUM"
            direction = "SPIKE" if z > 0 else "DROP"
            anomalies.append(
                AnomalyItem(
                    anomaly_date=pt.metric_date,
                    metric=metric_name,  # type: ignore[arg-type]
                    observed_value=round(val, 2),
                    expected_baseline=round(mean_val, 2),
                    z_score=round(z, 2),
                    severity=severity,  # type: ignore[arg-type]
                    direction=direction,  # type: ignore[arg-type]
                    summary=(
                        f"{metric_name.title()} {direction.lower()} on {pt.metric_date}: "
                        f"{round(val, 2)} vs baseline {round(mean_val, 2)} (z={round(z, 2)})."
                    ),
                )
            )
    anomalies.sort(key=lambda a: a.anomaly_date, reverse=True)
    return anomalies


def compute_insights(req: InsightsRequest) -> InsightsResponse:
    """Detect sales/expense trends, anomalies, stockout risks, and data-quality insights."""
    series = sorted(req.daily_series, key=lambda d: d.metric_date)
    n = len(series)
    data_period = f"{series[0].metric_date} to {series[-1].metric_date}" if series else "No historical data"

    product_predictions = _predict_product_demand(req.products, horizon_days=14)
    low_stock_alerts = [
        p for p in product_predictions if p.low_stock_risk in ("OUT_OF_STOCK", "HIGH", "MEDIUM")
    ]

    insights: list[InsightItem] = []

    if n < MIN_FORECAST_POINTS:
        trend_direction = "INSUFFICIENT_DATA"
        trend_pct = None
        insights.append(
            InsightItem(
                code="INSUFFICIENT_SALES_HISTORY",
                category="DATA_READINESS",
                severity="INFO",
                title="More sales history needed for trend detection",
                message=(
                    f"Only {n} day(s) of historical activity recorded. At least {MIN_FORECAST_POINTS} days "
                    "are needed to identify reliable revenue trends."
                ),
                supporting_metric=f"{n}/{MIN_FORECAST_POINTS} days",
            )
        )
    else:
        revenues = [p.net_revenue for p in series]
        half = n // 2
        prev_avg = statistics.mean(revenues[:half]) if half > 0 else 0.0
        curr_avg = statistics.mean(revenues[half:]) if n - half > 0 else 0.0
        if prev_avg > 0:
            trend_pct = round(((curr_avg - prev_avg) / prev_avg) * 100.0, 2)
            trend_direction = "UP" if trend_pct >= 5.0 else ("DOWN" if trend_pct <= -5.0 else "FLAT")
        else:
            trend_pct = None
            trend_direction = "FLAT" if curr_avg == 0 else "UP"

        insights.append(
            InsightItem(
                code="SALES_MOMENTUM",
                category="SALES_TREND",
                severity="WARNING" if trend_direction == "DOWN" else "INFO",
                title=f"Recent daily revenue trend is {trend_direction.lower()}",
                message=(
                    f"Average daily revenue in the recent half of the window is {round(curr_avg, 2)} "
                    f"{req.currency_code} compared to {round(prev_avg, 2)} {req.currency_code} earlier."
                ),
                supporting_metric=f"{trend_pct}%" if trend_pct is not None else "Baseline 0",
            )
        )

    if not req.profit_available:
        insights.append(
            InsightItem(
                code="INCOMPLETE_COST_COVERAGE",
                category="PROFIT_QUALITY",
                severity="WARNING",
                title="Historical cost snapshots are incomplete",
                message=(
                    f"Only {req.cost_coverage_percent}% of sold items in this window include sale-time cost "
                    "snapshots. Record cost prices on products so future sales support complete profit tracking."
                ),
                supporting_metric=f"{req.cost_coverage_percent}% coverage",
            )
        )

    for alert in low_stock_alerts[:5]:
        insights.append(
            InsightItem(
                code="STOCKOUT_RISK",
                category="INVENTORY_RISK",
                severity="CRITICAL" if alert.low_stock_risk in ("OUT_OF_STOCK", "HIGH") else "WARNING",
                title=f"Reorder attention: {alert.product_name} ({alert.sku})",
                message=(
                    f"Stock is {alert.current_stock} units (reorder threshold {alert.reorder_level}). "
                    + (
                        f"Estimated {alert.estimated_days_to_stockout} days until stockout."
                        if alert.estimated_days_to_stockout is not None
                        else "Currently out of stock."
                    )
                ),
                supporting_metric=f"Risk: {alert.low_stock_risk}",
            )
        )

    anomaly_ready = n >= MIN_ANOMALY_POINTS
    anomalies: list[AnomalyItem] = []
    anomaly_reason: str | None = None

    if not anomaly_ready:
        anomaly_reason = (
            f"At least {MIN_ANOMALY_POINTS} daily historical data points are required for anomaly detection "
            f"(received {n})."
        )
    else:
        anomalies.extend(_detect_series_anomalies(series, "REVENUE"))
        anomalies.extend(_detect_series_anomalies(series, "EXPENSE"))
        for anomaly in anomalies[:3]:
            insights.append(
                InsightItem(
                    code="STATISTICAL_ANOMALY",
                    category="EXPENSE_ALERT" if anomaly.metric == "EXPENSE" else "SALES_TREND",
                    severity="CRITICAL" if anomaly.severity == "HIGH" else "WARNING",
                    title=f"{anomaly.metric.title()} {anomaly.direction.lower()} detected on {anomaly.anomaly_date}",
                    message=anomaly.summary,
                    supporting_metric=f"z={anomaly.z_score}",
                )
            )

    overall_status = "READY" if (n >= MIN_FORECAST_POINTS or len(low_stock_alerts) > 0) else "INSUFFICIENT_DATA"

    return InsightsResponse(
        status=overall_status,  # type: ignore[arg-type]
        business_ref=req.business_ref,
        currency_code=req.currency_code,
        data_period_used=data_period,
        data_points_count=n,
        sales_trend_direction=trend_direction,  # type: ignore[arg-type]
        sales_trend_percent=trend_pct,
        anomaly_detection_ready=anomaly_ready,
        anomaly_insufficient_reason=anomaly_reason,
        anomalies=anomalies,
        low_stock_alerts=low_stock_alerts,
        insights=insights,
        limitations=INSIGHT_LIMITATIONS,
    )
