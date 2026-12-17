"""Конфігурація backend через змінні оточення (секрети не зберігаються в коді)."""
from __future__ import annotations

import os
from dataclasses import dataclass


def _load_dotenv(path: str = ".env") -> None:
    """Мінімальний завантажувач .env (без додаткових залежностей). Змінні оточення мають пріоритет."""
    if not os.path.exists(path):
        return
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            os.environ.setdefault(key.strip(), value.strip())


@dataclass(frozen=True)
class Settings:
    # auto | ukrainealarm | alerts_in_ua | ubilling | simulated
    alerts_source: str = "auto"
    ukrainealarm_api_key: str | None = None
    alerts_in_ua_token: str | None = None
    gemini_api_key: str | None = None
    gemini_model: str = "gemini-2.0-flash"
    http_timeout_sec: float = 8.0
    cache_ttl_sec: float = 20.0
    # Дані старші за цей поріг вважаються застарілими -> AI повертає "unknown"
    stale_after_sec: float = 600.0

    @staticmethod
    def from_env() -> "Settings":
        _load_dotenv()
        return Settings(
            alerts_source=os.getenv("ALERTS_SOURCE", "auto").strip().lower(),
            ukrainealarm_api_key=os.getenv("UKRAINEALARM_API_KEY") or None,
            alerts_in_ua_token=os.getenv("ALERTS_IN_UA_TOKEN") or None,
            gemini_api_key=os.getenv("GEMINI_API_KEY") or None,
            gemini_model=os.getenv("GEMINI_MODEL", "gemini-2.0-flash"),
            http_timeout_sec=float(os.getenv("HTTP_TIMEOUT_SEC", "8")),
            cache_ttl_sec=float(os.getenv("CACHE_TTL_SEC", "20")),
            stale_after_sec=float(os.getenv("STALE_AFTER_SEC", "600")),
        )
