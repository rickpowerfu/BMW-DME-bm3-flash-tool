package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.protocol.IstaBridgeConfig
import com.example.protocol.IstaControlItem
import com.example.protocol.IstaDiagnoseReport
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.state.IstaSubTab
import com.example.ui.state.IstaUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily

@Composable
fun IstaScreen(
    uiState: IstaUiState,
    isFlashActive: Boolean,
    onNavigateBack: () -> Unit,
    onSelectSubTab: (IstaSubTab) -> Unit,
    onReadState: (Boolean) -> Unit,
    onToggleRawHtml: (Boolean) -> Unit,
    onDiagnose: () -> Unit,
    onCaptureScreenshot: (String) -> Unit,
    onToggleStream: () -> Unit,
    onLoadSessions: () -> Unit,
    onUpdateLogQuery: (String, String, Int) -> Unit,
    onReadLog: () -> Unit,
    onUpdateControlFilter: (String) -> Unit,
    onLoadControls: () -> Unit,
    onClickControl: (String) -> Unit,
    onCheckElevation: (String) -> Unit,
    onSendInputVerb: (String, String) -> Unit,
    onToggleAllowInput: (Boolean) -> Unit,
    onToggleSimMode: (Boolean) -> Unit,
    onOpenConfig: () -> Unit,
    onCloseConfig: () -> Unit,
    onSaveConfig: (IstaBridgeConfig) -> Unit,
    onCloseDiagnose: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val status = BimmerTheme.status
    var pendingControl by remember { mutableStateOf<IstaControlItem?>(null) }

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
                IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("ista_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ISTA+ Garage Remote",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (uiState.isSimMode) "Safety Simulation (dry-run)" else uiState.config.baseUrl,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (uiState.isSimMode) status.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDiagnose, modifier = Modifier.testTag("ista_diagnose_button")) {
                    Icon(Icons.Filled.HealthAndSafety, contentDescription = "Run ISTA diagnose")
                }
                IconButton(onClick = onOpenConfig, modifier = Modifier.testTag("ista_config_button")) {
                    Icon(Icons.Filled.Settings, contentDescription = "Bridge settings")
                }
            }

            // Hard safety / simulation banners
            if (uiState.isSimMode) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = status.warnContainer,
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Science, null, tint = status.warn, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SIMULATION MODE — Configure your ISTA-MCP bridge URL for live laptop control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = status.warn,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onToggleSimMode(false) }) { Text("Exit") }
                    }
                }
            }

            if (isFlashActive) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = status.criticalContainer,
                    border = BorderStroke(1.dp, status.critical.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Lock, null, tint = status.critical, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "HARD RULE: Remote input locked while a live flash / transfer is active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = status.critical
                        )
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = status.criticalContainer,
                    border = BorderStroke(1.dp, status.critical.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.WarningAmber, null, tint = status.critical, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = status.critical,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearError) { Text("Dismiss") }
                    }
                }
            }

            // Sub-tab selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IstaSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = uiState.activeSubTab == tab,
                        onClick = { onSelectSubTab(tab) },
                        label = { Text(tab.label) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ista_subtab_${tab.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Simulation Toggle when no data yet
            if (!uiState.isSimMode && uiState.snapshot.fetchedAtMs == 0L && uiState.activeSubTab == IstaSubTab.DOC) {
                OutlinedButton(
                    onClick = { onToggleSimMode(true) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ista_enable_sim_button"),
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = status.warn)
                ) {
                    Icon(Icons.Filled.Science, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Preview with Safety Simulation (No Laptop)")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Tab body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (uiState.activeSubTab) {
                    IstaSubTab.DOC -> StateAndDocTab(
                        uiState = uiState,
                        onReadState = onReadState,
                        onToggleRawHtml = onToggleRawHtml
                    )
                    IstaSubTab.FRAME -> LiveFrameTab(
                        uiState = uiState,
                        onCaptureScreenshot = onCaptureScreenshot,
                        onToggleStream = onToggleStream
                    )
                    IstaSubTab.LOGS -> LogsTab(
                        uiState = uiState,
                        onLoadSessions = onLoadSessions,
                        onUpdateLogQuery = onUpdateLogQuery,
                        onReadLog = onReadLog
                    )
                    IstaSubTab.CONTROLS -> ControlsTab(
                        uiState = uiState,
                        isFlashActive = isFlashActive,
                        onToggleAllowInput = onToggleAllowInput,
                        onUpdateControlFilter = onUpdateControlFilter,
                        onLoadControls = onLoadControls,
                        onRequestClickControl = { pendingControl = it },
                        onCheckElevation = onCheckElevation,
                        onSendInputVerb = onSendInputVerb
                    )
                }
            }
        }
    }

    pendingControl?.let { ctrl ->
        AlertDialog(
            onDismissRequest = { pendingControl = null },
            icon = { Icon(Icons.Filled.TouchApp, null, tint = status.warn) },
            title = { Text("Invoke ISTA Control?") },
            text = {
                Text("Send UIAutomation click to \"${ctrl.name}\" (${ctrl.controlType})? Never confirm a write-to-car action unless intentional.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingControl = null
                        onClickControl(ctrl.name)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = status.warn)
                ) {
                    Text("Invoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingControl = null }) { Text("Cancel") }
            }
        )
    }

    if (uiState.isConfigDialogOpen) {
        IstaBridgeConfigDialog(
            current = uiState.config,
            onSave = onSaveConfig,
            onDismiss = onCloseConfig
        )
    }

    if (uiState.isDiagnoseDialogOpen) {
        IstaDiagnoseDialog(
            report = uiState.diagnoseReport,
            isBusy = uiState.isBusy,
            onRefresh = onDiagnose,
            onDismiss = onCloseDiagnose
        )
    }
}

@Composable
private fun StateAndDocTab(
    uiState: IstaUiState,
    onReadState: (Boolean) -> Unit,
    onToggleRawHtml: (Boolean) -> Unit
) {
    val snap = uiState.snapshot
    LazyColumn(
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onReadState(true) },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ista_read_state_button")
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Read State")
                }
                OutlinedButton(
                    onClick = { onReadState(false) },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Description, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Doc Only")
                }
            }
        }

        if (snap.fetchedAtMs > 0L) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = snap.statusLine,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !uiState.showRawHtml,
                                onClick = { onToggleRawHtml(false) },
                                label = { Text("Parsed Text") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = uiState.showRawHtml,
                                onClick = { onToggleRawHtml(true) },
                                label = { Text("Raw HTML") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    SelectionContainer {
                        Text(
                            text = if (uiState.showRawHtml) snap.docHtml.ifBlank { "(no raw HTML)" }
                            else snap.docText.ifBlank { "(no tempWebView.html — open a document or test plan in ISTA)" },
                            style = if (uiState.showRawHtml) {
                                MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily)
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveFrameTab(
    uiState: IstaUiState,
    onCaptureScreenshot: (String) -> Unit,
    onToggleStream: () -> Unit
) {
    val status = BimmerTheme.status
    val bitmap = remember(uiState.frameBytes) {
        uiState.frameBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onToggleStream,
                colors = if (uiState.isStreaming) {
                    ButtonDefaults.buttonColors(containerColor = status.critical)
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ista_stream_toggle_button")
            ) {
                Icon(if (uiState.isStreaming) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (uiState.isStreaming) "Stop Stream" else "Start Stream")
            }
            OutlinedButton(
                onClick = { onCaptureScreenshot("jpg") },
                enabled = !uiState.isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.CameraAlt, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("JPG")
            }
            OutlinedButton(
                onClick = { onCaptureScreenshot("png") },
                enabled = !uiState.isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("PNG")
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, if (uiState.isStreaming) status.ok.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Remote ISTA screen frame",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.large)
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "No frame yet — tap Start Stream or JPG/PNG.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!uiState.lastActionResult.isNullOrBlank()) {
            Text(
                text = uiState.lastActionResult,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LogsTab(
    uiState: IstaUiState,
    onLoadSessions: () -> Unit,
    onUpdateLogQuery: (String, String, Int) -> Unit,
    onReadLog: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onLoadSessions,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ista_list_sessions_button")
                ) {
                    Text("List Sessions")
                }
                Button(
                    onClick = onReadLog,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ista_read_log_button")
                ) {
                    Text("Read Log")
                }
            }
        }

        if (uiState.sessions.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.sessions.forEach { session ->
                        FilterChip(
                            selected = uiState.selectedLogPath.contains(session),
                            onClick = {
                                onUpdateLogQuery(
                                    "C:\\ProgramData\\BMW\\ISPI\\Logs\\TRIC\\ISTA\\$session\\ISTAGUI.log",
                                    uiState.logFilter,
                                    uiState.logTail
                                )
                            },
                            label = { Text(session.takeLast(17), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = uiState.selectedLogPath,
                onValueChange = { onUpdateLogQuery(it, uiState.logFilter, uiState.logTail) },
                label = { Text("Remote Log Path") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = uiState.logFilter,
                onValueChange = { onUpdateLogQuery(uiState.selectedLogPath, it, uiState.logTail) },
                label = { Text("Filter contains (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                SelectionContainer {
                    Text(
                        text = uiState.logContent.ifBlank { "No log loaded yet. Tap List Sessions or Read Log." },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlsTab(
    uiState: IstaUiState,
    isFlashActive: Boolean,
    onToggleAllowInput: (Boolean) -> Unit,
    onUpdateControlFilter: (String) -> Unit,
    onLoadControls: () -> Unit,
    onRequestClickControl: (IstaControlItem) -> Unit,
    onCheckElevation: (String) -> Unit,
    onSendInputVerb: (String, String) -> Unit
) {
    val status = BimmerTheme.status
    var textToType by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Opt-in Input Gate Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = if (uiState.allowInput) status.warnContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (uiState.allowInput) status.warn else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Allow Remote Input (Opt-In)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "ISTA_MCP_ALLOW_INPUT • Never enable during live flash/coding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.allowInput && !isFlashActive,
                        enabled = !isFlashActive,
                        onCheckedChange = onToggleAllowInput,
                        modifier = Modifier.testTag("ista_allow_input_switch")
                    )
                }
            }
        }

        // Elevation Controls
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ISTA Elevation (UIPI / RUNASADMIN)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onCheckElevation("status") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Status") }
                        OutlinedButton(onClick = { onCheckElevation("off") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Off (Diag)") }
                        OutlinedButton(onClick = { onCheckElevation("on") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("On (Prog)") }
                    }
                    if (!uiState.elevationStatus.isNullOrBlank()) {
                        Text(
                            text = uiState.elevationStatus,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Type / Key quick actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textToType,
                    onValueChange = { textToType = it },
                    label = { Text("Type text (e.g. VIN)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSendInputVerb("TYPE", textToType)
                        textToType = ""
                    },
                    enabled = uiState.allowInput && !isFlashActive && textToType.isNotBlank(),
                    modifier = Modifier.heightIn(min = 52.dp)
                ) {
                    Text("Send")
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ENTER", "TAB", "ESC").forEach { key ->
                    OutlinedButton(
                        onClick = { onSendInputVerb("KEY", key) },
                        enabled = uiState.allowInput && !isFlashActive,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(key) }
                }
            }
        }

        // List Controls Search
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.controlFilter,
                    onValueChange = onUpdateControlFilter,
                    label = { Text("Filter UIA control name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onLoadControls,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.heightIn(min = 52.dp).testTag("ista_list_controls_button")
                ) {
                    Text("List")
                }
            }
        }

        items(uiState.controls, key = { "${it.automationId}_${it.name}_${it.bounds}" }) { ctrl ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ctrl.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ctrl.controlType} • ${ctrl.automationId} • ${ctrl.bounds}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onRequestClickControl(ctrl) },
                        enabled = uiState.allowInput && !isFlashActive && ctrl.enabled,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Click")
                    }
                }
            }
        }
    }
}

@Composable
private fun IstaBridgeConfigDialog(
    current: IstaBridgeConfig,
    onSave: (IstaBridgeConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var baseUrl by remember { mutableStateOf(current.baseUrl) }
    var token by remember { mutableStateOf(current.apiToken) }
    var appFilter by remember { mutableStateOf(current.appFilter) }
    var quality by remember { mutableStateOf(current.streamQuality.toString()) }
    var interval by remember { mutableStateOf(current.streamIntervalMs.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ISTA-MCP Bridge Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Point to the HTTP bridge fronting server.py on your garage laptop (e.g. Tailscale http://100.x.y.z:8765).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Bridge Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Bearer Token (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quality,
                        onValueChange = { quality = it.filter(Char::isDigit) },
                        label = { Text("JPEG Q") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = interval,
                        onValueChange = { interval = it.filter(Char::isDigit) },
                        label = { Text("Interval ms") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = appFilter,
                    onValueChange = { appFilter = it },
                    label = { Text("Target App Process") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            baseUrl = baseUrl.trim(),
                            apiToken = token.trim(),
                            appFilter = appFilter.ifBlank { "ISTAGUI" },
                            streamQuality = quality.toIntOrNull()?.coerceIn(20, 95) ?: 55,
                            streamIntervalMs = interval.toIntOrNull()?.coerceIn(350, 4000) ?: 700
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
private fun IstaDiagnoseDialog(
    report: IstaDiagnoseReport?,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val status = BimmerTheme.status
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ISTA Capture Diagnose") },
        text = {
            if (isBusy && report == null) {
                Box(modifier = Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (report != null) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        label = if (report.blockers.isEmpty()) "READY" else "${report.blockers.size} BLOCKER(S)",
                        dotColor = if (report.blockers.isEmpty()) status.ok else status.critical,
                        containerColor = if (report.blockers.isEmpty()) status.okContainer else status.criticalContainer
                    )
                    Text(report.verdict, style = MaterialTheme.typography.bodySmall)
                    KeyValueRow("Desktop Session", report.desktopSession?.toString() ?: "—")
                    KeyValueRow("Defender Exclusion", report.defenderExcluded?.toString() ?: "—")
                    KeyValueRow("Scheduler OK", report.schedulerOk?.toString() ?: "—")
                    KeyValueRow("On Battery", report.onBattery?.toString() ?: "—")
                    KeyValueRow("Pending Reboot", report.pendingReboot?.toString() ?: "—")
                    KeyValueRow("ISTA Running", if (report.istaRunning) report.istaIntegrity else "no")
                    report.blockers.forEach { b ->
                        Text("• $b", style = MaterialTheme.typography.bodySmall, color = status.critical)
                    }
                    report.notes.forEach { n ->
                        Text("• $n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                Text("No diagnostic report yet.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = onRefresh, enabled = !isBusy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Re-run")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        }
    )
}
