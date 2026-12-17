"""FastAPI backend «Мапа тривог України».

Запуск:  uvicorn app.main:app --host 0.0.0.0 --port 8000
"""
from __future__ import annotations

import logging

from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.config import Settings
from app.schemas import AlertsResponse, ErrorResponse, HealthResponse, RiskRequest, RiskResponse
from app.service import AlertService, UnknownRegionError
from app.sources import build_source
from app.sources.base import SourceError

VERSION = "1.3.0"
log = logging.getLogger("alerts")


def create_app(service: AlertService | None = None) -> FastAPI:
    """Composition root: у тестах передається сервіс із fake-джерелом."""
    app = FastAPI(title="Мапа тривог України — API", version=VERSION)
    if service is None:
        settings = Settings.from_env()
        service = AlertService(build_source(settings), settings)
    app.state.service = service

    def get_service(request: Request) -> AlertService:
        return request.app.state.service

    @app.exception_handler(SourceError)
    async def source_error(_: Request, exc: SourceError):
        log.warning("source error: %s", exc)
        return JSONResponse(status_code=503, content={"error": "source_unavailable", "message": str(exc)})

    @app.exception_handler(UnknownRegionError)
    async def unknown_region(_: Request, exc: UnknownRegionError):
        return JSONResponse(status_code=404, content={"error": "unknown_region",
                                                      "message": f"Невідомий регіон: {exc}"})

    @app.exception_handler(RequestValidationError)
    async def validation_error(_: Request, exc: RequestValidationError):
        fields = ", ".join(".".join(str(p) for p in e["loc"][1:]) or "body" for e in exc.errors())
        return JSONResponse(status_code=422, content={"error": "validation_error",
                                                      "message": f"Некоректні поля запиту: {fields}"})

    @app.exception_handler(Exception)
    async def unhandled(_: Request, exc: Exception):
        log.exception("unhandled")
        return JSONResponse(status_code=500, content={"error": "internal", "message": "Внутрішня помилка сервера"})

    @app.get("/health", response_model=HealthResponse)
    async def health(svc: AlertService = Depends(get_service)):
        return HealthResponse(status="ok", source=svc.source_name, version=VERSION)

    @app.get("/api/v1/alerts", response_model=AlertsResponse,
             responses={503: {"model": ErrorResponse}})
    async def alerts(svc: AlertService = Depends(get_service)):
        return await svc.alerts()

    @app.post("/api/v1/risk", response_model=RiskResponse,
              responses={404: {"model": ErrorResponse}, 422: {"model": ErrorResponse}, 503: {"model": ErrorResponse}})
    async def risk(req: RiskRequest, svc: AlertService = Depends(get_service)):
        return await svc.risk(req.region_id, req.model_version)

    return app


app = create_app()
