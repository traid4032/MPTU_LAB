from __future__ import annotations

from datetime import datetime, timedelta, timezone

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.regions import all_regions
from app.schemas import AlertStatus
from app.service import AlertService
from app.sources.base import AlertSnapshot, RegionState, SourceError

# 14:00 за Києвом (денний час)
NOW = datetime(2026, 11, 20, 12, 0, tzinfo=timezone.utc)


class FakeSource:
    """Fake-реалізація AlertSource: без мережі, керований стан."""
    name = "fake"

    def __init__(self, active: dict[str, AlertStatus] | None = None, fail: bool = False,
                 fetched_at: datetime = NOW, since_min: int = 30):
        self.active = active or {}
        self.fail = fail
        self.fetched_at = fetched_at
        self.since_min = since_min
        self.calls = 0

    async def fetch(self) -> AlertSnapshot:
        self.calls += 1
        if self.fail:
            raise SourceError("Джерело тривог недоступне")
        states = {rid: RegionState(AlertStatus.none) for rid in all_regions()}
        for rid, st in self.active.items():
            states[rid] = RegionState(st, self.fetched_at - timedelta(minutes=self.since_min))
        return AlertSnapshot(self.name, self.fetched_at, states)


def make_client(source: FakeSource, now: datetime = NOW) -> TestClient:
    svc = AlertService(source, Settings(cache_ttl_sec=20), clock=lambda: now)
    return TestClient(create_app(svc), raise_server_exceptions=False)


@pytest.fixture
def fake_source():
    return FakeSource()
