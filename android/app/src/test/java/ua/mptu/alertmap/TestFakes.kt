package ua.mptu.alertmap

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.HistoryRecord
import ua.mptu.alertmap.domain.model.RegionAlert
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.model.RiskFactor
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.repository.AlertsRepository
import ua.mptu.alertmap.domain.repository.HistoryRepository
import ua.mptu.alertmap.domain.repository.UserPrefs
import java.time.Instant

val T0: Instant = Instant.parse("2026-11-20T12:00:00Z")

fun overview(vararg active: String) = AlertsOverview(
    source = "test", updatedAt = T0, activeCount = active.size,
    regions = listOf("UA-32" to "Київська область", "UA-30" to "м. Київ", "UA-46" to "Львівська область").map { (id, n) ->
        RegionAlert(id, n, if (id in active) AlertStatus.ACTIVE else AlertStatus.NONE, if (id in active) T0 else null)
    },
)

fun assessment(level: RiskLevel, regionId: String = "UA-32") = RiskAssessment(
    regionId, "Київська область", AlertStatus.ACTIVE, level, if (level == RiskLevel.UNKNOWN) null else 0.8,
    listOf(RiskFactor("own", "Тривога в обраному регіоні", 4.2)), "Перейдіть в укриття", "template", "v2", 0.0, T0,
)

/** Stub-репозиторій: повертає результати з черги, рахує виклики. */
class StubAlertsRepository(
    var alerts: MutableList<Result<AlertsOverview>> = mutableListOf(),
    var risks: MutableList<Result<RiskAssessment>> = mutableListOf(),
) : AlertsRepository {
    var riskCalls = 0
    override suspend fun getAlerts(): Result<AlertsOverview> =
        if (alerts.size > 1) alerts.removeAt(0) else alerts.first()
    override suspend fun assessRisk(regionId: String): Result<RiskAssessment> {
        riskCalls++
        return if (risks.size > 1) risks.removeAt(0) else risks.first()
    }
}

class InMemoryHistory : HistoryRepository {
    private val data = MutableStateFlow<List<HistoryRecord>>(emptyList())
    private var nextId = 1L
    val items: List<HistoryRecord> get() = data.value
    override fun observeAll(): Flow<List<HistoryRecord>> = data.map { l -> l.sortedByDescending { it.createdAt } }
    override suspend fun get(id: Long) = data.value.firstOrNull { it.id == id }
    override suspend fun add(record: HistoryRecord): Long {
        val id = nextId++
        data.value = data.value + record.copy(id = id)
        return id
    }
    override suspend fun delete(id: Long) { data.value = data.value.filterNot { it.id == id } }
    override suspend fun clear() { data.value = emptyList() }
}

class InMemoryPrefs(initial: String? = null) : UserPrefs {
    private val region = MutableStateFlow(initial)
    private val last = mutableMapOf<String, AlertStatus>()
    override val myRegionId: StateFlow<String?> = region
    override fun setMyRegion(id: String?) { region.value = id }
    override fun lastKnownStatus(regionId: String) = last[regionId]
    override fun saveLastKnownStatus(regionId: String, status: AlertStatus) { last[regionId] = status }
}
