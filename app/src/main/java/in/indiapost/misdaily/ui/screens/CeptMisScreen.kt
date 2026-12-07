package `in`.indiapost.misdaily.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.indiapost.misdaily.data.model.AppSettings
import `in`.indiapost.misdaily.data.model.IndiaPostCircles
import `in`.indiapost.misdaily.data.model.MisReportType
import `in`.indiapost.misdaily.data.model.MisTablePayload
import `in`.indiapost.misdaily.data.model.ProductAcMode
import `in`.indiapost.misdaily.ui.theme.IndiaPostCream
import `in`.indiapost.misdaily.ui.theme.IndiaPostRed

@Composable
fun CeptMisScreen(
    settings: AppSettings,
    selectedReport: MisReportType,
    selectedMode: ProductAcMode,
    availableRegions: List<String>,
    cachedReports: List<MisTablePayload>,
    onSelectReport: (MisReportType) -> Unit,
    onSelectMode: (ProductAcMode) -> Unit,
    onSelectCircle: (String) -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val activePayload = cachedReports.firstOrNull {
        it.reportId == selectedReport.id && it.circle == settings.selectedCircle
    } ?: cachedReports.firstOrNull { it.reportId == selectedReport.id }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DropdownPicker(
                label = "Report",
                current = selectedReport.title,
                options = MisReportType.entries.map { it.title },
                modifier = Modifier.weight(1f),
                onSelected = { title ->
                    MisReportType.entries.firstOrNull { it.title == title }?.let(onSelectReport)
                }
            )
            DropdownPicker(
                label = "Circle",
                current = settings.selectedCircle,
                options = IndiaPostCircles.allCircles.drop(1),
                modifier = Modifier.weight(1f),
                onSelected = onSelectCircle
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (availableRegions.size > 1) {
                DropdownPicker(
                    label = "Region",
                    current = settings.selectedRegion,
                    options = availableRegions,
                    modifier = Modifier.weight(1f),
                    onSelected = onSelectRegion
                )
            }
            Button(onClick = onRefresh) {
                Text("Fetch Live")
            }
        }

        if (selectedReport.hasModeRadio) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProductAcMode.entries.forEach { mode ->
                    FilterChip(
                        selected = mode == selectedMode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.label, maxLines = 1) }
                    )
                }
            }
        }

        if (activePayload == null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    "No cached rows for ${selectedReport.title}. Tap 'Fetch Live' to extract from mis.cept.gov.in.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            Text(
                text = "${activePayload.reportHeader.ifBlank { activePayload.reportTitle }} • Updated: ${activePayload.dataUpdatedUpto.ifBlank { "latest" }}",
                style = MaterialTheme.typography.labelMedium,
                color = IndiaPostRed,
                fontWeight = FontWeight.SemiBold
            )

            val hScroll = rememberScrollState()
            val colWidth = 110.dp
            val nameColWidth = 190.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll)
            ) {
                if (activePayload.headers.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .background(IndiaPostRed)
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            activePayload.headers.forEachIndexed { idx, header ->
                                Text(
                                    text = header,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(if (idx == 0) nameColWidth else colWidth),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                itemsIndexed(activePayload.rows) { rowIdx, row ->
                    val bg = if (rowIdx % 2 == 0) Color.White else IndiaPostCream
                    Row(
                        modifier = Modifier
                            .background(bg)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        row.forEachIndexed { idx, cell ->
                            Text(
                                text = cell.ifBlank { "0" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (idx == 0) FontWeight.Medium else FontWeight.Normal,
                                modifier = Modifier.width(if (idx == 0) nameColWidth else colWidth),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DropdownPicker(
    label: String,
    current: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "$label: $current",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    }
                )
            }
        }
    }
}
