from datetime import timedelta

from app.schemas import AlertStatus
from tests.conftest import NOW, FakeSource, make_client

A = AlertStatus.active


def test_health_ok():
    r = make_client(FakeSource()).get("/health")
    assert r.status_code == 200
    assert r.json()["status"] == "ok"
    assert r.json()["source"] == "fake"


def test_alerts_returns_all_regions_with_statuses():
    r = make_client(FakeSource({"UA-46": A, "UA-63": AlertStatus.partial})).get("/api/v1/alerts")
    assert r.status_code == 200
    body = r.json()
    assert len(body["regions"]) == 26
    by_id = {x["id"]: x for x in body["regions"]}
    assert by_id["UA-46"]["status"] == "active"
    assert by_id["UA-63"]["status"] == "partial"
    assert by_id["UA-30"]["status"] == "none"
    assert body["active_count"] == 2


def test_risk_high_when_region_and_neighbors_alerted():
    src = FakeSource({"UA-63": A, "UA-59": A, "UA-53": A, "UA-12": A, "UA-14": A, "UA-09": A})
    r = make_client(src).post("/api/v1/risk", json={"region_id": "UA-63"})
    assert r.status_code == 200
    body = r.json()
    assert body["risk_level"] == "high"
    assert body["current_status"] == "active"
    assert 0.65 <= body["score"] <= 1
    assert {"own", "neighbors"} <= {f["code"] for f in body["factors"]}
    assert body["explanation_source"] == "template"


def test_risk_low_when_quiet():
    r = make_client(FakeSource()).post("/api/v1/risk", json={"region_id": "UA-21"})
    assert r.json()["risk_level"] == "low"


def test_risk_unknown_region_returns_404():
    r = make_client(FakeSource()).post("/api/v1/risk", json={"region_id": "UA-99"})
    assert r.status_code == 404
    assert r.json()["error"] == "unknown_region"


def test_risk_validation_errors():
    c = make_client(FakeSource())
    assert c.post("/api/v1/risk", json={}).status_code == 422
    assert c.post("/api/v1/risk", json={"region_id": "Київ"}).status_code == 422
    r = c.post("/api/v1/risk", json={"region_id": "UA-32", "model_version": "v9"})
    assert r.status_code == 422
    assert "model_version" in r.json()["message"]


def test_source_unavailable_returns_503_without_internals():
    r = make_client(FakeSource(fail=True)).get("/api/v1/alerts")
    assert r.status_code == 503
    assert r.json() == {"error": "source_unavailable", "message": "Джерело тривог недоступне"}
    assert "Traceback" not in r.text


def test_stale_data_gives_unknown_in_v2_but_not_v1():
    src = FakeSource({"UA-32": A}, fetched_at=NOW - timedelta(minutes=30))
    svc_now = NOW
    c = make_client(src, now=svc_now)
    v2 = c.post("/api/v1/risk", json={"region_id": "UA-32", "model_version": "v2"}).json()
    assert v2["risk_level"] == "unknown" and v2["score"] is None
    v1 = c.post("/api/v1/risk", json={"region_id": "UA-32", "model_version": "v1"}).json()
    assert v1["risk_level"] in ("medium", "high")


def test_snapshot_is_cached_between_requests():
    src = FakeSource()
    c = make_client(src)
    c.get("/api/v1/alerts")
    c.post("/api/v1/risk", json={"region_id": "UA-46"})
    assert src.calls == 1
