"""Internal AI forecasting and business insights endpoints."""

from fastapi import APIRouter, Depends
from app.core.security import verify_internal_service_key
from app.schemas.ai import (
    ForecastRequest,
    ForecastResponse,
    InsightsRequest,
    InsightsResponse,
)
from app.services.analytics_engine import compute_forecast, compute_insights

router = APIRouter(
    prefix="/internal/v1/ai",
    tags=["AI Analytics"],
    dependencies=[Depends(verify_internal_service_key)],
)


@router.post("/forecast", response_model=ForecastResponse, summary="Forecast sales and SKU demand")
def generate_forecast(payload: ForecastRequest) -> ForecastResponse:
    """Return sales and product demand forecast from aggregated business metrics."""
    return compute_forecast(payload)


@router.post("/insights", response_model=InsightsResponse, summary="Generate trend, anomaly, and stock insights")
def generate_insights(payload: InsightsRequest) -> InsightsResponse:
    """Return trend analysis, anomaly alerts, and stockout warnings from aggregated metrics."""
    return compute_insights(payload)
