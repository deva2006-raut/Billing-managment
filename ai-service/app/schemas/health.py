"""Health check schema."""

from datetime import datetime
from pydantic import BaseModel


class HealthResponse(BaseModel):
    """Standardized service health response."""

    status: str
    service: str
    version: str
    environment: str
    timestamp: datetime
