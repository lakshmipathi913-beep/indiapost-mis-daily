package `in`.indiapost.misdaily.data.local

import android.content.Context
import `in`.indiapost.misdaily.data.model.AppSettings
import `in`.indiapost.misdaily.data.model.ReferenceSources
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("indiapost_mis_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        selectedCircle = prefs.getString(KEY_CIRCLE, "Andhra Pradesh Circle") ?: "Andhra Pradesh Circle",
        selectedRegion = prefs.getString(KEY_REGION, "Select Region") ?: "Select Region",
        autoSyncEnabled = prefs.getBoolean(KEY_AUTO_SYNC, true),
        syncHourIst = prefs.getInt(KEY_SYNC_HOUR, 9),
        syncMinuteIst = prefs.getInt(KEY_SYNC_MINUTE, 0),
        notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, true),
        githubFeedUrl = prefs.getString(KEY_GITHUB_URL, ReferenceSources.DEFAULT_GITHUB_FEED_URL)
            ?: ReferenceSources.DEFAULT_GITHUB_FEED_URL
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(KEY_CIRCLE, next.selectedCircle)
            .putString(KEY_REGION, next.selectedRegion)
            .putBoolean(KEY_AUTO_SYNC, next.autoSyncEnabled)
            .putInt(KEY_SYNC_HOUR, next.syncHourIst)
            .putInt(KEY_SYNC_MINUTE, next.syncMinuteIst)
            .putBoolean(KEY_NOTIFICATIONS, next.notificationsEnabled)
            .putString(KEY_GITHUB_URL, next.githubFeedUrl)
            .apply()
        _settings.value = next
    }

    companion object {
        private const val KEY_CIRCLE = "selected_circle"
        private const val KEY_REGION = "selected_region"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_SYNC_HOUR = "sync_hour_ist"
        private const val KEY_SYNC_MINUTE = "sync_minute_ist"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_GITHUB_URL = "github_feed_url"
    }
}
