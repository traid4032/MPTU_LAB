package ua.mptu.alertmap.data.remote

import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.RegionAlert
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.model.RiskFactor
import ua.mptu.alertmap.domain.model.RiskLevel
import java.time.Instant
import java.time.OffsetDateTime

/** API-моделі відокремлені від domain (Лаб.5): перетворення лише тут. */
internal fun parseInstantOrNull(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

internal fun parseStatus(value: String): AlertStatus = when (value.lowercase()) {
    "active" -> AlertStatus.ACTIVE
    "partial" -> AlertStatus.PARTIAL
    else -> AlertStatus.NONE
}

internal fun parseLevel(value: String): RiskLevel = when (value.lowercase()) {
    "low" -> RiskLevel.LOW
    "medium" -> RiskLevel.MEDIUM
    "high" -> RiskLevel.HIGH
    else -> RiskLevel.UNKNOWN
}

fun AlertsDto.toDomain(): AlertsOverview = AlertsOverview(
    source = source,
    updatedAt = parseInstantOrNull(updatedAt) ?: throw AppError.InvalidResponse(),
    activeCount = activeCount,
    regions = regions.map { RegionAlert(it.id, it.name, parseStatus(it.status), parseInstantOrNull(it.since)) },
)

fun RiskDto.toDomain(): RiskAssessment = RiskAssessment(
    regionId = regionId,
    regionName = regionName,
    currentStatus = parseStatus(currentStatus),
    level = parseLevel(riskLevel),
    score = score,
    factors = factors.map { RiskFactor(it.code, it.title, it.weight) },
    recommendation = recommendation,
    explanationSource = explanationSource,
    modelVersion = modelVersion,
    dataAgeSec = dataAgeSec,
    generatedAt = parseInstantOrNull(generatedAt) ?: throw AppError.InvalidResponse(),
)
