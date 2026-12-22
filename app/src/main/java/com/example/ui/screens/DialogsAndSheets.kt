package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.protocol.DtcFault
import com.example.protocol.EnetConfig
import com.example.protocol.EnetProtocol
import com.example.ui.components.StatusPill
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ThemeMode

@Composable
fun DirectIpDialog(
    currentConfig: EnetConfig,
    onConnect: (String, EnetProtocol) -> Unit,
    onDismiss: () -> Unit
) {
    var ip by remember { mutableStateOf(currentConfig.gatewayIp) }
    var proto by remember { mutableStateOf(currentConfig.protocol) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Direct ENET Connect") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "BMW ZGW gateways typically use APIPA 169.254.1.1 over an isolated ENET Ethernet link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Gateway IPv4 Address") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier.fillMaxWidth().testTag("direct_ip_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnetProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = proto == p,
                            onClick = { proto = p },
                            label = { Text(p.name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(ip, proto) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("direct_ip_confirm_button")
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DtcDialog(
    dtcs: List<DtcFault>,
    isLoading: Boolean,
    isSimulated: Boolean,
    onRefresh: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val status = BimmerTheme.status
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DME Fault Codes", modifier = Modifier.weight(1f))
                if (isSimulated) {
                    StatusPill("SIM", status.warn, status.warnContainer)
                }
            }
        },
        text = {
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (dtcs.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.CheckCircle, null, tint = status.ok, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No active DME fault codes.", style = MaterialTheme.typography.titleSmall)
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dtcs.forEach { dtc ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, if (dtc.isConfirmed) status.critical.copy(alpha = 0.4f) else status.warn.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "0x${dtc.codeHex}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = if (dtc.isConfirmed) status.critical else status.warn
                                    )
                                    Text(
                                        text = if (dtc.isConfirmed) "CONFIRMED" else "PENDING",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dtc.isConfirmed) status.critical else status.warn
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = dtc.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scan")
                }
                Button(
                    onClick = onClearAll,
                    enabled = !isLoading && dtcs.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = status.critical),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("clear_dtc_button")
                ) {
                    Icon(Icons.Filled.DeleteOutline, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    )
}

@Composable
fun SettingsDialog(
    config: EnetConfig,
    themeMode: ThemeMode,
    onUpdateConfig: (EnetConfig) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    var proto by remember { mutableStateOf(config.protocol) }
    var ip by remember { mutableStateOf(config.gatewayIp) }
    var portText by remember { mutableStateOf(config.port.toString()) }
    var targetHex by remember { mutableStateOf(String.format("%02X", config.targetAddress)) }
    var testerHex by remember { mutableStateOf(String.format("%02X", config.testerAddress)) }
    var blockSize by remember { mutableIntStateOf(config.blockSizeBytes) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("ENET & Protocol Settings", style = MaterialTheme.typography.headlineMedium)

                Text("Diagnostic Protocol", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnetProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = proto == p,
                            onClick = {
                                proto = p
                                portText = p.defaultPort.toString()
                            },
                            label = { Text(p.displayName) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Default Gateway IP") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit) },
                        label = { Text("TCP Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetHex,
                        onValueChange = { targetHex = it.uppercase().take(4) },
                        label = { Text("Target (hex)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = testerHex,
                        onValueChange = { testerHex = it.uppercase().take(4) },
                        label = { Text("Tester (hex)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Transfer Block Size (bytes)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(512, 1024, 2048, 4096).forEach { sz ->
                        FilterChip(
                            selected = blockSize == sz,
                            onClick = { blockSize = sz },
                            label = { Text("$sz") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                HorizontalDivider()
                Text("Appearance", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onChangeTheme(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar(Char::uppercase)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onUpdateConfig(
                                config.copy(
                                    protocol = proto,
                                    gatewayIp = ip.ifBlank { "169.254.1.1" },
                                    port = portText.toIntOrNull() ?: proto.defaultPort,
                                    targetAddress = targetHex.toIntOrNull(16) ?: 0x12,
                                    testerAddress = testerHex.toIntOrNull(16) ?: 0xF4,
                                    blockSizeBytes = blockSize
                                )
                            )
                            onDismiss()
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("save_settings_button")
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
