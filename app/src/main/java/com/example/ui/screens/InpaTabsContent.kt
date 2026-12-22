package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.protocol.InpaActuatorTest
import com.example.protocol.InpaAnalogChannel
import com.example.protocol.InpaCatalog
import com.example.protocol.InpaDigitalBit
import com.example.protocol.InpaUifEntry
import com.example.protocol.Tool32Catalog
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.state.Tool32InpaUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily
import java.util.Locale
import kotlin.math.abs

@Composable
fun InpaScanTabContent(
    uiState: Tool32InpaUiState,
    isConnected: Boolean,
    isFlashActive: Boolean,
    onRunScan: () -> Unit,
    onRequestClearAll: () -> Unit
) {
    val status = BimmerTheme.status
    var expandedId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("INPA Functional Jobs (UIF + Fault Scan)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Queries all ${Tool32Catalog.modules.size} BMW control modules for VIN/ZB identification and stored DTC fault counts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunScan,
                            enabled = isConnected && !uiState.isScanning,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inpa_run_scan_button")
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Quick Scan")
                        }
                        OutlinedButton(
                            onClick = onRequestClearAll,
                            enabled = isConnected && !uiState.isScanning && !isFlashActive,
                            border = BorderStroke(1.dp, status.warn.copy(alpha = 0.6f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inpa_clear_all_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = status.warn, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear All", color = status.warn)
                        }
                    }
                    if (uiState.isScanning || uiState.scanProgressText.isNotBlank()) {
                        LinearProgressIndicator(
                            progress = { uiState.scanFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = uiState.scanProgressText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (uiState.uifEntries.isEmpty() && !uiState.isScanning) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("No INPA Scan Results Yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Tap Quick Scan to read UIF identification and fault counts across DME, EGS, DSC, FEM, KOMBI, and more.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.uifEntries, key = { it.module.id }) { entry ->
                InpaUifEntryCard(
                    entry = entry,
                    expanded = expandedId == entry.module.id,
                    onToggleExpand = {
                        expandedId = if (expandedId == entry.module.id) null else entry.module.id
                    }
                )
            }
        }
    }
}

@Composable
private fun InpaUifEntryCard(
    entry: InpaUifEntry,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val status = BimmerTheme.status
    val hasFaults = entry.faultCount > 0
    val isOk = entry.status == "OKAY"
    val badgeColor = when {
        !isOk -> status.critical
        hasFaults -> status.warn
        else -> status.ok
    }
    val badgeBg = when {
        !isOk -> status.criticalContainer
        hasFaults -> status.warnContainer
        else -> status.okContainer
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (hasFaults) status.warn.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${entry.module.id} • ${String.format("0x%02X", entry.module.address)} (${entry.module.sgbd})",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${entry.module.name} • ZB ${entry.zbNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    label = if (!isOk) entry.status else if (hasFaults) "${entry.faultCount} DTC" else "OK",
                    dotColor = badgeColor,
                    containerColor = badgeBg
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                KeyValueRow("VIN", entry.vin)
                KeyValueRow("Date", entry.date)
                KeyValueRow("Latency", "${entry.latencyMs} ms${if (entry.isSimulated) " (SIM)" else ""}")
                if (entry.faults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    entry.faults.forEach { dtc ->
                        Text(
                            text = "• 0x${dtc.codeHex}: ${dtc.description}",
                            style = MaterialTheme.typography.bodySmall,
                            color = status.warn
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InpaLiveTabContent(
    uiState: Tool32InpaUiState,
    isConnected: Boolean,
    onTogglePolling: () -> Unit
) {
    val status = BimmerTheme.status
    val snap = uiState.liveSnapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (uiState.isPollingLive) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("INPA Status (F5 Analog / Digital)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (snap.isSimulated && snap.timestampMs > 0L) "Live stream • SIM bench" else "DME 0x12 real-time channels",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (snap.isSimulated && snap.timestampMs > 0L) status.warn else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (uiState.isPollingLive) {
                        OutlinedButton(
                            onClick = onTogglePolling,
                            border = BorderStroke(1.dp, status.critical.copy(alpha = 0.6f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inpa_stop_live_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, tint = status.critical, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop", color = status.critical)
                        }
                    } else {
                        Button(
                            onClick = onTogglePolling,
                            enabled = isConnected,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inpa_start_live_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Poll")
                        }
                    }
                }
            }
        }

        if (snap.analogs.isNotEmpty()) {
            item {
                Text("Analog Values", style = MaterialTheme.typography.titleSmall)
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        snap.analogs.forEach { ch -> AnalogBarRow(ch) }
                    }
                }
            }
        }

        if (snap.roughRunningCyls.isNotEmpty()) {
            item {
                Text("Rough Running (Laufunruhe)", style = MaterialTheme.typography.titleSmall)
            }
            item {
                RoughRunningCard(values = snap.roughRunningCyls)
            }
        }

        if (snap.digitals.isNotEmpty()) {
            item {
                Text("Digital I/O Status", style = MaterialTheme.typography.titleSmall)
            }
            item {
                DigitalGridCard(bits = snap.digitals)
            }
        }
    }
}

@Composable
private fun AnalogBarRow(ch: InpaAnalogChannel) {
    val status = BimmerTheme.status
    val barColor = if (ch.isWarning) status.warn else MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(ch.label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "${String.format(Locale.US, if (ch.max <= 2.0) "%.2f" else "%.1f", ch.value)} ${ch.unit}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ch.fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun RoughRunningCard(values: List<Double>) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEachIndexed { idx, v ->
                val absNorm = (abs(v) / 1.5).toFloat().coerceIn(0f, 1f)
                val barColor = when {
                    abs(v) >= 1.0 -> status.critical
                    abs(v) >= 0.6 -> status.warn
                    else -> status.ok
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Cyl ${idx + 1}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier.width(46.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(absNorm.coerceAtLeast(0.04f))
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(barColor)
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%+.2f", v),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = barColor,
                        modifier = Modifier.width(48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DigitalGridCard(bits: List<InpaDigitalBit>) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            bits.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { bit ->
                        val activeColor = if (bit.isFaultStyle) status.critical else status.ok
                        val dotColor = if (bit.active) activeColor else MaterialTheme.colorScheme.outlineVariant
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, if (bit.active) activeColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = bit.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun InpaActuatorsTabContent(
    uiState: Tool32InpaUiState,
    isConnected: Boolean,
    isFlashActive: Boolean,
    onRequestActuator: (InpaActuatorTest) -> Unit
) {
    val status = BimmerTheme.status
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        uiState.lastActuatorStatus?.let { msg ->
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = status.okContainer,
                    border = BorderStroke(1.dp, status.ok.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = status.ok, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = status.ok)
                    }
                }
            }
        }

        items(InpaCatalog.actuatorTests, key = { it.id }) { test ->
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("inpa_actuator_${test.id}"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${test.moduleId} • ${test.name}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = test.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = { onRequestActuator(test) },
                        enabled = isConnected && !uiState.isBusy && !isFlashActive,
                        colors = ButtonDefaults.buttonColors(containerColor = status.warn),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Test")
                    }
                }
            }
        }
    }
}
