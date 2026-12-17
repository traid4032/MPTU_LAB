"""Інтерфейс джерела даних про тривоги + спільні моделі."""
from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Protocol

from app.schemas import AlertStatus


@dataclass(frozen=True)
class RegionState:
    status: AlertStatus
    since: datetime | None = None


@dataclass(frozen=True)
class AlertSnapshot:
    """Стан тривог по всіх регіонах на момент fetched_at."""
    source: str
    fetched_at: datetime
    states: dict[str, RegionState] = field(default_factory=dict)

    def status_of(self, region_id: str) -> RegionState:
        return self.states.get(region_id, RegionState(AlertStatus.none))


class SourceError(Exception):
    """Зовнішнє джерело недоступне або повернуло некоректні дані.

    Повідомлення безпечне для показу (без токенів і stack trace).
    """


class AlertSource(Protocol):
    name: str

    async def fetch(self) -> AlertSnapshot: ...


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def parse_dt(value: str | None) -> datetime | None:
    if not value:
        return None
    try:
        v = value.replace("Z", "+00:00")
        dt = datetime.fromisoformat(v)
        return (dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)).astimezone(timezone.utc)
    except ValueError:
        return None
