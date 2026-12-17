package ua.mptu.alertmap.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ua.mptu.alertmap.AlertMapApp
import java.util.concurrent.TimeUnit

/**
 * Фонова перевірка «мого регіону». Android обмежує періодичні задачі WorkManager
 * мінімумом 15 хв, тому у фоні сповіщення може запізнюватися (див. known-limitations.md).
 * Коли застосунок відкритий, перевірка йде кожні 30 с з MapViewModel.
 */
class AlertCheckWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val c = (applicationContext as AlertMapApp).container
        if (c.userPrefs.myRegionId.value == null) return Result.success()
        return c.getAlerts().fold(
            onSuccess = { overview ->
                c.checkMyRegion(overview)?.let { c.notifier.notifyAlert(it) }
                Result.success()
            },
            onFailure = { Result.retry() },
        )
    }

    companion object {
        private const val NAME = "alert_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlertCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
