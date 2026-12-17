from app.config import Settings
from app.sources.alerts_in_ua import AlertsInUaSource
from app.sources.base import AlertSource
from app.sources.simulated import SimulatedSource
from app.sources.ubilling import UbillingSource
from app.sources.ukrainealarm import UkraineAlarmSource


def build_source(settings: Settings) -> AlertSource:
    """Composition root для джерела даних: вибір реалізації за ALERTS_SOURCE.

    auto: офіційне API ukrainealarm (якщо є ключ) -> alerts.in.ua (якщо є токен)
          -> ubilling (реальні дані без ключа).
    """
    mode = settings.alerts_source
    if mode == "simulated":
        return SimulatedSource()
    if mode == "ubilling":
        return UbillingSource(settings.http_timeout_sec)
    if mode == "ukrainealarm":
        if not settings.ukrainealarm_api_key:
            raise RuntimeError("ALERTS_SOURCE=ukrainealarm потребує UKRAINEALARM_API_KEY")
        return UkraineAlarmSource(settings.ukrainealarm_api_key, settings.http_timeout_sec)
    if mode == "alerts_in_ua":
        if not settings.alerts_in_ua_token:
            raise RuntimeError("ALERTS_SOURCE=alerts_in_ua потребує ALERTS_IN_UA_TOKEN")
        return AlertsInUaSource(settings.alerts_in_ua_token, settings.http_timeout_sec)
    if settings.ukrainealarm_api_key:
        return UkraineAlarmSource(settings.ukrainealarm_api_key, settings.http_timeout_sec)
    if settings.alerts_in_ua_token:
        return AlertsInUaSource(settings.alerts_in_ua_token, settings.http_timeout_sec)
    return UbillingSource(settings.http_timeout_sec)
