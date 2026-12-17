"""Симульоване джерело для демонстрації без інтернету / токена.

Детерміновано змінює стан кожні SLOT_SEC секунд: прифронтові регіони мають вищу
ймовірність тривоги. Дані НЕ є реальними — у відповіді source="simulated".
"""
from __future__ import annotations

import hashlib
from datetime import datetime, timedelta, timezone

from app.regions import all_regions
from app.schemas import AlertStatus
from app.sources.base import AlertSnapshot, RegionState, utcnow

SLOT_SEC = 120

# Базова ймовірність тривоги для регіону в одному слоті
_BASE_P = {
    "UA-14": 0.85, "UA-09": 0.8, "UA-63": 0.75, "UA-23": 0.7, "UA-65": 0.7, "UA-59": 0.65,
    "UA-12": 0.55, "UA-43": 0.5, "UA-48": 0.45, "UA-74": 0.4, "UA-53": 0.4, "UA-51": 0.35,
    "UA-35": 0.3, "UA-71": 0.3, "UA-32": 0.3, "UA-30": 0.3,
}
_DEFAULT_P = 0.18


def _rand(key: str) -> float:
    h = hashlib.sha256(key.encode()).digest()
    return int.from_bytes(h[:8], "big") / 2**64


def simulated_states(now: datetime) -> dict[str, RegionState]:
    slot = int(now.timestamp()) // SLOT_SEC
    slot_start = datetime.fromtimestamp(slot * SLOT_SEC, tz=timezone.utc)
    states = {}
    for rid in all_regions():
        p = _BASE_P.get(rid, _DEFAULT_P)
        if _rand(f"{rid}:{slot}") < p:
            # шукаємо початок безперервної тривоги (до 30 слотів назад)
            start = slot
            while start > slot - 30 and _rand(f"{rid}:{start - 1}") < _BASE_P.get(rid, _DEFAULT_P):
                start -= 1
            since = slot_start - timedelta(seconds=(slot - start) * SLOT_SEC)
            states[rid] = RegionState(AlertStatus.active, since)
        else:
            states[rid] = RegionState(AlertStatus.none)
    return states


class SimulatedSource:
    name = "simulated"

    async def fetch(self) -> AlertSnapshot:
        now = utcnow()
        return AlertSnapshot(self.name, now, simulated_states(now))
