"""Pydantic schemas for anonymized, aggregated SmartBiz AI forecasting and insights."""

from datetime import date
from typing import Literal
from pydantic import BaseModel, ConfigDict, Field, field_validator


class DailyMetricPoint(BaseModel):
    """Daily business-level aggregated sales and expense record (no customer PII)."""

    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)

    metric_date: date
    net_revenue: float = Field(ge=0)
    gross_sales: float = Field(ge=0)
    invoice_count: int = Field(ge=0)
    active_expenses: float = Field(default=0.0, ge=0)


class ProductDemandInput(BaseModel):
    """Aggregated product inventory and unit sales summary (no customer PII)."""

    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)

    product_ref: str = Field(min_length=1, max_length=64)
    sku: str = Field(min_length=1, max_length=64)
    product_name: str = Field(min_length=1, max_length=200)
    current_stock: int = Field(ge=0)
    reorder_level: int = Field(ge=0)
    units_sold_in_window: int = Field(ge=0)
    window_days: int = Field(default=30, ge=1, le=365)


class ForecastRequest(BaseModel):
    """Validated payload sent by Spring Boot for sales and demand forecasting."""

    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)

    business_ref: str = Field(min_length=1, max_length=64)
    currency_code: str = Field(default="USD", min_length=3, max_length=3)
    forecast_horizon_days: int = Field(default=14, ge=1, le=90)
    daily_series: list[DailyMetricPoint] = Field(default_factory=list)
    products: list[ProductDemandInput] = Field(default_factory=list)

    @field_validator("daily_series")
    @classmethod
    def ensure_unique_dates(cls, value: list[DailyMetricPoint]) -> list[DailyMetricPoint]:
        seen: set[date] = set()
        for pt in value:
            if pt.metric_date in seen:
                raise ValueError(f"Duplicate metric_date in daily_series: {pt.metric_date}")
            seen.add(pt.metric_date)
        return value


class InsightsRequest(BaseModel):
    """Validated payload sent by Spring Boot for trend, anomaly, and business insights."""

    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)

    business_ref: str = Field(min_length=1, max_length=64)
    currency_code: str = Field(default="USD", min_length=3, max_length=3)
    daily_series: list[DailyMetricPoint] = Field(default_factory=list)
    products: list[ProductDemandInput] = Field(default_factory=list)
    profit_available: bool = True
    cost_coverage_percent: float = Field(default=100.0, ge=0.0, le=100.0)

    @field_validator("daily_series")
    @classmethod
    def ensure_unique_dates(cls, value: list[DailyMetricPoint]) -> list[DailyMetricPoint]:
        seen: set[date] = set()
        for pt in value:
            if pt.metric_date in seen:
                raise ValueError(f"Duplicate metric_date in daily_series: {pt.metric_date}")
            seen.add(pt.metric_date)
        return value


class ForecastPoint(BaseModel):
    forecast_date: date
    predicted_revenue: float
    lower_bound: float
    upper_bound: float
    predicted_orders: int


class ProductDemandPrediction(BaseModel):
    product_ref: str
    sku: str
    product_name: str
    current_stock: int
    reorder_level: int
    avg_daily_demand: float | None
    predicted_demand_horizon: int | None
    estimated_days_to_stockout: float | None
    low_stock_risk: Literal["LOW", "MEDIUM", "HIGH", "OUT_OF_STOCK", "INSUFFICIENT_DATA"]
    recommended_reorder_qty: int


class ForecastResponse(BaseModel):
    status: Literal["READY", "INSUFFICIENT_DATA"]
    business_ref: str
    currency_code: str
    forecast_period: str
    data_period_used: str
    data_points_count: int
    methodology: str
    confidence_level: str
    trend_direction: Literal["UP", "DOWN", "FLAT", "INSUFFICIENT_DATA"]
    predicted_total_revenue: float | None
    predictions: list[ForecastPoint]
    product_predictions: list[ProductDemandPrediction]
    insufficient_data_reason: str | None = None
    limitations: list[str]


class AnomalyItem(BaseModel):
    anomaly_date: date
    metric: Literal["REVENUE", "EXPENSE"]
    observed_value: float
    expected_baseline: float
    z_score: float
    severity: Literal["MEDIUM", "HIGH"]
    direction: Literal["SPIKE", "DROP"]
    summary: str


class InsightItem(BaseModel):
    code: str
    category: Literal["SALES_TREND", "INVENTORY_RISK", "PROFIT_QUALITY", "EXPENSE_ALERT", "DATA_READINESS"]
    severity: Literal["INFO", "WARNING", "CRITICAL"]
    title: str
    message: str
    supporting_metric: str | None = None


class InsightsResponse(BaseModel):
    status: Literal["READY", "INSUFFICIENT_DATA"]
    business_ref: str
    currency_code: str
    data_period_used: str
    data_points_count: int
    sales_trend_direction: Literal["UP", "DOWN", "FLAT", "INSUFFICIENT_DATA"]
    sales_trend_percent: float | None
    anomaly_detection_ready: bool
    anomaly_insufficient_reason: str | None = None
    anomalies: list[AnomalyItem]
    low_stock_alerts: list[ProductDemandPrediction]
    insights: list[InsightItem]
    limitations: list[str]
