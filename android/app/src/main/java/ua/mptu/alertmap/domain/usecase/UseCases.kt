package ua.mptu.alertmap.domain.usecase

import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.HistoryRecord
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.repository.AlertsRepository
import ua.mptu.alertmap.domain.repository.HistoryRepository
import ua.mptu.alertmap.domain.repository.UserPrefs

class GetAlertsUseCase(private val repository: AlertsRepository) {
    suspend operator fun invoke(): Result<AlertsOverview> = repository.getAlerts()
}

/**
 * Основний AI-сценарій: перевірка вводу -> запит оцінки -> збереження в історію.
 * Результат UNKNOWN (немає придатних даних) не зберігається як «готовий».
 */
class AssessRiskUseCase(
    private val repository: AlertsRepository,
    private val history: HistoryRepository,
) {
    suspend operator fun invoke(regionId: String): Result<RiskAssessment> {
        if (!REGION_ID.matches(regionId)) {
            return Result.failure(AppError.Validation("Некоректний код регіону: $regionId"))
        }
        val result = repository.assessRisk(regionId)
        result.onSuccess { a ->
            if (a.level != RiskLevel.UNKNOWN) history.add(a.toHistoryRecord())
        }
        return result
    }

    companion object {
        val REGION_ID = Regex("^UA-\\d{2}$")
    }
}

fun RiskAssessment.toHistoryRecord() = HistoryRecord(
    createdAt = generatedAt,
    regionId = regionId,
    regionName = regionName,
    inputSummary = "$regionName · статус: ${currentStatus.labelUa()}",
    level = level,
    score = score,
    recommendation = recommendation,
    factorsSummary = factors.joinToString("; ") { "${it.title} (+${"%.2f".format(it.weight)})" },
    modelVersion = modelVersion,
)

fun AlertStatus.labelUa(): String = when (this) {
    AlertStatus.ACTIVE -> "тривога"
    AlertStatus.PARTIAL -> "часткова тривога"
    AlertStatus.NONE -> "немає тривоги"
}

enum class AlertTransition { STARTED, ENDED }

/** Чиста логіка визначення зміни статусу (тестується без Android). */
object AlertTransitionDetector {
    fun detect(previous: AlertStatus?, current: AlertStatus): AlertTransition? {
        if (previous == null) return null  // перший запуск — не сповіщаємо про вже наявний стан
        val wasAlert = previous != AlertStatus.NONE
        val isAlert = current != AlertStatus.NONE
        return when {
            !wasAlert && isAlert -> AlertTransition.STARTED
            wasAlert && !isAlert -> AlertTransition.ENDED
            else -> null
        }
    }
}

/** Перевіряє «мій регіон» у свіжому знімку й повертає подію для сповіщення. */
class CheckMyRegionUseCase(private val prefs: UserPrefs) {
    data class Event(val regionName: String, val transition: AlertTransition)

    operator fun invoke(overview: AlertsOverview): Event? {
        val id = prefs.myRegionId.value ?: return null
        val region = overview.find(id) ?: return null
        val transition = AlertTransitionDetector.detect(prefs.lastKnownStatus(id), region.status)
        prefs.saveLastKnownStatus(id, region.status)
        return transition?.let { Event(region.name, it) }
    }
}
