package `in`.indiapost.misdaily.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Schedules daily unattended execution aligned to 09:00 AM IST (Asia/Kolkata).
 */
object SyncScheduler {
    private const val PERIODIC_WORK_NAME = "indiapost_daily_9am_sync"
    private const val IMMEDIATE_WORK_NAME = "indiapost_immediate_sync"

    fun computeInitialDelayMillis(
        hourIst: Int = 9,
        minuteIst: Int = 0,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
    ): Long {
        var nextRun = now.withHour(hourIst).withMinute(minuteIst).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }
        return Duration.between(now, nextRun).toMillis().coerceAtLeast(60_000L)
    }

    fun scheduleDaily(context: Context, hourIst: Int = 9, minuteIst: Int = 0) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val initialDelayMs = computeInitialDelayMillis(hourIst, minuteIst)

        val request = PeriodicWorkRequestBuilder<DailySyncWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setInputData(workDataOf(DailySyncWorker.KEY_TRIGGER_TYPE to "DAILY_AUTO"))
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelDaily(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    fun triggerImmediateSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DailySyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DailySyncWorker.KEY_TRIGGER_TYPE to "MANUAL"))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
