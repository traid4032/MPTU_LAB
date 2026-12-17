"""Безкоштовне публічне джерело без токена (ubilling.net.ua/aerialalerts).

Формат: {"states": {"Львівська область": {"alertnow": true, "changed": "2024-..."}, ...}}
Неофіційне джерело, гарантій доступності немає — див. docs/known-limitations.md.
"""
from __future__ import annotations

from datetime import timezone

import httpx

from app.regions import all_regions, find_by_name
from app.schemas import AlertStatus
from app.sources.base import AlertSnapshot, RegionState, SourceError, parse_dt, utcnow

URL = "https://ubilling.net.ua/aerialalerts/"


def parse_ubilling(payload: dict) -> dict[str, RegionState]:
    if not isinstance(payload, dict) or not isinstance(payload.get("states"), dict):
        raise SourceError("Неочікуваний формат відповіді ubilling")
    states = {rid: RegionState(AlertStatus.none) for rid in all_regions()}
    for name, st in payload["states"].items():
        region = find_by_name(name)
        if region is None or not isinstance(st, dict):
            continue
        if st.get("alertnow"):
            # changed — час останньої зміни (міститься у відповіді як "YYYY-MM-DD HH:MM:SS", час Києва)
            since = parse_dt(st["changed"].replace(" ", "T") + "+02:00") if st.get("changed") else None
            states[region.id] = RegionState(AlertStatus.active, since.astimezone(timezone.utc) if since else None)
    return states


class UbillingSource:
    name = "ubilling"

    def __init__(self, timeout: float = 8.0, client: httpx.AsyncClient | None = None):
        self._timeout = timeout
        self._client = client

    async def fetch(self) -> AlertSnapshot:
        try:
            if self._client is not None:
                r = await self._client.get(URL, timeout=self._timeout)
            else:
                async with httpx.AsyncClient(follow_redirects=True) as c:
                    r = await c.get(URL, timeout=self._timeout)
        except httpx.HTTPError as e:
            raise SourceError("Джерело тривог недоступне") from e
        if r.status_code != 200:
            raise SourceError(f"Джерело тривог повернуло HTTP {r.status_code}")
        try:
            payload = r.json()
        except ValueError as e:
            raise SourceError("Джерело тривог повернуло некоректний JSON") from e
        return AlertSnapshot(self.name, utcnow(), parse_ubilling(payload))
