"""Centralized exception handlers producing RFC 7807-aligned JSON responses."""

import logging
from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

logger = logging.getLogger("smartbiz.ai.errors")


def _problem_payload(status: int, title: str, detail: str, instance: str, errors: list | None = None) -> dict:
    payload: dict = {
        "type": f"https://httpstatuses.com/{status}",
        "title": title,
        "status": status,
        "detail": detail,
        "instance": instance,
    }
    if errors is not None:
        payload["errors"] = errors
    return payload


def register_exception_handlers(app: FastAPI) -> None:
    """Register global exception handlers on the FastAPI instance."""

    @app.exception_handler(HTTPException)
    async def http_exception_handler(request: Request, exc: HTTPException) -> JSONResponse:
        logger.warning("HTTP error %s on %s: %s", exc.status_code, request.url.path, exc.detail)
        return JSONResponse(
            status_code=exc.status_code,
            content=_problem_payload(
                status=exc.status_code,
                title="HTTP Error",
                detail=str(exc.detail),
                instance=str(request.url.path),
            ),
        )

    @app.exception_handler(RequestValidationError)
    async def validation_exception_handler(request: Request, exc: RequestValidationError) -> JSONResponse:
        # Strip non-serializable ctx objects (e.g. ValueError instances) and rejected input values.
        sanitized_errors = [
            {
                "loc": list(err.get("loc", ())),
                "msg": str(err.get("msg", "Invalid value")),
                "type": str(err.get("type", "value_error")),
            }
            for err in exc.errors()
        ]
        logger.warning("Validation error on %s: %s", request.url.path, sanitized_errors)
        return JSONResponse(
            status_code=422,
            content=_problem_payload(
                status=422,
                title="Validation Error",
                detail="Request validation failed.",
                instance=str(request.url.path),
                errors=sanitized_errors,
            ),
        )

    @app.exception_handler(Exception)
    async def unhandled_exception_handler(request: Request, exc: Exception) -> JSONResponse:
        logger.exception("Unhandled exception on %s", request.url.path, exc_info=exc)
        return JSONResponse(
            status_code=500,
            content=_problem_payload(
                status=500,
                title="Internal Server Error",
                detail="An unexpected internal error occurred.",
                instance=str(request.url.path),
            ),
        )
