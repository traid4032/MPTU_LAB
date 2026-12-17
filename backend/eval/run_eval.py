"""Прогін контрольного набору через API (FastAPI TestClient + fake-джерело).

Запуск з каталогу backend:  python -m eval.run_eval
Результат: eval/results.md і eval/results.json
"""
from __future__ import annotations

import json
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

from app.config import Settings
from app.main import create_app
from app.regions import all_regions
from app.schemas import AlertStatus
from app.service import AlertService
from app.sources.base import AlertSnapshot, RegionState
from fastapi.testclient import TestClient

HERE = Path(__file__).parent
KYIV = timezone(timedelta(hours=2))


class CaseSource:
    name = "eval"

    def __init__(self, case: dict, now: datetime):
        self.case, self.now = case, now

    async def fetch(self) -> AlertSnapshot:
        c = self.case
        fetched = self.now - timedelta(minutes=c["age_min"])
        since = fetched - timedelta(minutes=c["since_min"])
        st = {rid: RegionState(AlertStatus.none) for rid in all_regions()}
        for rid in c.get("active", []):
            st[rid] = RegionState(AlertStatus.active, since)
        for rid in c.get("partial", []):
            st[rid] = RegionState(AlertStatus.partial, since)
        return AlertSnapshot(self.name, fetched, st)


def run_case(case: dict, version: str) -> dict:
    now = datetime(2026, 11, 20, case["hour_kyiv"], 0, tzinfo=KYIV).astimezone(timezone.utc)
    svc = AlertService(CaseSource(case, now), Settings(), clock=lambda: now)
    client = TestClient(create_app(svc), raise_server_exceptions=False)
    t0 = time.perf_counter()
    r = client.post("/api/v1/risk", json={"region_id": case["region"], "model_version": version})
    ms = (time.perf_counter() - t0) * 1000
    if r.status_code != 200:
        actual, score = f"HTTP {r.status_code}", None
    else:
        actual, score = r.json()["risk_level"], r.json()["score"]
    return {"id": case["id"], "title": case["title"], "kind": case.get("kind", "baseline"),
            "expected": case["expected"], "actual": actual, "score": score,
            "ok": actual == case["expected"], "ms": round(ms, 1)}


def main() -> None:
    data = json.loads((HERE / "control_set.json").read_text(encoding="utf-8"))
    out = {}
    for version in ("v1", "v2"):
        out[version] = {
            "baseline": [run_case(c, version) for c in data["baseline"]],
            "new": [run_case(c, version) for c in data["new"]],
        }
    (HERE / "results.json").write_text(json.dumps(out, ensure_ascii=False, indent=1), encoding="utf-8")

    lines = ["# Результати контрольного набору AI", "",
             f"Згенеровано: {datetime.now(KYIV):%Y-%m-%d %H:%M} (python -m eval.run_eval)", ""]
    for part, name in (("baseline", "Базові приклади (Лаб.2/4, регресія)"), ("new", "Нові приклади (Лаб.6/7)")):
        lines += [f"## {name}", "", "| ID | Сценарій | Очікувано | v1 | v2 | score v2 | час v2, мс |",
                  "|---|---|---|---|---|---|---|"]
        for a, b in zip(out["v1"][part], out["v2"][part]):
            lines.append(f"| {a['id']} | {a['title']} | {a['expected']} | {a['actual']}{' ✓' if a['ok'] else ' ✗'} | "
                         f"{b['actual']}{' ✓' if b['ok'] else ' ✗'} | {b['score'] if b['score'] is not None else '—'} | {b['ms']} |")
        lines.append("")
    lines += ["## Підсумок", "", "| Модель | Базові | Нові | Разом |", "|---|---|---|---|"]
    for v in ("v1", "v2"):
        b = sum(x["ok"] for x in out[v]["baseline"]); n = sum(x["ok"] for x in out[v]["new"])
        tb, tn = len(out[v]["baseline"]), len(out[v]["new"])
        lines.append(f"| {v} | {b}/{tb} | {n}/{tn} | {b + n}/{tb + tn} ({(b + n) / (tb + tn):.0%}) |")
    (HERE / "results.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
