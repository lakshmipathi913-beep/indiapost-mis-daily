package `in`.indiapost.misdaily.data.repository

import android.content.Context
import `in`.indiapost.misdaily.data.local.AppDatabase
import `in`.indiapost.misdaily.data.local.MisReportSnapshotEntity
import `in`.indiapost.misdaily.data.local.PortalSnapshotEntity
import `in`.indiapost.misdaily.data.local.SettingsStore
import `in`.indiapost.misdaily.data.local.SyncLogEntity
import `in`.indiapost.misdaily.data.model.MisReportType
import `in`.indiapost.misdaily.data.model.MisTablePayload
import `in`.indiapost.misdaily.data.model.PliPortalSnapshot
import `in`.indiapost.misdaily.data.model.ProductAcMode
import `in`.indiapost.misdaily.data.model.TdPortalSnapshot
import `in`.indiapost.misdaily.data.remote.AppsScriptWebExtractor
import `in`.indiapost.misdaily.data.remote.CeptMisScraper
import `in`.indiapost.misdaily.data.remote.GitHubFeedClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class MisRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    val settingsStore: SettingsStore = SettingsStore(context),
    private val scraper: CeptMisScraper = CeptMisScraper(),
    private val gitHubFeedClient: GitHubFeedClient = GitHubFeedClient(),
    private val appsScriptExtractor: AppsScriptWebExtractor = AppsScriptWebExtractor(context)
) {
    private val dao = db.misDao()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _availableRegions = MutableStateFlow<List<String>>(emptyList())
    val availableRegions: StateFlow<List<String>> = _availableRegions.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val allMisReports: Flow<List<MisTablePayload>> = dao.observeAllMisReports().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                json.decodeFromString(MisTablePayload.serializer(), entity.payloadJson)
            }.getOrNull()
        }
    }

    val tdSnapshot: Flow<TdPortalSnapshot?> = dao.observePortalSnapshot(PORTAL_TD).map { entity ->
        entity?.let {
            runCatching { json.decodeFromString(TdPortalSnapshot.serializer(), it.payloadJson) }.getOrNull()
        }
    }

    val pliSnapshot: Flow<PliPortalSnapshot?> = dao.observePortalSnapshot(PORTAL_PLI).map { entity ->
        entity?.let {
            runCatching { json.decodeFromString(PliPortalSnapshot.serializer(), it.payloadJson) }.getOrNull()
        }
    }

    val syncLogs: Flow<List<SyncLogEntity>> = dao.observeRecentSyncLogs()

    data class SyncSummary(
        val misReportsSynced: Int,
        val feedSynced: Boolean,
        val errors: List<String>
    )

    suspend fun runFullBackgroundSync(triggerType: String): SyncSummary {
        _isSyncing.value = true
        val errors = mutableListOf<String>()
        var misCount = 0
        var feedOk = false

        try {
            val settings = settingsStore.settings.value

            // 1. Scrape core India Post CEPT MIS CBS reports directly
            for (report in MisReportType.defaultDailyReports) {
                val result = runCatching {
                    scraper.fetchReport(
                        reportType = report,
                        circle = settings.selectedCircle,
                        region = settings.selectedRegion,
                        mode = ProductAcMode.ACO
                    )
                }
                result.onSuccess { res ->
                    if (res.availableRegions.isNotEmpty()) {
                        _availableRegions.value = res.availableRegions
                    }
                    persistMisPayload(res.payload)
                    misCount++
                    dao.insertSyncLog(
                        SyncLogEntity(
                            timestampEpochMs = System.currentTimeMillis(),
                            triggerType = triggerType,
                            sourceName = "CEPT MIS: ${report.title}",
                            success = true,
                            recordsCount = res.payload.rows.size,
                            message = "Updated upto ${res.payload.dataUpdatedUpto.ifBlank { "latest" }}"
                        )
                    )
                }.onFailure { err ->
                    val msg = err.message ?: "Unknown error"
                    errors.add("${report.title}: $msg")
                    dao.insertSyncLog(
                        SyncLogEntity(
                            timestampEpochMs = System.currentTimeMillis(),
                            triggerType = triggerType,
                            sourceName = "CEPT MIS: ${report.title}",
                            success = false,
                            recordsCount = 0,
                            message = msg
                        )
                    )
                }
            }

            // 2. Pull GitHub Daily Feed (includes Playwright-extracted TD Incentive + PLI/RPLI + backup MIS)
            runCatching {
                gitHubFeedClient.fetchFeed(settings.githubFeedUrl)
            }.onSuccess { bundle ->
                if (bundle != null) {
                    feedOk = true
                    bundle.tdIncentive?.let { persistTdSnapshot(it) }
                    bundle.pliRpli?.let { persistPliSnapshot(it) }
                    if (misCount == 0) {
                        bundle.misReports.forEach { persistMisPayload(it) }
                    }
                    dao.insertSyncLog(
                        SyncLogEntity(
                            timestampEpochMs = System.currentTimeMillis(),
                            triggerType = triggerType,
                            sourceName = "GitHub Daily Feed",
                            success = true,
                            recordsCount = bundle.misReports.size +
                                (bundle.tdIncentive?.topBos?.size ?: 0) +
                                (bundle.pliRpli?.topBos?.size ?: 0),
                            message = "Snapshot ${bundle.generatedAtIso.take(19)}"
                        )
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "Feed unavailable"
                errors.add("GitHub Feed: $msg")
                dao.insertSyncLog(
                    SyncLogEntity(
                        timestampEpochMs = System.currentTimeMillis(),
                        triggerType = triggerType,
                        sourceName = "GitHub Daily Feed",
                        success = false,
                        recordsCount = 0,
                        message = msg
                    )
                )
            }

            return SyncSummary(misReportsSynced = misCount, feedSynced = feedOk, errors = errors)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun fetchSingleMisReport(
        reportType: MisReportType,
        circle: String,
        region: String,
        mode: ProductAcMode
    ): Result<MisTablePayload> = runCatching {
        val res = scraper.fetchReport(
            reportType = reportType,
            circle = circle,
            region = region,
            mode = mode
        )
        if (res.availableRegions.isNotEmpty()) {
            _availableRegions.value = res.availableRegions
        }
        persistMisPayload(res.payload)
        dao.insertSyncLog(
            SyncLogEntity(
                timestampEpochMs = System.currentTimeMillis(),
                triggerType = "MANUAL",
                sourceName = "CEPT MIS: ${reportType.title}",
                success = true,
                recordsCount = res.payload.rows.size,
                message = "$circle / $region ($mode)"
            )
        )
        res.payload
    }

    suspend fun extractAppsScriptLive(): Pair<Boolean, Boolean> {
        val td = appsScriptExtractor.extractTdPortal()
        if (td != null) {
            persistTdSnapshot(td)
            dao.insertSyncLog(
                SyncLogEntity(
                    timestampEpochMs = System.currentTimeMillis(),
                    triggerType = "WEBVIEW_EXTRACT",
                    sourceName = "TD Incentive Portal",
                    success = true,
                    recordsCount = td.topBos.size,
                    message = td.statusText.ifBlank { "Extracted live via WebView" }
                )
            )
        }

        val pli = appsScriptExtractor.extractPliPortal()
        if (pli != null) {
            persistPliSnapshot(pli)
            dao.insertSyncLog(
                SyncLogEntity(
                    timestampEpochMs = System.currentTimeMillis(),
                    triggerType = "WEBVIEW_EXTRACT",
                    sourceName = "PLI/RPLI Portal",
                    success = true,
                    recordsCount = pli.topBos.size,
                    message = pli.metaStatus.ifBlank { "Extracted live via WebView" }
                )
            )
        }
        return (td != null) to (pli != null)
    }

    private suspend fun persistMisPayload(payload: MisTablePayload) {
        val key = "${payload.reportId}|${payload.circle}|${payload.region}|${payload.mode}"
        dao.upsertMisReport(
            MisReportSnapshotEntity(
                cacheKey = key,
                reportId = payload.reportId,
                reportTitle = payload.reportTitle,
                circle = payload.circle,
                region = payload.region,
                mode = payload.mode,
                dataUpdatedUpto = payload.dataUpdatedUpto,
                reportHeader = payload.reportHeader,
                payloadJson = json.encodeToString(MisTablePayload.serializer(), payload),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun persistTdSnapshot(snapshot: TdPortalSnapshot) {
        dao.upsertPortalSnapshot(
            PortalSnapshotEntity(
                portalKey = PORTAL_TD,
                payloadJson = json.encodeToString(TdPortalSnapshot.serializer(), snapshot),
                summaryText = snapshot.statusText.ifBlank { snapshot.monthLabel },
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun persistPliSnapshot(snapshot: PliPortalSnapshot) {
        dao.upsertPortalSnapshot(
            PortalSnapshotEntity(
                portalKey = PORTAL_PLI,
                payloadJson = json.encodeToString(PliPortalSnapshot.serializer(), snapshot),
                summaryText = snapshot.metaStatus.ifBlank { snapshot.availableRange },
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    companion object {
        const val PORTAL_TD = "TD_INCENTIVE"
        const val PORTAL_PLI = "PLI_RPLI"
    }
}
