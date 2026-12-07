package `in`.indiapost.misdaily.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import `in`.indiapost.misdaily.data.repository.MisRepository

/**
 * Unattended daily background worker that extracts updated India Post MIS reports
 * and refreshes TD/PLI daily snapshots automatically.
 */
class DailySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val triggerType = inputData.getString(KEY_TRIGGER_TYPE) ?: "DAILY_AUTO"
        val repo = MisRepository(applicationContext)
        val summary = repo.runFullBackgroundSync(triggerType)

        if (repo.settingsStore.settings.value.notificationsEnabled) {
            val statusMsg = buildString {
                append("Synced ${summary.misReportsSynced} CEPT MIS reports")
                if (summary.feedSynced) append(" + TD/PLI feed")
                if (summary.errors.isNotEmpty()) append(" (${summary.errors.size} warnings)")
            }
            NotificationHelper.showSyncCompleted(
                context = applicationContext,
                title = "IndiaPost Daily Data Updated",
                message = statusMsg
            )
        }

        return if (summary.misReportsSynced > 0 || summary.feedSynced) {
            Result.success()
        } else if (runAttemptCount < 3) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        const val KEY_TRIGGER_TYPE = "trigger_type"
    }
}
