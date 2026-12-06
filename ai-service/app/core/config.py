"""Environment-driven settings validated with Pydantic."""

import os
from functools import lru_cache
from pydantic import BaseModel, Field


class Settings(BaseModel):
    """Application settings loaded from environment variables."""

    service_name: str = Field(default="smartbiz-ai-service")
    version: str = Field(default="0.1.0")
    environment: str = Field(default_factory=lambda: os.getenv("AI_SERVICE_ENV", "development"))
    log_level: str = Field(default_factory=lambda: os.getenv("AI_LOG_LEVEL", "INFO"))
    internal_service_key: str = Field(default_factory=lambda: os.getenv("INTERNAL_SERVICE_KEY", ""))


@lru_cache
def get_settings() -> Settings:
    """Return cached settings instance."""
    return Settings()
