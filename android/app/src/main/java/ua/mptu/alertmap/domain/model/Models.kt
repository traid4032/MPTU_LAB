package ua.mptu.alertmap.domain.model

import java.time.Instant

enum class AlertStatus { NONE, PARTIAL, ACTIVE }

data class RegionAlert(
    val id: String,
    val name: String,
    val status: AlertStatus,
    val since: Instant?,
)

data class AlertsOverview(
    val source: String,
    val updatedAt: Instant,
    val activeCount: Int,
    val regions: List<RegionAlert>,
) {
    fun find(regionId: String): RegionAlert? = regions.firstOrNull { it.id == regionId }
}

enum class RiskLevel { LOW, MEDIUM, HIGH, UNKNOWN }

data class RiskFactor(val code: String, val title: String, val weight: Double)

data class RiskAssessment(
    val regionId: String,
    val regionName: String,
    val currentStatus: AlertStatus,
    val level: RiskLevel,
    val score: Double?,
    val factors: List<RiskFactor>,
    val recommendation: String,
    val explanationSource: String,
    val modelVersion: String,
    val dataAgeSec: Double,
    val generatedAt: Instant,
)

/** Запис історії (Лаб.4). Зберігаються лише успішні, придатні результати. */
data class HistoryRecord(
    val id: Long = 0,
    val createdAt: Instant,
    val regionId: String,
    val regionName: String,
    val inputSummary: String,
    val level: RiskLevel,
    val score: Double?,
    val recommendation: String,
    val factorsSummary: String,
    val modelVersion: String,
    val status: String = "готово",
)

/** Контур регіону для мапи (координати у системі мапи 0..width × 0..height). */
data class RegionShape(
    val id: String,
    val name: String,
    val points: FloatArray,
    val labelX: Float,
    val labelY: Float,
) {
    override fun equals(other: Any?): Boolean = other is RegionShape && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

data class UkraineMapGeometry(val width: Float, val height: Float, val regions: List<RegionShape>)
