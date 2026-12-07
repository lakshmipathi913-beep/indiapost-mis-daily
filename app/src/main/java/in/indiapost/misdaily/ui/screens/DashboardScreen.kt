package `in`.indiapost.misdaily.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.indiapost.misdaily.data.local.SyncLogEntity
import `in`.indiapost.misdaily.data.model.AppSettings
import `in`.indiapost.misdaily.data.model.MisTablePayload
import `in`.indiapost.misdaily.data.model.PliPortalSnapshot
import `in`.indiapost.misdaily.data.model.TdPortalSnapshot
import `in`.indiapost.misdaily.ui.theme.IndiaPostCream
import `in`.indiapost.misdaily.ui.theme.IndiaPostGold
import `in`.indiapost.misdaily.ui.theme.IndiaPostRed
import `in`.indiapost.misdaily.worker.SyncScheduler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    settings: AppSettings,
    isSyncing: Boolean,
    isExtractingPortals: Boolean,
    misReports: List<MisTablePayload>,
    tdSnapshot: TdPortalSnapshot?,
    pliSnapshot: PliPortalSnapshot?,
    syncLogs: List<SyncLogEntity>,
    onSyncAll: () -> Unit,
    onExtractPortals: () -> Unit,
    onOpenMisTab: () -> Unit,
    onOpenPortalsTab: () -> Unit
) {
    val nextHours = SyncScheduler.computeInitialDelayMillis(
        settings.syncHourIst,
        settings.syncMinuteIst
    ) / 3_600_000.0

    val lastSuccess = syncLogs.firstOrNull { it.success }
    val timeFormatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = IndiaPostRed),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = IndiaPostGold)
                        Text(
                            text = if (settings.autoSyncEnabled) {
                                "Daily Auto-Sync Active • 09:00 AM IST"
                            } else {
                                "Daily Auto-Sync Paused"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Circle: ${settings.selectedCircle} • Next run in ~${"%.1f".format(nextHours)}h",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (lastSuccess != null) {
                        Text(
                            text = "Last sync: ${timeFormatter.format(Date(lastSuccess.timestampEpochMs))} (${lastSuccess.sourceName})",
                            color = IndiaPostGold,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncAll,
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IndiaPostGold,
                                contentColor = Color(0xFF231900)
                            )
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.height(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Autorenew, contentDescription = null)
                            }
                            Spacer(Modifier.padding(start = 6.dp))
                            Text("Sync All Now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onExtractPortals,
                            enabled = !isExtractingPortals,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text(if (isExtractingPortals) "Extracting..." else "Live TD/PLI")
                        }
                    }
                }
            }
        }

        item {
            val primaryMis = misReports.firstOrNull { it.reportId == "product_wise_ac" } ?: misReports.firstOrNull()
            SummarySourceCard(
                title = "1. India Post CEPT MIS (${settings.selectedCircle})",
                badge = primaryMis?.dataUpdatedUpto?.let { "Updated upto $it" } ?: "Ready to sync",
                lines = if (primaryMis != null) {
                    listOf(
                        "${misReports.size} CBS reports cached offline",
                        "${primaryMis.reportTitle}: ${primaryMis.rows.size} rows",
                        primaryMis.rows.take(3).joinToString(" • ") { row ->
                            val name = row.firstOrNull().orEmpty()
                            val total = row.drop(1).sumOf { it.toIntOrNull() ?: 0 }
                            "$name ($total)"
                        }
                    )
                } else {
                    listOf("Tap 'Sync All Now' to fetch live CBS reports from mis.cept.gov.in")
                },
                actionLabel = "View MIS Tables",
                onAction = onOpenMisTab
            )
        }

        item {
            SummarySourceCard(
                title = "2. POSB TD Incentive (TD1/TD2/TD3/TD5)",
                badge = tdSnapshot?.monthLabel?.ifBlank { "Apps Script Portal" } ?: "Apps Script Portal",
                lines = if (tdSnapshot != null) {
                    listOfNotNull(
                        tdSnapshot.statusText.takeIf { it.isNotBlank() },
                        tdSnapshot.topBos.take(3).joinToString(" | ") {
                            "${it.boName} ${if (it.incentiveAmount > 0) "₹${it.incentiveAmount}" else ""}".trim()
                        }.takeIf { it.isNotBlank() }
                    ).ifEmpty { listOf("TD portal snapshot cached.") }
                } else {
                    listOf("Includes offline BPM Incentive Calculator (0.5% / 1% / 2%) & live Top BOs extractor.")
                },
                actionLabel = "Open TD & Calculator",
                onAction = onOpenPortalsTab
            )
        }

        item {
            SummarySourceCard(
                title = "3. BO-Wise PLI / RPLI Premium Viewer",
                badge = pliSnapshot?.availableRange?.ifBlank { "Apps Script Portal" } ?: "Apps Script Portal",
                lines = if (pliSnapshot != null) {
                    listOfNotNull(
                        pliSnapshot.metaStatus.takeIf { it.isNotBlank() },
                        pliSnapshot.dueHeadline.takeIf { it.isNotBlank() },
                        pliSnapshot.topBos.take(2).joinToString(" | ").takeIf { it.isNotBlank() }
                    ).ifEmpty { listOf("PLI/RPLI snapshot cached.") }
                } else {
                    listOf("Tracks Initial vs Renewal premiums, Due Policies & NIL BO monitoring.")
                },
                actionLabel = "Open PLI / RPLI",
                onAction = onOpenPortalsTab
            )
        }
    }
}

@Composable
private fun SummarySourceCard(
    title: String,
    badge: String,
    lines: List<String>,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = IndiaPostRed,
                modifier = Modifier
                    .background(IndiaPostCream, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            lines.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
