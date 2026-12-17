package ua.mptu.alertmap.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.HistoryRecord
import ua.mptu.alertmap.domain.model.RiskAssessment

/** Джерело даних про тривоги та AI-оцінку. Реалізації: Remote (Retrofit) і Fake. */
interface AlertsRepository {
    suspend fun getAlerts(): Result<AlertsOverview>
    suspend fun assessRisk(regionId: String): Result<RiskAssessment>
}

/** Локальна історія оцінок (Room). */
interface HistoryRepository {
    fun observeAll(): Flow<List<HistoryRecord>>
    suspend fun get(id: Long): HistoryRecord?
    suspend fun add(record: HistoryRecord): Long
    suspend fun delete(id: Long)
    suspend fun clear()
}

/** Налаштування користувача: «мій регіон» і останній відомий статус для сповіщень. */
interface UserPrefs {
    val myRegionId: StateFlow<String?>
    fun setMyRegion(id: String?)
    fun lastKnownStatus(regionId: String): AlertStatus?
    fun saveLastKnownStatus(regionId: String, status: AlertStatus)
}
