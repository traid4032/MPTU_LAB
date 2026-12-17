import asyncio
from datetime import datetime, timezone

import pytest

from app.ai import explainer
from app.ai.risk_model import RiskResult, assess, to_level
from app.regions import all_regions, find_by_name
from app.schemas import AlertStatus, RiskLevel
from app.sources.alerts_in_ua import parse_alerts_in_ua
from app.sources.base import SourceError
from app.sources.simulated import simulated_states
from app.sources.ubilling import parse_ubilling
from tests.conftest import NOW, FakeSource


def test_regions_dictionary_complete():
    regs = all_regions()
    assert len(regs) == 26
    assert "UA-30" in regs["UA-32"].neighbors
    assert find_by_name("Київ").id == "UA-30"
    assert find_by_name("Львівська область").id == "UA-46"


def test_parse_alerts_in_ua_oblast_vs_partial():
    payload = {"alerts": [
        {"location_title": "Харківська область", "location_type": "oblast", "location_oblast": "Харківська область",
         "started_at": "2026-11-20T10:00:00.000Z", "alert_type": "air_raid"},
        {"location_title": "Нікопольський район", "location_type": "raion", "location_oblast": "Дніпропетровська область",
         "started_at": "2026-11-20T11:00:00.000Z", "alert_type": "air_raid"},
        {"location_title": "м. Київ", "location_type": "city", "location_oblast": "м. Київ",
         "started_at": "2026-11-20T11:30:00.000Z", "alert_type": "air_raid"},
        {"location_title": "Сумська область", "location_type": "oblast", "location_oblast": "Сумська область",
         "alert_type": "artillery_shelling"},
    ]}
    st = parse_alerts_in_ua(payload)
    assert st["UA-63"].status == AlertStatus.active
    assert st["UA-63"].since == datetime(2026, 11, 20, 10, 0, tzinfo=timezone.utc)
    assert st["UA-12"].status == AlertStatus.partial
    assert st["UA-30"].status == AlertStatus.active
    assert st["UA-59"].status == AlertStatus.none  # не повітряна тривога


def test_parse_alerts_in_ua_rejects_bad_payload():
    with pytest.raises(SourceError):
        parse_alerts_in_ua({"oops": 1})


def test_parse_ubilling():
    st = parse_ubilling({"states": {"Львівська область": {"alertnow": True, "changed": "2026-11-20 13:00:00"},
                                    "Волинська область": {"alertnow": False}, "Невідома": {"alertnow": True}}})
    assert st["UA-46"].status == AlertStatus.active
    assert st["UA-46"].since == datetime(2026, 11, 20, 11, 0, tzinfo=timezone.utc)
    assert st["UA-07"].status == AlertStatus.none
    with pytest.raises(SourceError):
        parse_ubilling(["not", "a", "dict"])


def test_simulated_is_deterministic_and_complete():
    a, b = simulated_states(NOW), simulated_states(NOW)
    assert a == b and len(a) == 26


def test_thresholds():
    assert to_level(0.1) == RiskLevel.low
    assert to_level(0.5) == RiskLevel.medium
    assert to_level(0.9) == RiskLevel.high


def test_v2_uses_neighbors_but_v1_does_not():
    snap = asyncio.run(FakeSource({"UA-71": AlertStatus.active, "UA-53": AlertStatus.active,
                                   "UA-05": AlertStatus.active, "UA-35": AlertStatus.active}).fetch())
    kyiv_obl = all_regions()["UA-32"]
    cherkasy_neighbors_case = all_regions()["UA-71"]
    v1 = assess(kyiv_obl, snap, NOW, "v1")
    v2 = assess(kyiv_obl, snap, NOW, "v2")
    assert v2.score > v1.score
    assert assess(cherkasy_neighbors_case, snap, NOW, "v2").level == RiskLevel.high


def test_explainer_template_without_key():
    res = RiskResult(RiskLevel.high, 0.9, {"own": 3.2}, "v2")
    text, src = asyncio.run(explainer.explain(res, "Київська область", None, "x"))
    assert src == "template" and "укриття" in text


def test_explainer_falls_back_on_gemini_error(monkeypatch):
    class Boom:
        def __init__(self, *a, **k): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *a): return False
        async def post(self, *a, **k): raise RuntimeError("network down")
    monkeypatch.setattr(explainer.httpx, "AsyncClient", Boom)
    res = RiskResult(RiskLevel.medium, 0.5, {"neighbors": 1.0}, "v2")
    text, src = asyncio.run(explainer.explain(res, "Полтавська область", "fake-key", "x"))
    assert src == "template" and text == explainer.TEMPLATES[RiskLevel.medium]


def test_parse_ukrainealarm_official_api():
    from app.sources.ukrainealarm import parse_ukrainealarm
    payload = [
        {"regionId": "27", "regionName": "Львівська область", "regionType": "State",
         "activeAlerts": [{"type": "AIR", "lastUpdate": "2026-11-20T10:00:00Z"}]},
        {"regionId": "31", "regionName": "м. Київ", "regionType": "State",
         "activeAlerts": [{"type": "AIR", "lastUpdate": "2026-11-20T11:00:00Z"}]},
        {"regionId": "1102", "regionName": "Нікопольська громада", "regionType": "Community",
         "regionOblastName": "Дніпропетровська область",
         "activeAlerts": [{"type": "AIR", "lastUpdate": "2026-11-20T11:30:00Z"}]},
        {"regionId": "20", "regionName": "Сумська область", "regionType": "State",
         "activeAlerts": [{"type": "ARTILLERY", "lastUpdate": "2026-11-20T11:30:00Z"}]},
    ]
    st = parse_ukrainealarm(payload)
    assert st["UA-46"].status == AlertStatus.active
    assert st["UA-46"].since == datetime(2026, 11, 20, 10, 0, tzinfo=timezone.utc)
    assert st["UA-30"].status == AlertStatus.active
    assert st["UA-12"].status == AlertStatus.partial
    assert st["UA-59"].status == AlertStatus.none
    with pytest.raises(SourceError):
        parse_ukrainealarm({"not": "a list"})


def test_build_source_prefers_official_api():
    from app.config import Settings
    from app.sources import build_source
    assert build_source(Settings(ukrainealarm_api_key="k", alerts_in_ua_token="t")).name == "ukrainealarm"
    assert build_source(Settings(alerts_in_ua_token="t")).name == "alerts_in_ua"
    assert build_source(Settings()).name == "ubilling"
    assert build_source(Settings(alerts_source="simulated")).name == "simulated"
