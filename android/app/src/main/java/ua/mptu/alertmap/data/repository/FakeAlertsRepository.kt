package ua.mptu.alertmap.data.repository

import kotlinx.coroutines.delay
import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.RegionAlert
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.model.RiskFactor
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.repository.AlertsRepository
import java.time.Instant

/**
 * Друга реалізація AlertsRepository (Лаб.5): працює без backend і мережі.
 * Вмикається через api.useFake=true у local.properties. Дані НЕ реальні.
 */
class FakeAlertsRepository(
    private val regions: List<Pair<String, String>>,
    private val clock: () -> Instant = { Instant.now() },
    private val latencyMs: Long = 400,
) : AlertsRepository {

    /** Для демонстрації збою: наступний виклик завершиться помилкою мережі. */
    var failNext: Boolean = false

    private val alwaysAlert = setOf("UA-14", "UA-09", "UA-63", "UA-23", "UA-65")

    private fun snapshot(now: Instant): List<RegionAlert> {
        val slot = now.epochSecond / 120
        return regions.map { (id, name) ->
            val h = (id.hashCode().toLong() * 31 + slot).let { it xor (it ushr 7) } and 0xFFL
            val active = id in alwaysAlert || h < 50
            RegionAlert(id, name, if (active) AlertStatus.ACTIVE else AlertStatus.NONE,
                if (active) now.minusSeconds(600) else null)
        }
    }

    override suspend fun getAlerts(): Result<AlertsOverview> {
        delay(latencyMs)
        if (failNext) { failNext = false; return Result.failure(AppError.Network()) }
        val now = clock()
        val list = snapshot(now)
        return Result.success(AlertsOverview("fake (демо)", now, list.count { it.status != AlertStatus.NONE }, list))
    }

    override suspend fun assessRisk(regionId: String): Result<RiskAssessment> {
        delay(latencyMs)
        if (failNext) { failNext = false; return Result.failure(AppError.Network()) }
        val now = clock()
        val list = snapshot(now)
        val region = list.firstOrNull { it.id == regionId } ?: return Result.failure(AppError.NotFound())
        val share = list.count { it.status != AlertStatus.NONE }.toDouble() / list.size
        val own = if (region.status == AlertStatus.NONE) 0.0 else 1.0
        val z = -2.7 + 4.2 * own + 1.0 * share
        val score = 1 / (1 + Math.exp(-z))
        val level = when { score < 0.35 -> RiskLevel.LOW; score < 0.65 -> RiskLevel.MEDIUM; else -> RiskLevel.HIGH }
        return Result.success(
            RiskAssessment(
                regionId, region.name, region.status, level, Math.round(score * 1000) / 1000.0,
                listOf(RiskFactor("own", "Тривога в обраному регіоні", 4.2 * own),
                    RiskFactor("share", "Частка регіонів під тривогою", share)).filter { it.weight > 0 },
                "Демо-режим: дані не реальні. Орієнтуйтеся на офіційні сигнали тривоги.",
                "template", "fake", 0.0, now,
            )
        )
    }
}
