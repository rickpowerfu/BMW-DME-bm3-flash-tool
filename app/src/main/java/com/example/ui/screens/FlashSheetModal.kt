package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.EcuMapEntity
import com.example.protocol.TransferDirection
import com.example.protocol.TransferPhase
import com.example.ui.components.HoldToFlashButton
import com.example.ui.components.KeyValueRow
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDuration
import com.example.ui.components.formatSpeed
import com.example.ui.state.FlasherUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily

@Composable
fun FlashSheetModal(
    uiState: FlasherUiState,
    maps: List<EcuMapEntity>,
    onSelectWriteMap: (EcuMapEntity) -> Unit,
    onStartRead: (String) -> Unit,
    onStartWrite: (EcuMapEntity) -> Unit,
    onAbort: () -> Unit,
    onDismiss: () -> Unit
) {
    val status = BimmerTheme.status
    val prog = uiState.transferProgress
    val isWrite = uiState.flashSheetMode == TransferDirection.WRITE
    var backupLabel by remember { mutableStateOf("stock_${uiState.ecuInfo.vin.takeLast(7).ifBlank { "dme" }}") }
    var chargerConfirmed by remember { mutableStateOf(false) }
    var ignitionConfirmed by remember { mutableStateOf(false) }
    var checksumConfirmed by remember { mutableStateOf(false) }

    val voltageOk = (uiState.ecuInfo.batteryVoltage ?: 0.0) >= 12.2
    val targetMap = uiState.selectedWriteMap
    val canStartWrite = targetMap != null && chargerConfirmed && ignitionConfirmed && checksumConfirmed && (voltageOk || uiState.isSimModeEnabled)

    Dialog(
        onDismissRequest = { if (!prog.isActive) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !prog.isActive, dismissOnClickOutside = !prog.isActive)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isWrite) "Flash Map to DME" else "Read DME Stock Backup",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        if (uiState.isSimModeEnabled) {
                            Text(
                                text = "SAFETY SIMULATION • No live ECU writes",
                                style = MaterialTheme.typography.labelMedium,
                                color = status.warn
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !prog.isActive,
                        modifier = Modifier.testTag("close_flash_sheet_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // If transfer active or completed/failed/aborted, show telemetry panel
                if (prog.phase != TransferPhase.IDLE) {
                    val accent = when (prog.phase) {
                        TransferPhase.COMPLETED -> status.ok
                        TransferPhase.FAILED, TransferPhase.ABORTED -> status.critical
                        else -> if (isWrite) status.critical else MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                when (prog.phase) {
                                    TransferPhase.COMPLETED -> Icon(Icons.Filled.CheckCircle, null, tint = status.ok)
                                    TransferPhase.FAILED, TransferPhase.ABORTED -> Icon(Icons.Filled.ErrorOutline, null, tint = status.critical)
                                    else -> Icon(Icons.Filled.Security, null, tint = accent)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = prog.phase.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = prog.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { prog.fraction },
                                modifier = Modifier.fillMaxWidth().height(10.dp),
                                color = accent,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            KeyValueRow("Progress", "${(prog.fraction * 100).toInt()}% (${formatBytes(prog.bytesTransferred.toLong())} / ${formatBytes(prog.totalBytes.toLong())})")
                            KeyValueRow("Blocks", "${prog.currentBlock} / ${prog.totalBlocks}")
                            KeyValueRow("Throughput", formatSpeed(prog.speedBytesPerSec))
                            KeyValueRow("Elapsed", formatDuration(prog.elapsedMs))
                            if (!prog.errorMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = prog.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = status.critical
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    if (prog.isActive) {
                        Button(
                            onClick = onAbort,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("abort_transfer_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = status.critical)
                        ) {
                            Text("Abort Transfer")
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("done_transfer_button")
                        ) {
                            Text("Done")
                        }
                    }
                    return@Column
                }

                // Configuration & Pre-flight checklist
                if (!isWrite) {
                    OutlinedTextField(
                        value = backupLabel,
                        onValueChange = { backupLabel = it },
                        label = { Text("Backup File Name (.bin)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("read_filename_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            KeyValueRow("Start Address", String.format("0x%08X", uiState.config.startAddress))
                            KeyValueRow("Read Length", formatBytes(if (uiState.isSimModeEnabled) 64 * 1024L else uiState.config.defaultReadLengthBytes.toLong()))
                            KeyValueRow("Block Size", "${uiState.config.blockSizeBytes} bytes")
                            KeyValueRow("Mode", "UDS 0x23 ReadMemoryByAddress")
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { onStartRead(backupLabel) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("confirm_start_read_button")
                    ) {
                        Text(if (uiState.isSimModeEnabled) "Start Dry-Run Backup" else "Start DME Read")
                    }
                } else {
                    Text(
                        text = "1. Select Map Binary (.bin)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (maps.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = status.warnContainer,
                            border = BorderStroke(1.dp, status.warn.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "No .bin maps in library. Read a stock backup or import a tune from the Maps tab first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = status.warn,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            maps.take(4).forEach { map ->
                                val selected = targetMap?.id == map.id
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectWriteMap(map) },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { onSelectWriteMap(map) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = map.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatBytes(map.fileSizeBytes)} • CRC ${map.crc32Hex}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "2. Pre-Flash Safety Interlocks",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (!uiState.hasStockBackupForVin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.WarningAmber, null, tint = status.warn, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Warning: No stock backup stored for VIN ${uiState.ecuInfo.vin}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = status.warn
                            )
                        }
                    }

                    SafetyCheckRow(
                        checked = chargerConfirmed,
                        text = "Battery maintainer connected (≥ 12.5V stable)",
                        onCheckedChange = { chargerConfirmed = it }
                    )
                    SafetyCheckRow(
                        checked = ignitionConfirmed,
                        text = "Ignition ON (KL15), engine OFF, seatbelt latched",
                        onCheckedChange = { ignitionConfirmed = it }
                    )
                    SafetyCheckRow(
                        checked = checksumConfirmed,
                        text = "Target DME family & .bin checksum verified",
                        onCheckedChange = { checksumConfirmed = it }
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    HoldToFlashButton(
                        enabled = canStartWrite,
                        label = if (uiState.isSimModeEnabled) "Hold to Run Dry-Run Flash" else "Hold to Flash DME",
                        isDangerousWrite = !uiState.isSimModeEnabled,
                        onConfirmed = { targetMap?.let(onStartWrite) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyCheckRow(
    checked: Boolean,
    text: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
