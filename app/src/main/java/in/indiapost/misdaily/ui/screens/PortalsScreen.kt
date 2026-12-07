package `in`.indiapost.misdaily.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.indiapost.misdaily.data.model.PliPortalSnapshot
import `in`.indiapost.misdaily.data.model.ReferenceSources
import `in`.indiapost.misdaily.data.model.TdPortalSnapshot
import `in`.indiapost.misdaily.data.remote.TdIncentiveCalculator
import `in`.indiapost.misdaily.ui.theme.IndiaPostRed

@Composable
fun PortalsScreen(
    tdSnapshot: TdPortalSnapshot?,
    pliSnapshot: PliPortalSnapshot?,
    isExtracting: Boolean,
    onExtractLive: () -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) }
    var webViewUrl by remember { mutableStateOf<String?>(null) }

    if (webViewUrl != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Live Reference Portal", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { webViewUrl = null }) {
                    Text("Close Portal")
                }
            }
            PortalWebView(url = webViewUrl!!, modifier = Modifier.fillMaxSize())
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = activeSubTab == 0,
                onClick = { activeSubTab = 0 },
                label = { Text("TD Incentive") }
            )
            FilterChip(
                selected = activeSubTab == 1,
                onClick = { activeSubTab = 1 },
                label = { Text("PLI / RPLI") }
            )
            Spacer(Modifier.weight(1f))
            Button(onClick = onExtractLive, enabled = !isExtracting) {
                Text(if (isExtracting) "Syncing..." else "Refresh Live")
            }
        }

        if (activeSubTab == 0) {
            TdPortalContent(
                snapshot = tdSnapshot,
                onOpenWeb = { webViewUrl = ReferenceSources.TD_INCENTIVE_EXEC }
            )
        } else {
            PliPortalContent(
                snapshot = pliSnapshot,
                onOpenWeb = { webViewUrl = ReferenceSources.PLI_RPLI_EXEC }
            )
        }
    }
}

@Composable
private fun TdPortalContent(
    snapshot: TdPortalSnapshot?,
    onOpenWeb: () -> Unit
) {
    var td1Input by remember { mutableStateOf("0") }
    var td2Input by remember { mutableStateOf("0") }
    var td3Input by remember { mutableStateOf("0") }
    var td5Input by remember { mutableStateOf("0") }

    val calc = TdIncentiveCalculator.calculate(
        td1Deposit = td1Input.toDoubleOrNull() ?: 0.0,
        td2Deposit = td2Input.toDoubleOrNull() ?: 0.0,
        td3Deposit = td3Input.toDoubleOrNull() ?: 0.0,
        td5Deposit = td5Input.toDoubleOrNull() ?: 0.0
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TD Commission Top B.Os", fontWeight = FontWeight.Bold, color = IndiaPostRed)
                    if (snapshot != null && snapshot.topBos.isNotEmpty()) {
                        if (snapshot.statusText.isNotBlank()) {
                            Text(snapshot.statusText, style = MaterialTheme.typography.bodySmall)
                        }
                        snapshot.topBos.forEach { bo ->
                            Text(
                                "${bo.rank}. ${bo.boName}" +
                                    (if (bo.soName.isNotBlank()) " (${bo.soName})" else "") +
                                    (if (bo.incentiveAmount > 0) " — ₹${"%.2f".format(bo.incentiveAmount)}" else ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        Text(
                            "Tap 'Refresh Live' to extract Top B.Os directly from the TD Incentive Apps Script portal.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onOpenWeb) {
                        Text("Open Full TD Bill Generator")
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline BPM TD Incentive Calculator", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = td1Input,
                            onValueChange = { td1Input = it },
                            label = { Text("TD1 (0.5%) ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = td2Input,
                            onValueChange = { td2Input = it },
                            label = { Text("TD2 (1.0%) ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = td3Input,
                            onValueChange = { td3Input = it },
                            label = { Text("TD3 (1.0%) ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = td5Input,
                            onValueChange = { td5Input = it },
                            label = { Text("TD5 (2.0%) ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Gross Incentive: ₹${"%.2f".format(calc.grossIncentive)} | Net Payable: ₹${"%.2f".format(calc.netPayable)}",
                        fontWeight = FontWeight.Bold,
                        color = IndiaPostRed
                    )
                }
            }
        }
    }
}

@Composable
private fun PliPortalContent(
    snapshot: PliPortalSnapshot?,
    onOpenWeb: () -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("BO-Wise PLI / RPLI Premium Summary", fontWeight = FontWeight.Bold, color = IndiaPostRed)
                    if (snapshot != null) {
                        if (snapshot.availableRange.isNotBlank()) Text(snapshot.availableRange, style = MaterialTheme.typography.bodySmall)
                        if (snapshot.metaStatus.isNotBlank()) Text(snapshot.metaStatus, style = MaterialTheme.typography.bodySmall)
                        if (snapshot.dueHeadline.isNotBlank()) {
                            Text("Due Alert: ${snapshot.dueHeadline}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        }
                        if (snapshot.soList.isNotEmpty()) {
                            Text("Sub Offices (${snapshot.soList.size}): ${snapshot.soList.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(
                            "Tap 'Refresh Live' to extract PLI/RPLI data directly from the Apps Script portal.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onOpenWeb) {
                        Text("Open Full PLI / RPLI Viewer")
                    }
                }
            }
        }

        if (snapshot != null && snapshot.topBos.isNotEmpty()) {
            items(snapshot.topBos) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text(
                        text = entry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PortalWebView(url: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        }
    )
}
