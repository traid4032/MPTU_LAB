"""Pydantic-моделі API (контракт описано в docs/api-contract.md)."""
from __future__ import annotations

from datetime import datetime
from enum import Enum

from pydantic import BaseModel, Field


class AlertStatus(str, Enum):
    none = "none"          # тривоги немає
    partial = "partial"    # тривога лише в частині громад/районів
    active = "active"      # тривога на всю область


class RegionAlert(BaseModel):
    id: str = Field(examples=["UA-46"])
    name: str = Field(examples=["Львівська область"])
    status: AlertStatus
    since: datetime | None = Field(default=None, description="Початок тривоги (UTC), якщо відомо")


class AlertsResponse(BaseModel):
    source: str
    updated_at: datetime
    active_count: int
    regions: list[RegionAlert]


class RiskLevel(str, Enum):
    low = "low"
    medium = "medium"
    high = "high"
    unknown = "unknown"   # немає придатного результату (застарілі/відсутні дані)


class RiskRequest(BaseModel):
    region_id: str = Field(min_length=4, max_length=8, pattern=r"^UA-\d{2}$", examples=["UA-32"])
    model_version: str = Field(default="v2", pattern=r"^v[12]$")


class RiskFactor(BaseModel):
    code: str
    title: str
    weight: float


class RiskResponse(BaseModel):
    region_id: str
    region_name: str
    current_status: AlertStatus
    risk_level: RiskLevel
    score: float | None = Field(description="0..1, null коли risk_level=unknown")
    factors: list[RiskFactor]
    recommendation: str
    explanation_source: str = Field(description="template | gemini")
    model_version: str
    data_age_sec: float
    generated_at: datetime


class HealthResponse(BaseModel):
    status: str
    source: str
    version: str


class ErrorResponse(BaseModel):
    error: str
    message: str
