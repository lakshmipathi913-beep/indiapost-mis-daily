package `in`.indiapost.misdaily.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.indiapost.misdaily.data.local.SyncLogEntity
import `in`.indiapost.misdaily.data.model.AppSettings
import `in`.indiapost.misdaily.ui.theme.IndiaPostRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutomationSettingsScreen(
    settings: AppSettings,
    syncLogs: List<SyncLogEntity>,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onSaveFeedUrl: (String) -> Unit
) {
    var feedUrlDraft by remember(settings.githubFeedUrl) { mutableStateOf(settings.githubFeedUrl) }
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Unattended Daily Automation", fontWeight = FontWeight.Bold, color = IndiaPostRed)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily WorkManager Sync (09:00 AM IST)", fontWeight = FontWeight.Medium)
                            Text(
                                "Automatically extracts CEPT MIS & GitHub feed every 24h without intervention.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B)
                            )
                        }
                        Switch(checked = settings.autoSyncEnabled, onCheckedChange = onToggleAutoSync)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Summary Notification", fontWeight = FontWeight.Medium)
                            Text(
                                "Notify when daily extraction completes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B)
                            )
                        }
                        Switch(checked = settings.notificationsEnabled, onCheckedChange = onToggleNotifications)
                    }

                    OutlinedTextField(
                        value = feedUrlDraft,
                        onValueChange = { feedUrlDraft = it },
                        label = { Text("GitHub Daily JSON Feed URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { onSaveFeedUrl(feedUrlDraft) }) {
                        Text("Save Feed URL")
                    }
                }
            }
        }

        item {
            Text(
                "Extraction Audit Log (${syncLogs.size})",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
        }

        items(syncLogs) { log ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = log.sourceName,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (log.success) "OK (${log.recordsCount})" else "WARN",
                            color = if (log.success) Color(0xFF15803D) else IndiaPostRed,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        text = "${fmt.format(Date(log.timestampEpochMs))} • ${log.triggerType} • ${log.message}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }
            }
        }
    }
}
