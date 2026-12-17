package ua.mptu.alertmap.data.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.data.remote.AlertsApi
import ua.mptu.alertmap.data.remote.RiskRequestDto
import ua.mptu.alertmap.data.remote.toDomain
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.repository.AlertsRepository
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** Реальна реалізація: FastAPI backend через Retrofit. */
class RemoteAlertsRepository(
    private val api: AlertsApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val modelVersion: String = "v2",
) : AlertsRepository {

    override suspend fun getAlerts(): Result<AlertsOverview> = safeCall { api.alerts().toDomain() }

    override suspend fun assessRisk(regionId: String): Result<RiskAssessment> =
        safeCall { api.risk(RiskRequestDto(regionId, modelVersion)).toDomain() }

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> = withContext(io) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(mapError(e))
        }
    }
}

/** Перетворення технічних винятків на категорії AppError. */
fun mapError(e: Throwable): AppError = when (e) {
    is AppError -> e
    is HttpException -> when (e.code()) {
        404 -> AppError.NotFound()
        422 -> AppError.Validation()
        503 -> AppError.SourceUnavailable()
        else -> AppError.Server(e.code())
    }
    is SerializationException, is IllegalArgumentException -> AppError.InvalidResponse()
    is IOException -> AppError.Network()
    else -> AppError.Unknown()
}
