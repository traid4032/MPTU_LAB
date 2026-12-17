"""Довідник регіонів (24 області, АР Крим, м. Київ) та їхніх сусідів.

Дані згенеровано з OpenStreetMap-кордонів (див. docs/decisions.md).
"""
from __future__ import annotations

import json
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

_DATA = Path(__file__).parent / "data" / "regions.json"


@dataclass(frozen=True)
class Region:
    id: str
    name: str
    neighbors: tuple[str, ...]


@lru_cache(maxsize=1)
def all_regions() -> dict[str, Region]:
    raw = json.loads(_DATA.read_text(encoding="utf-8"))
    return {rid: Region(rid, v["name"], tuple(v["neighbors"])) for rid, v in raw.items()}


@lru_cache(maxsize=1)
def by_name() -> dict[str, Region]:
    """Пошук регіону за назвою, як її віддають зовнішні API."""
    res = {r.name.lower(): r for r in all_regions().values()}
    res["київ"] = res["м. київ"]
    res["м.київ"] = res["м. київ"]
    return res


def find_by_name(name: str) -> Region | None:
    return by_name().get(name.strip().lower())
