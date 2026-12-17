package ua.mptu.alertmap.di

import android.content.Context
import androidx.room.Room
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ua.mptu.alertmap.BuildConfig
import ua.mptu.alertmap.data.geo.loadMapGeometry
import ua.mptu.alertmap.data.local.AppDatabase
import ua.mptu.alertmap.data.local.RoomHistoryRepository
import ua.mptu.alertmap.data.local.SharedPrefsUserPrefs
import ua.mptu.alertmap.data.remote.AlertsApi
import ua.mptu.alertmap.data.repository.FakeAlertsRepository
import ua.mptu.alertmap.data.repository.RemoteAlertsRepository
import ua.mptu.alertmap.domain.model.UkraineMapGeometry
import ua.mptu.alertmap.domain.repository.AlertsRepository
import ua.mptu.alertmap.domain.repository.HistoryRepository
import ua.mptu.alertmap.domain.repository.UserPrefs
import ua.mptu.alertmap.domain.usecase.AssessRiskUseCase
import ua.mptu.alertmap.domain.usecase.CheckMyRegionUseCase
import ua.mptu.alertmap.domain.usecase.GetAlertsUseCase
import ua.mptu.alertmap.notifications.AlertNotifier
import java.util.concurrent.TimeUnit

/**
 * Composition root (ручний DI, Лаб.5). Усі залежності створюються тут і
 * передаються у ViewModel через конструктори.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val api: AlertsApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AlertsApi::class.java)
    }

    val mapGeometry: UkraineMapGeometry by lazy { loadMapGeometry(appContext) }

    val alertsRepository: AlertsRepository by lazy {
        if (BuildConfig.USE_FAKE_REPOSITORY) {
            FakeAlertsRepository(mapGeometry.regions.map { it.id to it.name })
        } else {
            RemoteAlertsRepository(api)
        }
    }

    private val database: AppDatabase by lazy {
        Room.databaseBuilder(appContext, AppDatabase::class.java, "alert_map.db").build()
    }

    val historyRepository: HistoryRepository by lazy { RoomHistoryRepository(database.riskRecordDao()) }
    val userPrefs: UserPrefs by lazy { SharedPrefsUserPrefs(appContext) }
    val notifier: AlertNotifier by lazy { AlertNotifier(appContext) }

    val getAlerts: GetAlertsUseCase by lazy { GetAlertsUseCase(alertsRepository) }
    val assessRisk: AssessRiskUseCase by lazy { AssessRiskUseCase(alertsRepository, historyRepository) }
    val checkMyRegion: CheckMyRegionUseCase by lazy { CheckMyRegionUseCase(userPrefs) }
}
