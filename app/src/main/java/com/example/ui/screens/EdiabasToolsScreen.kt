package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.protocol.ConnectionState
import com.example.protocol.EdiabasCatalog
import com.example.protocol.EdiabasCategory
import com.example.protocol.EdiabasDmeProfile
import com.example.protocol.EdiabasJob
import com.example.protocol.EdiabasJobResult
import com.example.protocol.HsfzCodec
import com.example.protocol.LiveSensorSnapshot
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SafetySimulationBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun EdiabasToolsScreen(
    connectionState: ConnectionState,
    selectedProfile: EdiabasDmeProfile,
    isJobRunning: Boolean,
    results: List<EdiabasJobResult>,
    liveSensors: LiveSensorSnapshot,
    isPollingSensors: Boolean,
    onNavigateBack: () -> Unit,
    onSelectProfile: (EdiabasDmeProfile) -> Unit,
    onRunJob: (EdiabasJob) -> Unit,
    onTogglePolling: () -> Unit,
    onClearResults: () -> Unit,
    onExitSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val status = BimmerTheme.status
    val isConnected = connectionState is ConnectionState.Connected
    val isSimulated = (connectionState as? ConnectionState.Connected)?.isSimulated == true

    var selectedCategory by remember { mutableStateOf<EdiabasCategory?>(null) }
    var pendingConfirmJob by remember { mutableStateOf<EdiabasJob?>(null) }

    val filteredJobs = remember(selectedCategory) {
        if (selectedCategory == null) EdiabasCatalog.jobs
        else EdiabasCatalog.jobs.filter { it.category == selectedCategory }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("ediabas_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DME EDIABAS Tools",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedProfile.sgbd}.prg • ${selectedProfile.engines}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    label = when {
                        !isConnected -> "OFFLINE"
                        isSimulated -> "SIM"
                        else -> "LIVE"
                    },
                    dotColor = when {
                        !isConnected -> MaterialTheme.colorScheme.onSurfaceVariant
                        isSimulated -> status.warn
                        else -> status.ok
                    },
                    containerColor = when {
                        !isConnected -> MaterialTheme.colorScheme.surfaceContainerHigh
                        isSimulated -> status.warnContainer
                        else -> status.okContainer
                    }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isSimulated) {
                    item {
                        SafetySimulationBanner(onExitSimulation = onExitSimulation)
                    }
                }

                // SGBD / .prg Profile Selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Target DME SGBD Profile (.prg)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EdiabasDmeProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = selectedProfile == profile,
                                    onClick = { onSelectProfile(profile) },
                                    label = {
                                        Text(
                                            text = profile.sgbd,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                // Live Measurements Block (STATUS_MESSWERTBLOCK)
                item {
                    LiveMeasurementsCard(
                        snapshot = liveSensors,
                        isPolling = isPollingSensors,
                        isConnected = isConnected,
                        onTogglePolling = onTogglePolling
                    )
                }

                // Structured Job Output Panel (most recent jobs)
                if (results.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Job Output (${results.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            TextButton(
                                onClick = onClearResults,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("clear_ediabas_results_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }

                    items(results.take(4), key = { "${it.jobName}_${it.timestampMs}" }) { res ->
                        EdiabasResultCard(result = res)
                    }
                }

                // Job Catalog Category Filter
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Tool32 / EDIABAS Jobs (0x12 DME)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All (${EdiabasCatalog.jobs.size})") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            EdiabasCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                // Executable Jobs
                items(filteredJobs, key = { it.jobName }) { job ->
                    EdiabasJobCard(
                        job = job,
                        enabled = isConnected && !isJobRunning,
                        onRun = {
                            if (job.isDestructive) {
                                pendingConfirmJob = job
                            } else {
                                onRunJob(job)
                            }
                        }
                    )
                }
            }
        }
    }

    pendingConfirmJob?.let { job ->
        AlertDialog(
            onDismissRequest = { pendingConfirmJob = null },
            icon = { Icon(Icons.Filled.WarningAmber, null, tint = status.warn) },
            title = { Text(job.jobName) },
            text = { Text(job.confirmationMessage ?: job.description) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmJob = null
                        onRunJob(job)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = status.warn),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_ediabas_job_button")
                ) {
                    Text("Execute Job")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirmJob = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LiveMeasurementsCard(
    snapshot: LiveSensorSnapshot,
    isPolling: Boolean,
    isConnected: Boolean,
    onTogglePolling: () -> Unit
) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isPolling) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Measurements",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (snapshot.isSimulated && snapshot.timestampMs > 0L) {
                            "STATUS_MESSWERTBLOCK • SIM"
                        } else {
                            "STATUS_MESSWERTBLOCK (UDS 0x22 F4xx)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (snapshot.isSimulated && snapshot.timestampMs > 0L) status.warn else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (isPolling) {
                    OutlinedButton(
                        onClick = onTogglePolling,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("stop_live_poll_button"),
                        border = BorderStroke(1.dp, status.critical.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.Stop, null, tint = status.critical, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop", color = status.critical)
                    }
                } else {
                    Button(
                        onClick = onTogglePolling,
                        enabled = isConnected,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("start_live_poll_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Poll")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniSensorTile(
                    label = "RPM",
                    value = snapshot.rpm?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "ECT (°C)",
                    value = snapshot.coolantTempC?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "IAT (°C)",
                    value = snapshot.intakeTempC?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniSensorTile(
                    label = "MAP (kPa)",
                    value = snapshot.boostKpa?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "Rail (bar)",
                    value = snapshot.railPressureKpa?.let { String.format(Locale.US, "%.1f", it / 100.0) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "KL30 (V)",
                    value = snapshot.batteryVoltageV?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniSensorTile(
                    label = "Throttle %",
                    value = snapshot.throttlePct?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "Load %",
                    value = snapshot.engineLoadPct?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MiniSensorTile(
                    label = "Timing (°)",
                    value = snapshot.ignitionDeg?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MiniSensorTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EdiabasJobCard(
    job: EdiabasJob,
    enabled: Boolean,
    onRun: () -> Unit
) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("ediabas_job_${job.jobName.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (job.isDestructive && enabled) status.warn.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.jobName,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (job.isDestructive) status.warn else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = job.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = job.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "UDS TX: ${HsfzCodec.toHexString(job.udsRequest, 12)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onRun,
                enabled = enabled,
                colors = if (job.isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = status.warn, contentColor = MaterialTheme.colorScheme.surface)
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("run_job_${job.jobName.lowercase()}")
            ) {
                Text("Run")
            }
        }
    }
}

@Composable
private fun EdiabasResultCard(result: EdiabasJobResult) {
    val status = BimmerTheme.status
    val accent = if (result.isError) status.critical else status.ok
    val bg = if (result.isError) status.criticalContainer else status.okContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.jobName,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    label = if (result.isSimulated) "${result.jobStatus} • SIM" else result.jobStatus,
                    dotColor = accent,
                    containerColor = bg
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            result.fields.forEach { (k, v) ->
                KeyValueRow(key = k, value = v)
            }
            KeyValueRow(key = "TX / RX", value = "${result.txHex} → ${result.rxHex}")
            KeyValueRow(key = "Latency", value = "${result.latencyMs} ms")
        }
    }
}
