package `in`.indiapost.misdaily

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.indiapost.misdaily.ui.MainViewModel
import `in`.indiapost.misdaily.ui.screens.AutomationSettingsScreen
import `in`.indiapost.misdaily.ui.screens.CeptMisScreen
import `in`.indiapost.misdaily.ui.screens.DashboardScreen
import `in`.indiapost.misdaily.ui.screens.PortalsScreen
import `in`.indiapost.misdaily.ui.theme.IndiaPostRed
import `in`.indiapost.misdaily.ui.theme.IndiaPostTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IndiaPostTheme {
                val vm: MainViewModel = viewModel()
                val settings by vm.settings.collectAsState()
                val isSyncing by vm.isSyncing.collectAsState()
                val isExtractingPortals by vm.isExtractingPortals.collectAsState()
                val misReports by vm.misReports.collectAsState()
                val availableRegions by vm.availableRegions.collectAsState()
                val selectedReport by vm.selectedReport.collectAsState()
                val selectedMode by vm.selectedMode.collectAsState()
                val tdSnapshot by vm.tdSnapshot.collectAsState()
                val pliSnapshot by vm.pliSnapshot.collectAsState()
                val syncLogs by vm.syncLogs.collectAsState()
                val statusBanner by vm.statusBanner.collectAsState()

                var tabIndex by remember { mutableIntStateOf(0) }
                val snackbarHostState = remember { SnackbarHostState() }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val permLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) {}
                    LaunchedEffect(Unit) {
                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                LaunchedEffect(statusBanner) {
                    statusBanner?.let {
                        snackbarHostState.showSnackbar(it)
                        vm.clearBanner()
                    }
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("IndiaPost MIS Daily") },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = IndiaPostRed,
                                titleContentColor = Color.White
                            )
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tabIndex == 0,
                                onClick = { tabIndex = 0 },
                                icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                                label = { Text("Overview") }
                            )
                            NavigationBarItem(
                                selected = tabIndex == 1,
                                onClick = { tabIndex = 1 },
                                icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                                label = { Text("CEPT MIS") }
                            )
                            NavigationBarItem(
                                selected = tabIndex == 2,
                                onClick = { tabIndex = 2 },
                                icon = { Icon(Icons.Default.Language, contentDescription = null) },
                                label = { Text("TD & PLI") }
                            )
                            NavigationBarItem(
                                selected = tabIndex == 3,
                                onClick = { tabIndex = 3 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                label = { Text("Auto") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        when (tabIndex) {
                            0 -> DashboardScreen(
                                settings = settings,
                                isSyncing = isSyncing,
                                isExtractingPortals = isExtractingPortals,
                                misReports = misReports,
                                tdSnapshot = tdSnapshot,
                                pliSnapshot = pliSnapshot,
                                syncLogs = syncLogs,
                                onSyncAll = vm::syncAllNow,
                                onExtractPortals = vm::extractAppsScriptPortalsLive,
                                onOpenMisTab = { tabIndex = 1 },
                                onOpenPortalsTab = { tabIndex = 2 }
                            )
                            1 -> CeptMisScreen(
                                settings = settings,
                                selectedReport = selectedReport,
                                selectedMode = selectedMode,
                                availableRegions = availableRegions,
                                cachedReports = misReports,
                                onSelectReport = vm::selectReport,
                                onSelectMode = vm::selectMode,
                                onSelectCircle = vm::updateCircle,
                                onSelectRegion = vm::updateRegion,
                                onRefresh = vm::refreshSelectedMisReport
                            )
                            2 -> PortalsScreen(
                                tdSnapshot = tdSnapshot,
                                pliSnapshot = pliSnapshot,
                                isExtracting = isExtractingPortals,
                                onExtractLive = vm::extractAppsScriptPortalsLive
                            )
                            else -> AutomationSettingsScreen(
                                settings = settings,
                                syncLogs = syncLogs,
                                onToggleAutoSync = vm::toggleAutoSync,
                                onToggleNotifications = vm::toggleNotifications,
                                onSaveFeedUrl = vm::updateGitHubFeedUrl
                            )
                        }
                    }
                }
            }
        }
    }
}
