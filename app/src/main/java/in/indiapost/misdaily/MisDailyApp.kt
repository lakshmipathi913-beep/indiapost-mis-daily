package `in`.indiapost.misdaily

import android.app.Application
import `in`.indiapost.misdaily.data.local.SettingsStore
import `in`.indiapost.misdaily.worker.NotificationHelper
import `in`.indiapost.misdaily.worker.SyncScheduler

class MisDailyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(this)
        val settings = SettingsStore(this).settings.value
        if (settings.autoSyncEnabled) {
            SyncScheduler.scheduleDaily(
                context = this,
                hourIst = settings.syncHourIst,
                minuteIst = settings.syncMinuteIst
            )
        }
    }
}
