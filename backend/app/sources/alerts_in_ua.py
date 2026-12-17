"""Джерело alerts.in.ua (офіційне API, потрібен токен: https://alerts.in.ua/api-request).

Використовується endpoint /v1/alerts/active.json, який повертає список активних тривог.
Тривога з location_type == "oblast" -> вся область (active);
тривога рівня району/громади -> часткова (partial).
"""
from __future__ import annotations

import httpx

from app.regions import all_regions, find_by_name
from app.schemas import AlertStatus
from app.sources.base import AlertSnapshot, RegionState, SourceError, parse_dt, utcnow

URL = "https://api.alerts.in.ua/v1/alerts/active.json"


def parse_alerts_in_ua(payload: dict) -> dict[str, RegionState]:
    if not isinstance(payload, dict) or not isinstance(payload.get("alerts"), list):
        raise SourceError("Неочікуваний формат відповіді alerts.in.ua")
    states: dict[str, RegionState] = {rid: RegionState(AlertStatus.none) for rid in all_regions()}
    for a in payload["alerts"]:
        if not isinstance(a, dict) or a.get("alert_type", "air_raid") != "air_raid":
            continue
        oblast = a.get("location_oblast") or a.get("location_title") or ""
        region = find_by_name(oblast)
        if region is None:
            continue  # напр. м. Севастополь — немає на нашій мапі окремо
        level = AlertStatus.active if a.get("location_type") in ("oblast", "city") and \
            (a.get("location_title") or "").lower() == region.name.lower() else AlertStatus.partial
        prev = states[region.id]
        since = parse_dt(a.get("started_at"))
        if prev.status == AlertStatus.active:
            continue
        if level == AlertStatus.active or prev.status == AlertStatus.none:
            states[region.id] = RegionState(level, since)
    return states


class AlertsInUaSource:
    name = "alerts_in_ua"

    def __init__(self, token: str, timeout: float = 8.0, client: httpx.AsyncClient | None = None):
        self._token = token
        self._timeout = timeout
        self._client = client

    async def fetch(self) -> AlertSnapshot:
        headers = {"Authorization": f"Bearer {self._token}"}
        try:
            if self._client is not None:
                r = await self._client.get(URL, headers=headers, timeout=self._timeout)
            else:
                async with httpx.AsyncClient() as c:
                    r = await c.get(URL, headers=headers, timeout=self._timeout)
        except httpx.HTTPError as e:
            raise SourceError("alerts.in.ua недоступне") from e
        if r.status_code == 401:
            raise SourceError("Невірний токен alerts.in.ua")
        if r.status_code == 429:
            raise SourceError("Перевищено ліміт запитів до alerts.in.ua")
        if r.status_code != 200:
            raise SourceError(f"alerts.in.ua повернуло HTTP {r.status_code}")
        try:
            payload = r.json()
        except ValueError as e:
            raise SourceError("alerts.in.ua повернуло некоректний JSON") from e
        return AlertSnapshot(self.name, utcnow(), parse_alerts_in_ua(payload))
