"""AI-компонент: оцінка ризику повітряної загрози для обраного регіону.

Модель — логістична регресія з експертно заданими вагами (без навчання на
реальних даних, див. docs/ai-component.md). Конвеєр розділено на 3 кроки:

    prepare_features()  -> перевірка й підготовка ознак
    predict()           -> обчислення ймовірності (sigmoid)
    to_level()          -> перетворення результату в рівень ризику

v1 (Лаб.2, baseline): власний статус + частка регіонів під тривогою.
v2 (Лаб.6, варіант А — розширення): + сусідні регіони, тривалість тривоги,
нічний час, перевірка свіжості даних (результат "unknown").
"""
from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

from app.regions import Region
from app.schemas import AlertStatus, RiskLevel
from app.sources.base import AlertSnapshot

KYIV_TZ = timezone(timedelta(hours=2))  # спрощено, без переходу на літній час

LOW_MAX = 0.35
MEDIUM_MAX = 0.65

WEIGHTS = {
    "v1": {"bias": -2.2, "own": 3.5, "share": 2.0},
    "v2": {"bias": -2.7, "own": 4.2, "share": 1.0, "neighbors": 4.8, "duration": 0.5, "night": 0.6},
}

FACTOR_TITLES = {
    "own": "Тривога в обраному регіоні",
    "share": "Частка регіонів України під тривогою",
    "neighbors": "Тривога в сусідніх регіонах",
    "duration": "Тривалість поточної тривоги",
    "night": "Нічний час (вища частота атак)",
}


@dataclass(frozen=True)
class Features:
    own: float
    share: float
    neighbors: float
    duration: float     # 0..1, нормовано до 3 год
    night: float        # 0 або 1
    data_age_sec: float


@dataclass(frozen=True)
class RiskResult:
    level: RiskLevel
    score: float | None
    contributions: dict[str, float]
    model_version: str


def _status_value(s: AlertStatus) -> float:
    return {AlertStatus.active: 1.0, AlertStatus.partial: 0.5, AlertStatus.none: 0.0}[s]


def prepare_features(region: Region, snapshot: AlertSnapshot, now: datetime) -> Features:
    states = snapshot.states
    own_state = snapshot.status_of(region.id)
    total = max(len(states), 1)
    share = sum(1 for s in states.values() if s.status != AlertStatus.none) / total
    neigh = [snapshot.status_of(n) for n in region.neighbors]
    neighbors = sum(_status_value(s.status) for s in neigh) / len(neigh) if neigh else 0.0
    duration = 0.0
    if own_state.status != AlertStatus.none and own_state.since is not None:
        hours = max((now - own_state.since).total_seconds(), 0) / 3600
        duration = min(hours / 3.0, 1.0)
    hour = now.astimezone(KYIV_TZ).hour
    night = 1.0 if hour < 6 or hour >= 23 else 0.0
    age = max((now - snapshot.fetched_at).total_seconds(), 0.0)
    return Features(_status_value(own_state.status), share, neighbors, duration, night, age)


def predict(f: Features, version: str = "v2") -> tuple[float, dict[str, float]]:
    w = WEIGHTS[version]
    values = {"own": f.own, "share": f.share, "neighbors": f.neighbors, "duration": f.duration, "night": f.night}
    contrib = {k: w[k] * values[k] for k in w if k != "bias"}
    z = w["bias"] + sum(contrib.values())
    return 1 / (1 + math.exp(-z)), contrib


def to_level(score: float) -> RiskLevel:
    if score < LOW_MAX:
        return RiskLevel.low
    if score < MEDIUM_MAX:
        return RiskLevel.medium
    return RiskLevel.high


def assess(region: Region, snapshot: AlertSnapshot, now: datetime, version: str = "v2",
           stale_after_sec: float = 600.0) -> RiskResult:
    f = prepare_features(region, snapshot, now)
    if version == "v2" and (f.data_age_sec > stale_after_sec or not snapshot.states):
        return RiskResult(RiskLevel.unknown, None, {}, version)
    score, contrib = predict(f, version)
    return RiskResult(to_level(score), round(score, 3), contrib, version)
