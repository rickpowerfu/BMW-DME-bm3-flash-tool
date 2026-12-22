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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import com.example.protocol.HsfzCodec
import com.example.protocol.InpaActuatorTest
import com.example.protocol.Tool32Catalog
import com.example.protocol.Tool32Category
import com.example.protocol.Tool32EcuModule
import com.example.protocol.Tool32JobDef
import com.example.protocol.Tool32Result
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SafetySimulationBanner
import com.example.ui.components.StatusPill
import com.example.ui.state.Tool32InpaTab
import com.example.ui.state.Tool32InpaUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily

@Composable
fun Tool32InpaScreen(
    uiState: Tool32InpaUiState,
    connectionState: ConnectionState,
    isFlashActive: Boolean,
    onNavigateBack: () -> Unit,
    onSelectTab: (Tool32InpaTab) -> Unit,
    onSelectModule: (Tool32EcuModule) -> Unit,
    onSelectCategory: (Tool32Category?) -> Unit,
    onUpdateSearch: (String) -> Unit,
    onUpdateArgument: (String) -> Unit,
    onUpdateCommandLine: (String) -> Unit,
    onRunJob: (Tool32JobDef, String?) -> Unit,
    onRunCommandLine: () -> Unit,
    onRunQuickBatch: () -> Unit,
    onClearResults: () -> Unit,
    onRunInpaScan: () -> Unit,
    onClearAllFaults: () -> Unit,
    onToggleLivePolling: () -> Unit,
    onRunActuator: (InpaActuatorTest) -> Unit,
    onEnableSimulation: () -> Unit,
    onExitSimulation: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val status = BimmerTheme.status
    val isConnected = connectionState is ConnectionState.Connected
    val isSimulated = (connectionState as? ConnectionState.Connected)?.isSimulated == true

    var pendingJob by remember { mutableStateOf<Pair<Tool32JobDef, String?>?>(null) }
    var pendingActuator by remember { mutableStateOf<InpaActuatorTest?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("tool32_inpa_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tool32 & INPA Suite",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.selectedModule.sgbd}.prg • ${String.format("0x%02X", uiState.selectedModule.address)} ${uiState.selectedModule.id}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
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

            Spacer(modifier = Modifier.height(6.dp))

            PrimaryTabRow(selectedTabIndex = uiState.activeTab.ordinal) {
                Tool32InpaTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("tool32_tab_${tab.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isSimulated) {
                SafetySimulationBanner(onExitSimulation = onExitSimulation)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (isFlashActive) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = status.criticalContainer,
                    border = BorderStroke(1.dp, status.critical.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = status.critical, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Flash Safety Lock: destructive jobs, clears, and actuators are disabled during active ECU transfer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = status.critical
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (!isConnected) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Offline — browse jobs or start dry-run mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onEnableSimulation,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("tool32_enable_sim_button")
                        ) {
                            Text("Sim Mode")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            uiState.errorMessage?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = status.criticalContainer,
                    border = BorderStroke(1.dp, status.critical.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = status.critical,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearError) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = status.critical)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            when (uiState.activeTab) {
                Tool32InpaTab.TOOL32 -> Tool32TabContent(
                    uiState = uiState,
                    isConnected = isConnected,
                    isFlashActive = isFlashActive,
                    onSelectModule = onSelectModule,
                    onSelectCategory = onSelectCategory,
                    onUpdateSearch = onUpdateSearch,
                    onUpdateArgument = onUpdateArgument,
                    onUpdateCommandLine = onUpdateCommandLine,
                    onRunJob = { job, arg ->
                        if (job.isDestructive) pendingJob = job to arg else onRunJob(job, arg)
                    },
                    onRunCommandLine = onRunCommandLine,
                    onRunQuickBatch = onRunQuickBatch,
                    onClearResults = onClearResults
                )
                Tool32InpaTab.INPA_SCAN -> InpaScanTabContent(
                    uiState = uiState,
                    isConnected = isConnected,
                    isFlashActive = isFlashActive,
                    onRunScan = onRunInpaScan,
                    onRequestClearAll = { showClearAllConfirm = true }
                )
                Tool32InpaTab.INPA_LIVE -> InpaLiveTabContent(
                    uiState = uiState,
                    isConnected = isConnected,
                    onTogglePolling = onToggleLivePolling
                )
                Tool32InpaTab.ACTUATORS -> InpaActuatorsTabContent(
                    uiState = uiState,
                    isConnected = isConnected,
                    isFlashActive = isFlashActive,
                    onRequestActuator = { pendingActuator = it }
                )
            }
        }
    }

    pendingJob?.let { (job, arg) ->
        AlertDialog(
            onDismissRequest = { pendingJob = null },
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = status.warn) },
            title = { Text("${uiState.selectedModule.id}.${job.name}") },
            text = { Text(job.confirmationMessage ?: job.description) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingJob = null
                        onRunJob(job, arg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = status.warn),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_tool32_job_button")
                ) {
                    Text("Execute")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingJob = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingActuator?.let { test ->
        AlertDialog(
            onDismissRequest = { pendingActuator = null },
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = status.warn) },
            title = { Text(test.name) },
            text = { Text(test.confirmationMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingActuator = null
                        onRunActuator(test)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = status.warn),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_inpa_actuator_button")
                ) {
                    Text("Activate")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingActuator = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = status.warn) },
            title = { Text("Clear All Fault Memories?") },
            text = { Text("Sends UDS ClearDTC (0x14 FF FF FF) to all ${Tool32Catalog.modules.size} BMW modules sequentially.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllConfirm = false
                        onClearAllFaults()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = status.warn),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_inpa_clear_all_button")
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun Tool32TabContent(
    uiState: Tool32InpaUiState,
    isConnected: Boolean,
    isFlashActive: Boolean,
    onSelectModule: (Tool32EcuModule) -> Unit,
    onSelectCategory: (Tool32Category?) -> Unit,
    onUpdateSearch: (String) -> Unit,
    onUpdateArgument: (String) -> Unit,
    onUpdateCommandLine: (String) -> Unit,
    onRunJob: (Tool32JobDef, String?) -> Unit,
    onRunCommandLine: () -> Unit,
    onRunQuickBatch: () -> Unit,
    onClearResults: () -> Unit
) {
    val status = BimmerTheme.status
    val moduleJobs = remember(uiState.selectedModule, uiState.selectedCategory, uiState.jobSearchQuery) {
        val q = uiState.jobSearchQuery.trim()
        Tool32Catalog.jobsForModule(uiState.selectedModule).filter { job ->
            val catOk = uiState.selectedCategory == null || job.category == uiState.selectedCategory
            val qOk = q.isEmpty() || job.name.contains(q, true) || job.title.contains(q, true) || job.description.contains(q, true)
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // SGBD / ECU Module Picker
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Target ECU Module (.prg)",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Tool32Catalog.modules.forEach { mod ->
                        FilterChip(
                            selected = uiState.selectedModule.id == mod.id,
                            onClick = { onSelectModule(mod) },
                            label = {
                                Text(
                                    text = "${mod.id} (${String.format("0x%02X", mod.address)})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // Command line + Batch
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.commandLineInput,
                            onValueChange = onUpdateCommandLine,
                            label = { Text("Tool32 command (e.g. read_did F4 42)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("tool32_command_input")
                        )
                        Button(
                            onClick = onRunCommandLine,
                            enabled = isConnected && !uiState.isBusy && uiState.commandLineInput.isNotBlank(),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("tool32_send_command_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send command", modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.argumentInput,
                            onValueChange = onUpdateArgument,
                            label = { Text("Job argument hex (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("tool32_argument_input")
                        )
                        OutlinedButton(
                            onClick = onRunQuickBatch,
                            enabled = isConnected && !uiState.isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("tool32_quick_batch_button")
                        ) {
                            Icon(Icons.Filled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Batch")
                        }
                    }
                }
            }
        }

        // Results
        if (uiState.results.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Job Results (${uiState.results.size})", style = MaterialTheme.typography.titleSmall)
                    TextButton(
                        onClick = onClearResults,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("tool32_clear_results_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
            items(uiState.results.take(5), key = { it.id }) { res ->
                Tool32ResultCard(result = res)
            }
        }

        // Search + Category Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.jobSearchQuery,
                    onValueChange = onUpdateSearch,
                    label = { Text("Search ${uiState.selectedModule.sgbd}.prg jobs") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tool32_search_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Tool32Category.entries.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        items(moduleJobs, key = { "${uiState.selectedModule.id}_${it.name}" }) { job ->
            val blockedByFlash = isFlashActive && (job.isDestructive || job.isActuator)
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("tool32_job_${job.name.lowercase()}"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (job.isDestructive && isConnected && !blockedByFlash) status.warn.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = job.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = if (job.isDestructive) status.warn else MaterialTheme.colorScheme.primary
                        )
                        Text(job.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = job.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val hint = job.argumentHint
                        Text(
                            text = if (hint != null) "Arg: $hint" else "UDS TX: ${HsfzCodec.toHexString(job.udsTemplate, 10)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = { onRunJob(job, null) },
                        enabled = isConnected && !uiState.isBusy && !blockedByFlash,
                        colors = if (job.isDestructive) ButtonDefaults.buttonColors(containerColor = status.warn) else ButtonDefaults.buttonColors(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Run")
                    }
                }
            }
        }
    }
}

@Composable
private fun Tool32ResultCard(result: Tool32Result) {
    val status = BimmerTheme.status
    val accent = if (result.isError) status.critical else status.ok
    val bg = if (result.isError) status.criticalContainer else status.okContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${result.sgbd}.${result.jobName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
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
            result.fields.forEach { (k, v) -> KeyValueRow(key = k, value = v) }
            if (result.argumentText.isNotBlank()) KeyValueRow(key = "ARG", value = result.argumentText)
            KeyValueRow(key = "TX / RX", value = "${result.txHex} → ${result.rxHex}")
            KeyValueRow(key = "Latency", value = "${result.latencyMs} ms")
        }
    }
}
