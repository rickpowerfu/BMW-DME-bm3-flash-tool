package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.protocol.EsysMappingConfig
import com.example.protocol.EsysXmlProcessor
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.state.EsysPrepTab
import com.example.ui.state.EsysPrepUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily

@Composable
fun EsysPrepScreen(
    uiState: EsysPrepUiState,
    onNavigateBack: () -> Unit,
    onSelectTab: (EsysPrepTab) -> Unit,
    onUpdateMapping: ((EsysMappingConfig) -> EsysMappingConfig) -> Unit,
    onImportComponentXml: () -> Unit,
    onExportComponentXml: (String) -> Unit,
    onImportCvnPosXml: () -> Unit,
    onExportCvnPosXml: (String) -> Unit,
    onImportSvtXml: () -> Unit,
    onLoadSampleSvt: () -> Unit,
    onUpdateSvtTarget: (String, String) -> Unit,
    onTogglePatchClass: (String) -> Unit,
    onPatchSvt: () -> Unit,
    onExportSvtModXml: (String) -> Unit,
    onToggleChecklistStep: (Int) -> Unit,
    onNotify: (String) -> Unit,
    onClearStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val context = LocalContext.current
    val status = BimmerTheme.status

    val copyText: (String, String) -> Unit = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        onNotify("Copied $label to clipboard")
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("esys_prep_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "E-Sys / PSdZData Prep",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "cvnpos.xml • component mapping • SVT_ist_mod",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                StatusPill(
                    label = "OFFLINE XML",
                    dotColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            PrimaryTabRow(selectedTabIndex = uiState.activeTab.ordinal) {
                EsysPrepTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("esys_tab_${tab.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            uiState.statusMessage?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearStatus) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss message")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            when (uiState.activeTab) {
                EsysPrepTab.MAPPINGS -> MappingsTabContent(
                    mapping = uiState.mapping,
                    componentFileName = uiState.componentFileName,
                    componentXmlPatched = uiState.componentXmlPatched,
                    cvnPosFileName = uiState.cvnPosFileName,
                    cvnPosXmlPatched = uiState.cvnPosXmlPatched,
                    onUpdateMapping = onUpdateMapping,
                    onCopy = copyText,
                    onImportComponentXml = onImportComponentXml,
                    onExportComponentXml = onExportComponentXml,
                    onImportCvnPosXml = onImportCvnPosXml,
                    onExportCvnPosXml = onExportCvnPosXml
                )
                EsysPrepTab.SVT_PATCH -> SvtPatchTabContent(
                    uiState = uiState,
                    onImportSvtXml = onImportSvtXml,
                    onLoadSampleSvt = onLoadSampleSvt,
                    onUpdateSvtTarget = onUpdateSvtTarget,
                    onTogglePatchClass = onTogglePatchClass,
                    onPatchSvt = onPatchSvt,
                    onCopy = copyText,
                    onExportSvtModXml = onExportSvtModXml
                )
                EsysPrepTab.CHECKLIST -> ChecklistTabContent(
                    checks = uiState.stepChecks,
                    mapping = uiState.mapping,
                    onToggle = onToggleChecklistStep,
                    onWarnColor = status.warn
                )
            }
        }
    }
}

@Composable
private fun MappingsTabContent(
    mapping: EsysMappingConfig,
    componentFileName: String?,
    componentXmlPatched: String?,
    cvnPosFileName: String?,
    cvnPosXmlPatched: String?,
    onUpdateMapping: ((EsysMappingConfig) -> EsysMappingConfig) -> Unit,
    onCopy: (String, String) -> Unit,
    onImportComponentXml: () -> Unit,
    onExportComponentXml: (String) -> Unit,
    onImportCvnPosXml: () -> Unit,
    onExportCvnPosXml: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DME Mapping Parameters", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EsysXmlProcessor.commonDmeComponents.forEach { comp ->
                            FilterChip(
                                selected = mapping.eeComponent.equals(comp, ignoreCase = true),
                                onClick = { onUpdateMapping { it.copy(eeComponent = comp) } },
                                label = { Text(comp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = mapping.eeComponent,
                        onValueChange = { v -> onUpdateMapping { it.copy(eeComponent = v) } },
                        label = { Text("eeComponent") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("esys_ee_component_input")
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = mapping.btldKeyHex,
                            onValueChange = { v -> onUpdateMapping { it.copy(btldKeyHex = v) } },
                            label = { Text("BTLD key hex") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("esys_btld_key_input")
                        )
                        OutlinedTextField(
                            value = mapping.ecuLabel,
                            onValueChange = { v -> onUpdateMapping { it.copy(ecuLabel = v) } },
                            label = { Text("ECU node") },
                            singleLine = true,
                            modifier = Modifier.width(110.dp).testTag("esys_ecu_label_input")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = mapping.cvnPosValue,
                            onValueChange = { v -> onUpdateMapping { it.copy(cvnPosValue = v) } },
                            label = { Text("cvnpos value") },
                            singleLine = true,
                            modifier = Modifier.width(110.dp)
                        )
                        FilterChip(
                            selected = mapping.byteOrder == "MSB",
                            onClick = { onUpdateMapping { it.copy(byteOrder = "MSB") } },
                            label = { Text("MSB") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = mapping.byteOrder == "LSB",
                            onClick = { onUpdateMapping { it.copy(byteOrder = "LSB") } },
                            label = { Text("LSB") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text("smac", style = MaterialTheme.typography.labelMedium)
                        Switch(
                            checked = mapping.smac,
                            onCheckedChange = { checked -> onUpdateMapping { it.copy(smac = checked) } }
                        )
                    }
                }
            }
        }

        // Snippet 1: Component / brref mapping XML
        item {
            SnippetCard(
                title = "1. Component Mapping Entry",
                subtitle = "Validates & closes </entry> cleanly (key=${mapping.normalizedKeyLower})",
                xmlSnippet = mapping.componentEntryXml,
                loadedFileName = componentFileName,
                patchedReady = componentXmlPatched != null,
                onCopy = { onCopy("Component entry", mapping.componentEntryXml) },
                onImport = onImportComponentXml,
                onExport = { componentXmlPatched?.let(onExportComponentXml) },
                copyTag = "copy_component_entry_button"
            )
        }

        // Snippet 2: cvnpos.xml
        item {
            SnippetCard(
                title = "2. C:\\Data\\psdzdata\\mapping\\cvnpos.xml",
                subtitle = "Pairs BTLD-${mapping.normalizedKeyUpper} position entry",
                xmlSnippet = mapping.cvnPosEntryXml,
                loadedFileName = cvnPosFileName,
                patchedReady = cvnPosXmlPatched != null,
                onCopy = { onCopy("cvnpos entry", mapping.cvnPosEntryXml) },
                onImport = onImportCvnPosXml,
                onExport = { cvnPosXmlPatched?.let(onExportCvnPosXml) },
                copyTag = "copy_cvnpos_entry_button"
            )
        }
    }
}

@Composable
private fun SnippetCard(
    title: String,
    subtitle: String,
    xmlSnippet: String,
    loadedFileName: String?,
    patchedReady: Boolean,
    onCopy: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    copyTag: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = xmlSnippet,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp).horizontalScroll(rememberScrollState())
                )
            }
            if (loadedFileName != null) {
                Text(
                    text = "Loaded: $loadedFileName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCopy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(copyTag)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = onImport,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Patch File")
                }
            }
            if (patchedReady) {
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Patched XML")
                }
            }
        }
    }
}

@Composable
private fun SvtPatchTabContent(
    uiState: EsysPrepUiState,
    onImportSvtXml: () -> Unit,
    onLoadSampleSvt: () -> Unit,
    onUpdateSvtTarget: (String, String) -> Unit,
    onTogglePatchClass: (String) -> Unit,
    onPatchSvt: () -> Unit,
    onCopy: (String, String) -> Unit,
    onExportSvtModXml: (String) -> Unit
) {
    val status = BimmerTheme.status
    val patchResult = uiState.svtPatchResult

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SVT_ist → SVT_ist_mod.xml", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Expands the target DME node's StandardSVK and sets Patchversion=000 on selected CAFD, BTLD, and SWFL entries for one-shot TAL calculation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onImportSvtXml,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_svt_ist_button")
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import SVT_ist")
                        }
                        OutlinedButton(
                            onClick = onLoadSampleSvt,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("load_sample_svt_button")
                        ) {
                            Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sample")
                        }
                    }
                    if (uiState.svtFileName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = uiState.svtFileName,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.svtIsSample) {
                                StatusPill("SAMPLE", status.warn, status.warnContainer)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.svtTargetAddr,
                            onValueChange = { onUpdateSvtTarget(it, uiState.svtVariantHint) },
                            label = { Text("Diag Addr") },
                            singleLine = true,
                            modifier = Modifier.width(100.dp)
                        )
                        OutlinedTextField(
                            value = uiState.svtVariantHint,
                            onValueChange = { onUpdateSvtTarget(uiState.svtTargetAddr, it) },
                            label = { Text("Variant Hint (e.g. DME2)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.patchCafd,
                            onClick = { onTogglePatchClass("CAFD") },
                            label = { Text("CAFD") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = uiState.patchBtld,
                            onClick = { onTogglePatchClass("BTLD") },
                            label = { Text("BTLD") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = uiState.patchSwfl,
                            onClick = { onTogglePatchClass("SWFL") },
                            label = { Text("SWFL") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    Button(
                        onClick = onPatchSvt,
                        enabled = uiState.svtInputXml.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("patch_svt_button")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Set Patchversion=000")
                    }
                }
            }
        }

        if (patchResult != null) {
            item {
                val accent = if (patchResult.error == null) status.ok else status.warn
                val bg = if (patchResult.error == null) status.okContainer else status.warnContainer
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Patch Summary (${patchResult.targetEcuUsed})", style = MaterialTheme.typography.titleSmall)
                            StatusPill("${patchResult.changes.size} EDITS", accent, bg)
                        }
                        if (patchResult.changes.isNotEmpty()) {
                            patchResult.changes.forEach { c ->
                                KeyValueRow(
                                    key = "${c.processClass} ${c.partId}",
                                    value = "${c.oldPatch} → ${c.newPatch}"
                                )
                            }
                        } else if (patchResult.error != null) {
                            Text(patchResult.error, style = MaterialTheme.typography.bodySmall, color = status.warn)
                        }
                        if (patchResult.modifiedXml.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onExportSvtModXml(patchResult.modifiedXml) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_svt_mod_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save SVT_ist_mod.xml")
                                }
                                OutlinedButton(
                                    onClick = { onCopy("SVT_ist_mod.xml", patchResult.modifiedXml) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy SVT XML", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistTabContent(
    checks: List<Boolean>,
    mapping: EsysMappingConfig,
    onToggle: (Int) -> Unit,
    onWarnColor: androidx.compose.ui.graphics.Color
) {
    val steps = listOf(
        "Update component mapping XML" to "Duplicate the closest DME entry and set key=\"${mapping.normalizedKeyLower}\" with eeComponent=\"${mapping.eeComponent}\".",
        "Update cvnpos.xml" to "Add ${mapping.cvnPosEntryXml} in C:\\Data\\psdzdata\\mapping\\cvnpos.xml.",
        "Read & save SVT_ist in E-Sys" to "Connect via ENET, read ECU, and save SVT_ist before changing any patch levels.",
        "Patch StandardSVK to Patchversion=000" to "Under ${mapping.ecuLabel.lowercase()}-12 → StandardSVK, set Patchversion=000 for CAFD, BTLD, and both SWFL entries, then save as SVT_ist_mod.xml.",
        "Calculate TAL & program in one shot" to "Load SVT_ist_mod.xml with your standard SVT_soll target file, compute TAL, verify battery voltage ≥ 13.5 V, and execute flash."
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, onWarnColor.copy(alpha = 0.5f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = onWarnColor, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Always connect a stabilized battery maintainer (13.5–14.4 V), keep ignition KL15 ON with engine OFF, and keep a stock SVT/map backup before executing a TAL flash.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        steps.forEachIndexed { idx, (title, body) ->
            item {
                val checked = checks.getOrElse(idx) { false }
                Surface(
                    onClick = { onToggle(idx) },
                    modifier = Modifier.fillMaxWidth().testTag("esys_check_step_$idx"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggle(idx) })
                        Column(modifier = Modifier.weight(1f).padding(top = 6.dp, end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (checked) Icon(Icons.Filled.CheckCircle, contentDescription = "Done", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
