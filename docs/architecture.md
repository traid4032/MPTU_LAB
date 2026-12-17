# Architecture

## Компоненти
```
android/app/src/main/java/ua/mptu/alertmap/
├── AlertMapApp.kt            Application: створює AppContainer, канал сповіщень
├── MainActivity.kt           NavHost: map / region/{id} / history, дозвіл на сповіщення
├── di/AppContainer.kt        composition root (ручний DI)
├── core/AppError.kt          категорії помилок для UI
├── domain/
│   ├── model/                AlertsOverview, RegionAlert, RiskAssessment, HistoryRecord…
│   ├── repository/           інтерфейси AlertsRepository, HistoryRepository, UserPrefs
│   └── usecase/              GetAlerts, AssessRisk, CheckMyRegion, AlertTransitionDetector
├── data/
│   ├── remote/               Retrofit API, DTO, мапери DTO→domain
│   ├── repository/           RemoteAlertsRepository (+mapError), FakeAlertsRepository
│   ├── local/                Room (risk_history), SharedPrefsUserPrefs
│   └── geo/                  контури областей з assets/regions.json, point-in-polygon
├── notifications/            AlertNotifier (канал зі звуком res/raw/raketa_alert.mp3)
├── worker/                   AlertCheckWorker (WorkManager)
└── ui/                       map/, region/, history/, theme/, common/

backend/app/
├── main.py        FastAPI, обробники помилок, create_app(service) — composition root
├── service.py     AlertService: кеш знімка, alerts(), risk()
├── sources/       AlertSource: alerts_in_ua | ubilling | simulated (+ build_source)
├── ai/            risk_model.py (ознаки → score → рівень), explainer.py (шаблон/Gemini)
├── regions.py     довідник регіонів і сусідів (data/regions.json)
└── schemas.py     Pydantic-моделі контракту
```

## Потік даних (оцінка ризику)
```
RegionScreen ──tap──▶ RegionViewModel.assess()
   ▲                        │
   │ StateFlow<RegionUiState>▼
   │                 AssessRiskUseCase ── перевірка коду UA-NN
   │                        │
   │                 AlertsRepository (interface)
   │                   ├─ RemoteAlertsRepository ──HTTP POST /api/v1/risk──▶ FastAPI
   │                   └─ FakeAlertsRepository (демо)                         │
   │                        │                                    AlertService.snapshot() (кеш 20 с)
   │                        │                                         │ AlertSource.fetch()
   │                        │                                    risk_model.assess() → explainer
   │                 HistoryRepository (Room) ◀── лише успішні, level != UNKNOWN
   └──────────── Success / NoResult / Error(category) ◀──────── JSON RiskResponse
```

## Потік сповіщень
MapViewModel (кожні 30 с, лише коли застосунок на екрані) або AlertCheckWorker (кожні 15 хв) → GetAlertsUseCase → CheckMyRegionUseCase (порівнює з останнім збереженим статусом) → AlertNotifier → NotificationChannel `air_alerts_raketa_v1` зі звуком `raketa_alert.mp3`.

## До / після Лаб.5
- **До:** ViewModel викликав Retrofit напряму, DTO використовувались як модель екрана, помилки — рядки з exception.message.
- **Після:** інтерфейс AlertsRepository з двома реалізаціями (Remote/Fake), use cases, мапери DTO→domain, AppError-категорії, DI через AppContainer.
