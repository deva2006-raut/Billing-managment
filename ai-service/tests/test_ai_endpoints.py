"""Comprehensive tests for SmartBiz AI forecasting, insights, anomaly detection, and security."""

from datetime import date, timedelta
from fastapi.testclient import TestClient
from app.core.config import get_settings
from app.main import create_app


TEST_KEY = "unit-test-internal-service-key-987654"


def _make_client(monkeypatch, internal_key: str | None = TEST_KEY) -> TestClient:
    if internal_key is None:
        monkeypatch.delenv("INTERNAL_SERVICE_KEY", raising=False)
    else:
        monkeypatch.setenv("INTERNAL_SERVICE_KEY", internal_key)
    get_settings.cache_clear()
    return TestClient(create_app())


def _build_daily_series(days: int, base_rev: float = 100.0, slope: float = 5.0, spike_last: bool = False):
    start = date(2026, 11, 1)
    series = []
    for i in range(days):
        rev = base_rev + slope * i
        exp = 40.0 + (i % 3) * 2.0
        if spike_last and i == days - 1:
            rev = 1200.0
            exp = 450.0
        series.append(
            {
                "metric_date": (start + timedelta(days=i)).isoformat(),
                "net_revenue": rev,
                "gross_sales": round(rev * 1.18, 2),
                "invoice_count": 2 + (i % 3),
                "active_expenses": exp,
            }
        )
    return series


def test_internal_service_key_required_and_enforced(monkeypatch):
    # Unconfigured env key returns 503 safely
    client_no_cfg = _make_client(monkeypatch, internal_key="")
    res_503 = client_no_cfg.post(
        "/internal/v1/ai/forecast",
        json={"business_ref": "biz-1", "daily_series": []},
    )
    assert res_503.status_code == 503

    # Configured key rejects missing or invalid header with 401 and never leaks secret
    client = _make_client(monkeypatch, internal_key=TEST_KEY)
    res_missing = client.post(
        "/internal/v1/ai/forecast",
        json={"business_ref": "biz-1", "daily_series": []},
    )
    assert res_missing.status_code == 401
    assert TEST_KEY not in res_missing.text

    res_wrong = client.post(
        "/internal/v1/ai/insights",
        headers={"X-Internal-Service-Key": "wrong-key"},
        json={"business_ref": "biz-1", "daily_series": []},
    )
    assert res_wrong.status_code == 401
    assert TEST_KEY not in res_wrong.text


def test_internal_service_key_config_trims_surrounding_whitespace(monkeypatch):
    client = _make_client(monkeypatch, internal_key=f"  {TEST_KEY} \n")
    res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "currency_code": "USD",
            "forecast_horizon_days": 7,
            "daily_series": _build_daily_series(3),
            "products": [],
        },
    )
    assert res.status_code == 200
    assert res.json()["status"] == "INSUFFICIENT_DATA"
    assert get_settings().internal_service_key == TEST_KEY


def test_whitespace_only_configured_key_is_unconfigured_and_health_stays_public(monkeypatch):
    client = _make_client(monkeypatch, internal_key=" \t\n ")
    assert get_settings().internal_service_key == ""

    for path in ("/internal/v1/ai/forecast", "/internal/v1/ai/insights"):
        res = client.post(
            path,
            headers={"X-Internal-Service-Key": "anything"},
            json={"business_ref": "biz-1", "daily_series": []},
        )
        assert res.status_code == 503
        assert "anything" not in res.text

    assert client.get("/health").status_code == 200
    assert client.get("/internal/v1/health").status_code == 200


def test_forecast_insufficient_data_returns_explicit_reason(monkeypatch):
    client = _make_client(monkeypatch)
    res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "currency_code": "USD",
            "forecast_horizon_days": 14,
            "daily_series": _build_daily_series(4),
            "products": [
                {
                    "product_ref": "p-1",
                    "sku": "SKU-1",
                    "product_name": "Notebook",
                    "current_stock": 5,
                    "reorder_level": 10,
                    "units_sold_in_window": 3,
                    "window_days": 4,
                }
            ],
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "INSUFFICIENT_DATA"
    assert body["predictions"] == []
    assert body["predicted_total_revenue"] is None
    assert "At least 7 daily historical data points" in body["insufficient_data_reason"]
    assert body["product_predictions"][0]["low_stock_risk"] == "INSUFFICIENT_DATA"
    assert len(body["limitations"]) >= 1


def test_forecast_valid_series_produces_bounds_and_demand_predictions(monkeypatch):
    client = _make_client(monkeypatch)
    res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "currency_code": "INR",
            "forecast_horizon_days": 7,
            "daily_series": _build_daily_series(10, base_rev=200.0, slope=10.0),
            "products": [
                {
                    "product_ref": "p-fast",
                    "sku": "FAST-1",
                    "product_name": "Espresso Beans",
                    "current_stock": 10,
                    "reorder_level": 5,
                    "units_sold_in_window": 60,
                    "window_days": 30,
                },
                {
                    "product_ref": "p-zero",
                    "sku": "ZERO-1",
                    "product_name": "Paper Cup",
                    "current_stock": 0,
                    "reorder_level": 20,
                    "units_sold_in_window": 30,
                    "window_days": 30,
                },
            ],
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "READY"
    assert body["trend_direction"] == "UP"
    assert body["data_points_count"] == 10
    assert body["predicted_total_revenue"] > 0
    assert len(body["predictions"]) == 7
    for point in body["predictions"]:
        assert 0.0 <= point["lower_bound"] <= point["predicted_revenue"] <= point["upper_bound"]

    by_sku = {p["sku"]: p for p in body["product_predictions"]}
    assert by_sku["ZERO-1"]["low_stock_risk"] == "OUT_OF_STOCK"
    assert by_sku["ZERO-1"]["estimated_days_to_stockout"] == 0.0
    assert by_sku["FAST-1"]["avg_daily_demand"] == 2.0
    assert by_sku["FAST-1"]["estimated_days_to_stockout"] == 5.0
    assert by_sku["FAST-1"]["low_stock_risk"] == "HIGH"


def test_insights_detects_anomalies_and_blocks_pii_extra_fields(monkeypatch):
    client = _make_client(monkeypatch)

    # Extra PII field must fail Pydantic strict validation (422)
    pii_res = client.post(
        "/internal/v1/ai/insights",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "customer_email": "secret@buyer.com",
            "daily_series": [],
        },
    )
    assert pii_res.status_code == 422

    # Negative revenue rejected (422)
    neg_res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "daily_series": [
                {"metric_date": "2026-12-01", "net_revenue": -5.0, "gross_sales": 0.0, "invoice_count": 0}
            ],
        },
    )
    assert neg_res.status_code == 422

    # 16 days with revenue and expense spike detects anomalies
    res = client.post(
        "/internal/v1/ai/insights",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "currency_code": "USD",
            "daily_series": _build_daily_series(16, base_rev=100.0, slope=0.0, spike_last=True),
            "products": [],
            "profit_available": False,
            "cost_coverage_percent": 60.0,
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "READY"
    assert body["anomaly_detection_ready"] is True
    metrics_flagged = {a["metric"] for a in body["anomalies"]}
    assert "REVENUE" in metrics_flagged
    assert "EXPENSE" in metrics_flagged
    assert any(i["code"] == "INCOMPLETE_COST_COVERAGE" for i in body["insights"])


def test_validation_and_header_hardening(monkeypatch):
    client = _make_client(monkeypatch)

    # Duplicate metric_date must return 422 (never 500) and never echo input PII
    dup_res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={
            "business_ref": "biz-1",
            "daily_series": [
                {"metric_date": "2026-12-01", "net_revenue": 100.0, "gross_sales": 100.0, "invoice_count": 1},
                {"metric_date": "2026-12-01", "net_revenue": 200.0, "gross_sales": 200.0, "invoice_count": 2},
            ],
        },
    )
    assert dup_res.status_code == 422
    assert "Duplicate metric_date" in str(dup_res.json())

    # Rejected extra fields must not echo input values in 422 payload
    pii_res = client.post(
        "/internal/v1/ai/insights",
        headers={"X-Internal-Service-Key": TEST_KEY},
        json={"business_ref": "biz-1", "customer_email": "secret-do-not-echo@example.com", "daily_series": []},
    )
    assert pii_res.status_code == 422
    assert "secret-do-not-echo@example.com" not in pii_res.text

    # Non-finite float (Infinity / 1e309) must return 422 cleanly
    inf_res = client.post(
        "/internal/v1/ai/forecast",
        headers={"X-Internal-Service-Key": TEST_KEY, "Content-Type": "application/json"},
        content=(
            '{"business_ref":"biz-1","daily_series":['
            '{"metric_date":"2026-12-01","net_revenue":1e309,"gross_sales":100,"invoice_count":1}'
            "]}"
        ),
    )
    assert inf_res.status_code == 422

    # Non-ASCII service key header (raw latin-1 bytes) must return 401 cleanly (never TypeError -> 500)
    non_ascii_res = client.post(
        "/internal/v1/ai/forecast",
        headers={b"X-Internal-Service-Key": b"bad-key-\xe9"},
        json={"business_ref": "biz-1", "daily_series": []},
    )
    assert non_ascii_res.status_code == 401
