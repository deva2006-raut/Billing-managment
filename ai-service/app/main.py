"""FastAPI application entrypoint for SmartBiz AI Service."""

import time
import uuid
from fastapi import FastAPI, Request
from app.api.ai import router as ai_router
from app.api.health import router as health_router
from app.core.config import get_settings
from app.core.errors import register_exception_handlers
from app.core.logging import configure_logging


def create_app() -> FastAPI:
    """Create and configure the FastAPI application."""
    settings = get_settings()
    logger = configure_logging(settings.log_level)
    if not settings.internal_service_key:
        logger.warning("INTERNAL_SERVICE_KEY is not configured; protected internal AI endpoints will reject requests.")

    application = FastAPI(
        title="SmartBiz AI Service",
        version=settings.version,
        description="Phase 1 foundation for SmartBiz AI forecasting, anomaly detection, and business insights.",
    )

    register_exception_handlers(application)
    application.include_router(health_router)
    application.include_router(ai_router)

    @application.middleware("http")
    async def request_logging_middleware(request: Request, call_next):
        request_id = request.headers.get("X-Request-Id") or str(uuid.uuid4())
        start = time.perf_counter()
        response = await call_next(request)
        duration_ms = (time.perf_counter() - start) * 1000
        response.headers["X-Request-Id"] = request_id
        logger.info(
            "method=%s path=%s status=%s duration_ms=%.2f request_id=%s",
            request.method,
            request.url.path,
            response.status_code,
            duration_ms,
            request_id,
        )
        return response

    logger.info("Initialized %s v%s (%s)", settings.service_name, settings.version, settings.environment)
    return application


app = create_app()
