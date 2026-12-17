# API contract (backend v1.3.0)

Базова адреса: емулятор `http://10.0.2.2:8000/`, телефон `http://<IP ноутбука>:8000/`. Swagger: `/docs`.

## GET /health
200 → `{"status":"ok","source":"ukrainealarm","version":"1.3.0"}` (`source`: ukrainealarm | alerts_in_ua | ubilling | simulated)

## GET /api/v1/alerts
200 →
```json
{"source":"ubilling","updated_at":"2026-12-08T22:03:15Z","active_count":10,
 "regions":[{"id":"UA-46","name":"Львівська область","status":"active","since":"2026-12-08T22:00:00Z"}, …]}
```
`status`: `none | partial | active`; `since` — UTC або `null`. Завжди 26 регіонів.

## POST /api/v1/risk
Запит: `{"region_id":"UA-63","model_version":"v2"}` (`region_id` — `^UA-\d{2}$`, `model_version` — `v1|v2`, за замовчуванням `v2`).

200 →
```json
{"region_id":"UA-63","region_name":"Харківська область","current_status":"active",
 "risk_level":"high","score":0.954,
 "factors":[{"code":"own","title":"Тривога в обраному регіоні","weight":4.2}],
 "recommendation":"Високий ризик. Перейдіть в укриття…","explanation_source":"template",
 "model_version":"v2","data_age_sec":0.0,"generated_at":"2026-12-08T22:03:15Z"}
```
`risk_level`: `low | medium | high | unknown` (`unknown` → `score: null`, немає придатного результату).

## Помилки (єдиний формат `{"error": "...", "message": "..."}`)
| Код | error | Коли |
|---|---|---|
| 404 | unknown_region | код формату UA-NN, але регіону немає |
| 422 | validation_error | порожнє тіло, неправильний формат поля |
| 503 | source_unavailable | джерело тривог недоступне / некоректна відповідь джерела |
| 500 | internal | непередбачена помилка (без stack trace) |
