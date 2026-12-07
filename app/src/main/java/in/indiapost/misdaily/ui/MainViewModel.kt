package `in`.indiapost.misdaily.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import `in`.indiapost.misdaily.data.local.SyncLogEntity
import `in`.indiapost.misdaily.data.model.AppSettings
import `in`.indiapost.misdaily.data.model.MisReportType
import `in`.indiapost.misdaily.data.model.MisTablePayload
import `in`.indiapost.misdaily.data.model.PliPortalSnapshot
import `in`.indiapost.misdaily.data.model.ProductAcMode
import `in`.indiapost.misdaily.data.model.TdPortalSnapshot
import `in`.indiapost.misdaily.data.repository.MisRepository
import `in`.indiapost.misdaily.worker.SyncScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = MisRepository(application)

    val settings: StateFlow<AppSettings> = repo.settingsStore.settings
    val isSyncing: StateFlow<Boolean> = repo.isSyncing
    val availableRegions: StateFlow<List<String>> = repo.availableRegions

    val misReports: StateFlow<List<MisTablePayload>> = repo.allMisReports.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val tdSnapshot: StateFlow<TdPortalSnapshot?> = repo.tdSnapshot.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null
    )

    val pliSnapshot: StateFlow<PliPortalSnapshot?> = repo.pliSnapshot.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null
    )

    val syncLogs: StateFlow<List<SyncLogEntity>> = repo.syncLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    private val _selectedReport = MutableStateFlow(MisReportType.PRODUCT_WISE_AC)
    val selectedReport: StateFlow<MisReportType> = _selectedReport.asStateFlow()

    private val _selectedMode = MutableStateFlow(ProductAcMode.ACO)
    val selectedMode: StateFlow<ProductAcMode> = _selectedMode.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isExtractingPortals = MutableStateFlow(false)
    val isExtractingPortals: StateFlow<Boolean> = _isExtractingPortals.asStateFlow()

    init {
        // On first launch with empty DB, run an initial extraction automatically so user sees live data immediately
        viewModelScope.launch {
            repo.allMisReports.collect { list ->
                if (list.isEmpty() && !isSyncing.value) {
                    syncAllNow()
                }
                return@collect
            }
        }
    }

    fun selectReport(report: MisReportType) {
        _selectedReport.value = report
        refreshSelectedMisReport()
    }

    fun selectMode(mode: ProductAcMode) {
        _selectedMode.value = mode
        refreshSelectedMisReport()
    }

    fun updateCircle(circle: String) {
        repo.settingsStore.update { it.copy(selectedCircle = circle, selectedRegion = "Select Region") }
        refreshSelectedMisReport()
    }

    fun updateRegion(region: String) {
        repo.settingsStore.update { it.copy(selectedRegion = region) }
        refreshSelectedMisReport()
    }

    fun toggleAutoSync(enabled: Boolean) {
        repo.settingsStore.update { it.copy(autoSyncEnabled = enabled) }
        val ctx = getApplication<Application>()
        if (enabled) {
            val s = settings.value
            SyncScheduler.scheduleDaily(ctx, s.syncHourIst, s.syncMinuteIst)
            _statusBanner.value = "Daily auto-sync enabled (09:00 AM IST)"
        } else {
            SyncScheduler.cancelDaily(ctx)
            _statusBanner.value = "Daily auto-sync paused"
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        repo.settingsStore.update { it.copy(notificationsEnabled = enabled) }
    }

    fun updateGitHubFeedUrl(url: String) {
        repo.settingsStore.update { it.copy(githubFeedUrl = url.trim()) }
    }

    fun syncAllNow() {
        viewModelScope.launch {
            _statusBanner.value = "Extracting CEPT MIS & GitHub daily snapshot..."
            val summary = repo.runFullBackgroundSync("MANUAL")
            _statusBanner.value = if (summary.errors.isEmpty()) {
                "Synced ${summary.misReportsSynced} MIS reports" +
                    if (summary.feedSynced) " + TD/PLI feed" else ""
            } else {
                "Synced ${summary.misReportsSynced} MIS reports (${summary.errors.size} warnings)"
            }
        }
    }

    fun refreshSelectedMisReport() {
        val report = _selectedReport.value
        val mode = _selectedMode.value
        val current = settings.value
        viewModelScope.launch {
            _statusBanner.value = "Fetching ${report.title}..."
            repo.fetchSingleMisReport(report, current.selectedCircle, current.selectedRegion, mode)
                .onSuccess { payload ->
                    _statusBanner.value = "${payload.reportTitle}: ${payload.rows.size} rows (upto ${payload.dataUpdatedUpto})"
                }
                .onFailure { err ->
                    _statusBanner.value = "Fetch error: ${err.message}"
                }
        }
    }

    fun extractAppsScriptPortalsLive() {
        if (_isExtractingPortals.value) return
        viewModelScope.launch {
            _isExtractingPortals.value = true
            _statusBanner.value = "Running automated WebView extraction for TD & PLI/RPLI..."
            val (tdOk, pliOk) = repo.extractAppsScriptLive()
            _isExtractingPortals.value = false
            _statusBanner.value = "Live Apps Script extraction: TD=${if (tdOk) "OK" else "Pending"}, PLI=${if (pliOk) "OK" else "Pending"}"
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
