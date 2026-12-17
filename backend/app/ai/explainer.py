"""Формування рекомендації: шаблон (за замовчуванням) або Gemini (якщо є GEMINI_API_KEY).

У Gemini передаються лише знеособлені ознаки (назва області, рівень, фактори) —
жодних даних користувача. При будь-якій помилці/таймауті — fallback на шаблон.
"""
from __future__ import annotations

import logging

import httpx

from app.ai.risk_model import FACTOR_TITLES, RiskResult
from app.schemas import RiskLevel

log = logging.getLogger(__name__)

TEMPLATES = {
    RiskLevel.high: "Високий ризик. Перейдіть в укриття або безпечне місце (правило двох стін), "
                    "стежте за офіційними каналами та не публікуйте наслідки атак.",
    RiskLevel.medium: "Середній ризик. Тримайте телефон зарядженим, визначте найближче укриття "
                      "та будьте готові швидко туди перейти.",
    RiskLevel.low: "Низький ризик зараз. Не ігноруйте сигнали тривоги — ситуація може швидко змінитися.",
    RiskLevel.unknown: "Немає актуальних даних для оцінки. Перевірте з'єднання й оновіть пізніше; "
                       "орієнтуйтеся на офіційні сигнали тривоги.",
}


def template_text(result: RiskResult) -> str:
    return TEMPLATES[result.level]


def top_factors(result: RiskResult, n: int = 3) -> list[tuple[str, str, float]]:
    items = sorted(((k, v) for k, v in result.contributions.items() if v > 0), key=lambda kv: -kv[1])[:n]
    return [(k, FACTOR_TITLES[k], round(v, 2)) for k, v in items]


async def explain(result: RiskResult, region_name: str, api_key: str | None, model: str,
                  timeout: float = 8.0) -> tuple[str, str]:
    """Повертає (текст рекомендації, джерело: template|gemini)."""
    if not api_key or result.level == RiskLevel.unknown:
        return template_text(result), "template"
    factors = ", ".join(t for _, t, _ in top_factors(result)) or "немає"
    prompt = (
        "Ти помічник цивільної безпеки. Дай 1-2 короткі речення українською з практичною порадою "
        "для мешканця регіону. Не вигадуй фактів про атаки, не називай конкретні цілі чи зброю.\n"
        f"Регіон: {region_name}. Рівень ризику: {result.level.value}. Ключові фактори: {factors}."
    )
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    body = {"contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {"temperature": 0.3, "maxOutputTokens": 120}}
    try:
        async with httpx.AsyncClient() as c:
            r = await c.post(url, params={"key": api_key}, json=body, timeout=timeout)
        r.raise_for_status()
        text = r.json()["candidates"][0]["content"]["parts"][0]["text"].strip()
        if not text:
            raise ValueError("empty")
        return text[:400], "gemini"
    except Exception as e:  # noqa: BLE001 — будь-яка помилка AI -> контрольований fallback
        log.warning("Gemini недоступний, використовую шаблон: %s", type(e).__name__)
        return template_text(result), "template"
