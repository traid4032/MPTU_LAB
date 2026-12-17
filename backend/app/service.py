"""Прикладна логіка backend: кешування знімка тривог та оцінка ризику."""
from __future__ import annotations

import asyncio
from datetime import datetime

from app.ai import explainer
from app.ai.risk_model import assess
from app.config import Settings
from app.regions import all_regions
from app.schemas import (AlertsResponse, RegionAlert, RiskFactor, RiskResponse)
from app.sources.base import AlertSnapshot, AlertSource, utcnow


class UnknownRegionError(Exception):
    pass


class AlertService:
    def __init__(self, source: AlertSource, settings: Settings, clock=utcnow):
        self._source = source
        self._settings = settings
        self._clock = clock
        self._cache: AlertSnapshot | None = None
        self._lock = asyncio.Lock()

    @property
    def source_name(self) -> str:
        return self._source.name

    async def snapshot(self) -> AlertSnapshot:
        """Повертає знімок, оновлюючи кеш не частіше ніж раз на CACHE_TTL_SEC."""
        async with self._lock:
            now = self._clock()
            if self._cache is None or (now - self._cache.fetched_at).total_seconds() > self._settings.cache_ttl_sec:
                self._cache = await self._source.fetch()  # SourceError пробрасується в API-шар
            return self._cache

    async def alerts(self) -> AlertsResponse:
        snap = await self.snapshot()
        regions = all_regions()
        items = [RegionAlert(id=rid, name=r.name, status=snap.status_of(rid).status, since=snap.status_of(rid).since)
                 for rid, r in regions.items()]
        active = sum(1 for i in items if i.status.value != "none")
        return AlertsResponse(source=snap.source, updated_at=snap.fetched_at, active_count=active, regions=items)

    async def risk(self, region_id: str, model_version: str = "v2") -> RiskResponse:
        region = all_regions().get(region_id)
        if region is None:
            raise UnknownRegionError(region_id)
        snap = await self.snapshot()
        now: datetime = self._clock()
        result = assess(region, snap, now, model_version, self._settings.stale_after_sec)
        text, src = await explainer.explain(result, region.name, self._settings.gemini_api_key,
                                            self._settings.gemini_model, self._settings.http_timeout_sec)
        return RiskResponse(
            region_id=region.id,
            region_name=region.name,
            current_status=snap.status_of(region.id).status,
            risk_level=result.level,
            score=result.score,
            factors=[RiskFactor(code=c, title=t, weight=w) for c, t, w in explainer.top_factors(result)],
            recommendation=text,
            explanation_source=src,
            model_version=model_version,
            data_age_sec=round(max((now - snap.fetched_at).total_seconds(), 0.0), 1),
            generated_at=now,
        )
