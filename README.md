# Мапа тривог України (AlertMap UA)

Android-застосунок (Kotlin, Jetpack Compose) + backend (Python, FastAPI): мапа повітряних тривог по областях, сповіщення зі звуком «ракета» для вашого регіону, AI-оцінка ризику та історія оцінок.

Курс «Програмування мобільних додатків», лабораторні роботи 1–7.
- Лаб.5 — **варіант А** (архітектура мобільного клієнта), сценарій «AI-оцінка ризику регіону».
- Лаб.6 — **варіант А** (розширення наявної AI-функції: сусіди, тривалість, ніч, стан `unknown`).

```
проект МПТУ/
├── android/      Android Studio проєкт (відкривати саме цю папку)
├── backend/      FastAPI + AI-компонент + тести + eval
├── docs/         Knowledge Base (9 файлів)
├── concept.md    концепція (Лаб.1)
└── Звіти/        звіти до лабораторних 1–7 (.docx)
```

## 1. Вимоги до середовища
- Android Studio (Ladybug 2024.2 або новіша), JDK 17+ (вбудований у Studio), Android SDK 35.
- Емулятор або телефон з Android 8.0+ (API 26+).
- Python 3.10+.

## 2. Запуск backend (Windows, PowerShell)
```powershell
cd backend
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
copy .env.example .env          # за бажанням вписати токени
uvicorn app.main:app --host 0.0.0.0 --port 8000
```
Перевірка: відкрити http://localhost:8000/health (поле `source` показує, звідки беруться дані) і http://localhost:8000/docs.

**Реальні тривоги:** застосунок показує реальні дані з будь-яким джерелом, крім `simulated`. Без жодних ключів працює `ubilling`; щоб брати дані з **офіційного** API, отримайте ключ і впишіть `UKRAINEALARM_API_KEY=...` у `backend/.env`.

Джерело даних задається `ALERTS_SOURCE` у `.env`:
| Значення | Що робить |
|---|---|
| `auto` (за замовчуванням) | офіційне API, якщо є `UKRAINEALARM_API_KEY` → alerts.in.ua, якщо є `ALERTS_IN_UA_TOKEN` → інакше ubilling (реальні дані без ключа) |
| `ukrainealarm` | **офіційне API «Повітряна тривога»** (Мінцифри, мапа map.ukrainealarm.com), ключ — за заявкою на https://api.ukrainealarm.com/ |
| `alerts_in_ua` | API alerts.in.ua, потрібен токен (https://alerts.in.ua/api-request) |
| `ubilling` | публічне джерело без ключа (реальні тривоги, неофіційне дзеркало) |
| `simulated` | **офлайн-демо**, стан змінюється кожні 2 хв (не реальні дані!) |

`GEMINI_API_KEY` (необов'язково) — пораду формулює Gemini, без ключа — шаблон.

## 3. Запуск Android
1. Android Studio → **Open** → папка `android`. Дочекатися Gradle Sync (завантажить Gradle 8.14.3 і залежності).
2. Адреса backend — у `android/local.properties` (приклад: `local.properties.example`):
   - емулятор: `api.baseUrl=http://10.0.2.2:8000/` (значення за замовчуванням);
   - телефон: `api.baseUrl=http://<IP ноутбука>:8000/` (той самий Wi-Fi; IP — `ipconfig`);
   - без backend: `api.useFake=true` (демо-дані).
3. **Run ▶** (конфігурація `app`). На Android 13+ дозволити сповіщення.
4. APK: **Build → Build APK(s)** або `gradlew assembleDebug` → `android/app/build/outputs/apk/debug/app-debug.apk`.

## 4. Перевірка
1. Мапа зафарбована, внизу список областей, «джерело: …».
2. Тап по своїй області → «☆ Зробити моїм регіоном» → «🔔 Тест звуку» — сповіщення зі звуком ракети.
3. «Оцінити ризик» → рівень, фактори, порада → кнопка-список у шапці мапи → запис в історії.
4. Збій: зупинити backend (Ctrl+C) → «Оновити» → повідомлення про помилку; запустити → «Повторити».
5. Сповіщення про тривогу: `ALERTS_SOURCE=simulated`, мій регіон — напр. Київська область; при зміні стану (кожні 2 хв) прийде сповіщення, поки застосунок відкритий (у фоні — до 15 хв).

Тести: `cd backend && python -m pytest -q` (18 тестів), `python -m eval.run_eval` (контрольний набір AI), `cd android && gradlew test`.

## 5. Звук сповіщень
Файл `android/app/src/main/res/raw/raketa_alert.mp3` (1.5 с), канал `air_alerts_raketa_v1`. Щоб замінити звук: покладіть інший mp3 з тим самим ім'ям **і** змініть `CHANNEL_ID` в `AlertNotifier.kt` (Android кешує звук каналу) або перевстановіть застосунок.

## 6. Безпека конфігурації
`.env`, `local.properties`, токени й ключі — поза Git (`.gitignore`). У застосунок не передаються жодні персональні дані: лише код обраної області.

## 7. Відомі обмеження
Див. `docs/known-limitations.md` (фонові сповіщення до 15 хв, неофіційне джерело ubilling, експертна AI-модель).
