"""Internal service-to-service authentication for SmartBiz AI endpoints."""

import hmac
from fastapi import Depends, Header, HTTPException, status
from app.core.config import Settings, get_settings


def verify_internal_service_key(
    x_internal_service_key: str | None = Header(default=None, alias="X-Internal-Service-Key"),
    settings: Settings = Depends(get_settings),
) -> None:
    """Validate X-Internal-Service-Key using constant-time comparison."""
    configured_key = (settings.internal_service_key or "").strip()
    if not configured_key:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Internal service authentication is not configured.",
        )

    if not x_internal_service_key or not hmac.compare_digest(
        x_internal_service_key.encode("utf-8"),
        configured_key.encode("utf-8"),
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing internal service credentials.",
        )
