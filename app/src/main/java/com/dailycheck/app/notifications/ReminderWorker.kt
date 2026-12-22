package com.dailycheck.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailycheck.app.R
import com.dailycheck.app.data.BackupCodec
import com.dailycheck.app.data.dailyCheckStore
import com.dailycheck.app.data.InitialData
import com.dailycheck.app.logic.DailyCheckLogic
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

private val reminderStateKey = stringPreferencesKey("app_state_json")

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val raw = applicationContext.dailyCheckStore.data.first()[reminderStateKey]
            val state = raw?.let { BackupCodec.importState(it).getOrNull() } ?: InitialData.create()
            if (!state.settings.enabled) return Result.success()

            val now = LocalDateTime.now()
            val pending = DailyCheckLogic.incompleteItems(state, now.toLocalDate())
            if (pending.isNotEmpty() && notificationsAllowed(applicationContext)) {
                createChannel(applicationContext)
                val urgent = pending.mapNotNull { item ->
                    DailyCheckLogic.expiryInfo(item, state.completions, now.toLocalDate())
                        ?.takeIf { it.daysLeft <= 3 }
                        ?.let { item.name to it.daysLeft }
                }
                val text = if (urgent.isNotEmpty()) {
                    val first = urgent.take(2).joinToString(", ") { (name, days) ->
                        val label = if (days >= 0) "D-$days" else "D+${-days}"
                        "$name $label"
                    }
                    "소멸 임박 재화 확인: $first · 남은 출석 ${pending.size}개"
                } else {
                    "오늘 남은 출석이 ${pending.size}개 있어요. 데일리체크에서 확인해 보세요."
                }
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (urgent.isNotEmpty()) "재화 소멸을 확인하세요" else "오늘 출석을 챙겨요")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun notificationsAllowed(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "매일 출석 리마인더", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "미완료 출석과 소멸 임박 재화를 알려줍니다."
                }
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "dailycheck_reminders"
        private const val NOTIFICATION_ID = 2001
    }
}

object ReminderScheduler {
    private const val UNIQUE_NAME = "dailycheck_daily_reminder"

    fun schedule(context: Context, hour: Int, minute: Int) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMillis().coerceAtLeast(0)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
    }
}
