package ua.mptu.alertmap.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.mptu.alertmap.MainActivity
import ua.mptu.alertmap.R
import ua.mptu.alertmap.domain.usecase.AlertTransition
import ua.mptu.alertmap.domain.usecase.CheckMyRegionUseCase

/**
 * Сповіщення про тривогу зі звуком res/raw/raketa_alert.mp3.
 *
 * Звук прив'язаний до каналу; Android не дозволяє змінити звук існуючого каналу,
 * тому при зміні звуку треба змінити CHANNEL_ID (див. docs/known-limitations.md).
 */
class AlertNotifier(private val context: Context) {

    val soundUri: Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath(R.raw.raketa_alert.toString())
        .build()

    fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
            setSound(
                soundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun notifyAlert(event: CheckMyRegionUseCase.Event) {
        val (title, text) = when (event.transition) {
            AlertTransition.STARTED -> "🚨 Повітряна тривога!" to "${event.regionName}: негайно прямуйте до укриття."
            AlertTransition.ENDED -> "✅ Відбій тривоги" to "${event.regionName}: відбій повітряної тривоги."
        }
        show(title, text, if (event.transition == AlertTransition.STARTED) ID_STARTED else ID_ENDED)
    }

    fun showTest(regionName: String) =
        show("🔔 Тестове сповіщення", "$regionName: так звучатиме сповіщення про тривогу.", ID_TEST)

    private fun show(title: String, text: String, id: Int) {
        if (!canNotify()) return
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // дозвіл відкликано між перевіркою та показом — ігноруємо
        }
    }

    companion object {
        const val CHANNEL_ID = "air_alerts_raketa_v1"
        private const val ID_STARTED = 1001
        private const val ID_ENDED = 1002
        private const val ID_TEST = 1003
    }
}
