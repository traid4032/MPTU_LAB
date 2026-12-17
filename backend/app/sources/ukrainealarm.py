"""Офіційне джерело: API «Повітряна тривога» (Мінцифри + Ajax Systems), мапа map.ukrainealarm.com.

Ключ видається безкоштовно за заявкою на https://api.ukrainealarm.com/ (UKRAINEALARM_API_KEY).
Endpoint: GET https://api.ukrainealarm.com/api/v3/alerts, заголовок Authorization: <ключ>.
Відповідь — список регіонів з активними тривогами:
  [{"regionId": "27", "regionName": "Львівська область", "regionType": "State",
    "activeAlerts": [{"type": "AIR", "lastUpdate": "2026-12-08T22:00:00Z", ...}], ...}]
regionType == "State" -> тривога на всю область (active);
District / Community -> часткова тривога (partial) — область визначається за regionId батька,
якщо його немає у відповіді, запис пропускається (див. known-limitations.md).
"""
from __future__ import annotations

import httpx

from app.regions import all_regions, find_by_name
from app.schemas import AlertStatus
from app.sources.base import AlertSnapshot, RegionState, SourceError, parse_dt, utcnow

URL = "https://api.ukrainealarm.com/api/v3/alerts"


def parse_ukrainealarm(payload: list) -> dict[str, RegionState]:
    if not isinstance(payload, list):
        raise SourceError("Неочікуваний формат відповіді ukrainealarm")
    states = {rid: RegionState(AlertStatus.none) for rid in all_regions()}
    for item in payload:
        if not isinstance(item, dict):
            continue
        alerts = [a for a in item.get("activeAlerts") or [] if isinstance(a, dict) and a.get("type", "AIR") == "AIR"]
        if not alerts:
            continue
        since = min((d for d in (parse_dt(a.get("lastUpdate")) for a in alerts) if d), default=None)
        region = find_by_name(item.get("regionName") or "")
        if region is not None and item.get("regionType", "State") in ("State", "City"):
            states[region.id] = RegionState(AlertStatus.active, since)
            continue
        # район/громада: шукаємо назву області у полі oblast-рівня, якщо API його віддає
        parent = find_by_name(item.get("regionOblastName") or item.get("oblastName") or "")
        if parent is not None and states[parent.id].status == AlertStatus.none:
            states[parent.id] = RegionState(AlertStatus.partial, since)
    return states


class UkraineAlarmSource:
    name = "ukrainealarm"

    def __init__(self, api_key: str, timeout: float = 8.0, client: httpx.AsyncClient | None = None):
        self._key = api_key
        self._timeout = timeout
        self._client = client

    async def fetch(self) -> AlertSnapshot:
        headers = {"Authorization": self._key, "Accept": "application/json"}
        try:
            if self._client is not None:
                r = await self._client.get(URL, headers=headers, timeout=self._timeout)
            else:
                async with httpx.AsyncClient() as c:
                    r = await c.get(URL, headers=headers, timeout=self._timeout)
        except httpx.HTTPError as e:
            raise SourceError("Офіційне API тривог недоступне") from e
        if r.status_code in (401, 403):
            raise SourceError("Невірний ключ UKRAINEALARM_API_KEY")
        if r.status_code == 429:
            raise SourceError("Перевищено ліміт запитів до офіційного API")
        if r.status_code != 200:
            raise SourceError(f"Офіційне API повернуло HTTP {r.status_code}")
        try:
            payload = r.json()
        except ValueError as e:
            raise SourceError("Офіційне API повернуло некоректний JSON") from e
        return AlertSnapshot(self.name, utcnow(), parse_ukrainealarm(payload))
