package `in`.indiapost.misdaily.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import `in`.indiapost.misdaily.data.local.SettingsStore

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val settings = SettingsStore(context).settings.value
            if (settings.autoSyncEnabled) {
                SyncScheduler.scheduleDaily(
                    context = context,
                    hourIst = settings.syncHourIst,
                    minuteIst = settings.syncMinuteIst
                )
            }
        }
    }
}
