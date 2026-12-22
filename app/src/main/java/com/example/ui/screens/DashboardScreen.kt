package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LaptopWindows
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.protocol.ConnectionState
import com.example.protocol.EthernetInterfaceInfo
import com.example.protocol.TransferDirection
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MotorsportStripe
import com.example.ui.components.SafetySimulationBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryMetricTile
import com.example.ui.state.FlasherUiState
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: FlasherUiState,
    ethernetInfo: EthernetInterfaceInfo,
    mapCount: Int,
    onScanEnet: () -> Unit,
    onOpenDirectIp: () -> Unit,
    onEnableSimulation: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReadSheet: () -> Unit,
    onOpenWriteSheet: () -> Unit,
    onReadDtcs: () -> Unit,
    onResetEcu: () -> Unit,
    onRefreshEthernet: () -> Unit,
    onOpenBimmerUtility: () -> Unit,
    onCopyEcuId: () -> Unit,
    onOpenEdiabasTools: () -> Unit,
    onOpenIstaRemote: () -> Unit,
    onOpenTool32Inpa: () -> Unit,
    onOpenEsysPrep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = BimmerTheme.status
    val isConnected = uiState.connectionState is ConnectionState.Connected
    val isBusy = uiState.connectionState is ConnectionState.Scanning ||
        uiState.connectionState is ConnectionState.Connecting

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Automotive Header Card
            item {
                HeroHeaderCard(
                    connectionState = uiState.connectionState,
                    protocolName = uiState.config.protocol.displayName,
                    onOpenSettings = onOpenSettings
                )
            }

            // 2. Persistent Safety Simulation Banner when active
            item {
                AnimatedVisibility(visible = uiState.isSimModeEnabled) {
                    SafetySimulationBanner(onExitSimulation = onDisconnect)
                }
            }

            // 3. ENET Connection & Cable Panel
            item {
                EnetConnectionCard(
                    uiState = uiState,
                    ethernetInfo = ethernetInfo,
                    isBusy = isBusy,
                    isConnected = isConnected,
                    onScanEnet = onScanEnet,
                    onOpenDirectIp = onOpenDirectIp,
                    onEnableSimulation = onEnableSimulation,
                    onDisconnect = onDisconnect,
                    onRefreshEthernet = onRefreshEthernet
                )
            }

            // 4. Live Telemetry Tiles (2x2 grid)
            item {
                val voltage = uiState.ecuInfo.batteryVoltage
                val voltageColor = when {
                    voltage == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    voltage >= 12.5 -> status.ok
                    voltage >= 12.0 -> status.warn
                    else -> status.critical
                }
                val voltageLabel = voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "— V"
                val voltageSub = when {
                    voltage == null -> "Terminal 30"
                    voltage >= 12.5 -> "Safe for flashing"
                    voltage >= 12.0 -> "Attach charger"
                    else -> "Too low — Unsafe"
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "Battery / KL30",
                            value = voltageLabel,
                            sublabel = voltageSub,
                            accentColor = voltageColor,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "Target ECU",
                            value = String.format("0x%02X", uiState.config.targetAddress),
                            sublabel = "Tester ${String.format("0x%02X", uiState.config.testerAddress)} • ${uiState.config.protocol.name}",
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "UDS Session",
                            value = if (isConnected) uiState.ecuInfo.activeSession.label else "Offline",
                            sublabel = if (isConnected) "ISO 14229-1 active" else "No link",
                            accentColor = if (isConnected) status.ok else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "Saved Maps",
                            value = "$mapCount",
                            sublabel = if (uiState.hasStockBackupForVin) "Stock backup ready" else "No VIN backup",
                            accentColor = if (uiState.hasStockBackupForVin) status.ok else status.warn,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. DME Flash & Diagnostics Action Grid
            item {
                Text(
                    text = "DME Operations",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionModuleCard(
                            title = stringResource(R.string.btn_read_map),
                            subtitle = "Backup stock .bin",
                            icon = Icons.Filled.CloudDownload,
                            accent = MaterialTheme.colorScheme.primary,
                            enabled = isConnected,
                            testTag = "action_read_dme_card",
                            onClick = onOpenReadSheet,
                            modifier = Modifier.weight(1f)
                        )
                        ActionModuleCard(
                            title = stringResource(R.string.btn_write_map),
                            subtitle = "Flash tuned map",
                            icon = Icons.Filled.UploadFile,
                            accent = status.critical,
                            enabled = isConnected,
                            testTag = "action_write_dme_card",
                            onClick = onOpenWriteSheet,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionModuleCard(
                            title = stringResource(R.string.btn_read_dtc),
                            subtitle = "Read & clear faults",
                            icon = Icons.Outlined.BugReport,
                            accent = status.warn,
                            enabled = isConnected,
                            testTag = "action_read_dtc_card",
                            onClick = onReadDtcs,
                            modifier = Modifier.weight(1f)
                        )
                        ActionModuleCard(
                            title = stringResource(R.string.btn_ecu_reset),
                            subtitle = "Hard reset (0x11 01)",
                            icon = Icons.Filled.RestartAlt,
                            accent = status.diagnostic,
                            enabled = isConnected,
                            testTag = "action_ecu_reset_card",
                            onClick = onResetEcu,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5b. DME EDIABAS Tools Entry Card
            item {
                Surface(
                    onClick = onOpenEdiabasTools,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_ediabas_tools_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ediabas_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.ediabas_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open EDIABAS Tools",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 5b-2. Tool32 & INPA Suite Entry Card
            item {
                Surface(
                    onClick = onOpenTool32Inpa,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_tool32_inpa_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.ok.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(status.ok.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = status.ok,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tool32_inpa_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.tool32_inpa_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Tool32 and INPA Suite",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 5b-3. E-Sys / PSdZData Prep Entry Card
            item {
                Surface(
                    onClick = onOpenEsysPrep,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_esys_prep_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(status.warn.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = status.warn,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.esys_prep_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.esys_prep_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open E-Sys / PSdZData Prep",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 5b-2. Tool32 & INPA Suite Entry Card
            item {
                Surface(
                    onClick = onOpenTool32Inpa,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_tool32_inpa_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.ok.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(status.ok.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = status.ok,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tool32_inpa_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.tool32_inpa_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Tool32 and INPA Suite",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 5b-3. E-Sys / PSdZData Prep Entry Card
            item {
                Surface(
                    onClick = onOpenEsysPrep,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_esys_prep_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(status.warn.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = status.warn,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.esys_prep_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.esys_prep_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open E-Sys / PSdZData Prep",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 5c. ISTA+ Garage Remote Entry Card
            item {
                Surface(
                    onClick = onOpenIstaRemote,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("open_ista_remote_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, status.diagnostic.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(status.diagnostic.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LaptopWindows,
                                contentDescription = null,
                                tint = status.diagnostic,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ista_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.ista_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open ISTA+ Garage Remote",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 6. Vehicle / ECU Identification Readout Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "DME Identification",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        KeyValueRow("VIN", uiState.ecuInfo.vin)
                        KeyValueRow("Chassis", uiState.ecuInfo.chassis, monoValue = false)
                        KeyValueRow("DME Family", uiState.ecuInfo.dmeFamily, monoValue = false)
                        KeyValueRow("HWEL / HW ID", uiState.ecuInfo.hardwareId)
                        KeyValueRow("SWFL / Calibration", uiState.ecuInfo.softwareId)
                    }
                }
            }

            // 7. BimmerUtility Companion Integration Card
            item {
                val bu = uiState.bimmerUtilityStatus
                val hasLiveEnet = uiState.connectionState is ConnectionState.Connected &&
                    !(uiState.connectionState as ConnectionState.Connected).isSimulated
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("bimmerutility_companion_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SyncAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.bu_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                label = if (bu.isInstalled) {
                                    bu.versionName?.let { "v$it" } ?: "INSTALLED"
                                } else {
                                    "NOT FOUND"
                                },
                                dotColor = if (bu.isInstalled) status.ok else MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = if (bu.isInstalled) status.okContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow("Package", bu.packageName)
                        KeyValueRow(
                            "Deep Link Scheme",
                            if (bu.hasDeepLinkHandler) "bimmerutility:// (auth callback)" else "bimmerutility://"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.bu_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenBimmerUtility,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_bimmerutility_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        !bu.isInstalled -> stringResource(R.string.bu_btn_get)
                                        hasLiveEnet -> stringResource(R.string.bu_btn_release_open)
                                        else -> stringResource(R.string.bu_btn_open)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onCopyEcuId,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("copy_ecu_id_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.bu_btn_copy_id), maxLines = 1)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HeroHeaderCard(
    connectionState: ConnectionState,
    protocolName: String,
    onOpenSettings: () -> Unit
) {
    val status = BimmerTheme.status
    val (badgeLabel, badgeColor, badgeBg) = when (connectionState) {
        is ConnectionState.Connected -> {
            if (connectionState.isSimulated) {
                Triple("SIM BENCH", status.warn, status.warnContainer)
            } else {
                Triple("ENET LIVE", status.ok, status.okContainer)
            }
        }
        is ConnectionState.Scanning -> Triple("SCANNING", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
        is ConnectionState.Connecting -> Triple("CONNECTING", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
        is ConnectionState.Error -> Triple("LINK ERROR", status.critical, status.criticalContainer)
        ConnectionState.Disconnected -> Triple("OFFLINE", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color(0xFF0B0E14),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_dme_banner_1797864895121),
                    contentDescription = stringResource(R.string.hero_banner_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x660B0E14),
                                    Color(0xB30B0E14),
                                    Color(0xFA0B0E14)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = badgeLabel,
                        dotColor = badgeColor,
                        containerColor = badgeBg
                    )
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.btn_settings),
                            tint = Color(0xFFF1F5F9)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "BimmerFlash",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color(0xFFF8FAFC)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$protocolName • DME Map Flasher & Diagnostics",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
            MotorsportStripe()
        }
    }
}

@Composable
private fun EnetConnectionCard(
    uiState: FlasherUiState,
    ethernetInfo: EthernetInterfaceInfo,
    isBusy: Boolean,
    isConnected: Boolean,
    onScanEnet: () -> Unit,
    onOpenDirectIp: () -> Unit,
    onEnableSimulation: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshEthernet: () -> Unit
) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (ethernetInfo.isEthernetAvailable) Icons.Filled.SettingsEthernet else Icons.Filled.Cable,
                        contentDescription = null,
                        tint = if (ethernetInfo.isEthernetAvailable) status.ok else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ENET Interface",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Surface(
                    onClick = onRefreshEthernet,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("refresh_eth_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = if (ethernetInfo.isEthernetAvailable) ethernetInfo.interfaceName else "Check Link",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ethernetInfo.isEthernetAvailable) status.ok else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!isConnected && !isBusy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_enet_cable_guide_1797864915610),
                        contentDescription = stringResource(R.string.enet_cable_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Connect OBD-II ENET Cable",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Plug in via USB-C Ethernet adapter with ignition ON (KL15), then scan UDP 6811/13400 or connect by IP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (ethernetInfo.localIp != "—") {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Local IP: ${ethernetInfo.localIp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = status.ok
                            )
                        }
                    }
                }
            } else if (isBusy) {
                val statusMsg = when (val cs = uiState.connectionState) {
                    is ConnectionState.Scanning -> cs.message
                    is ConnectionState.Connecting -> "Opening ${cs.protocol.name} socket to ${cs.gatewayIp}…"
                    else -> "Connecting…"
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val conn = uiState.connectionState as ConnectionState.Connected
                KeyValueRow("Gateway", conn.gatewayIp)
                KeyValueRow("Protocol", "${conn.protocol.name} (TCP ${uiState.config.port})")
                KeyValueRow("Local Ethernet IP", ethernetInfo.localIp)
            }

            if (uiState.connectionState is ConnectionState.Error) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = status.critical,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = uiState.connectionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = status.critical,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("disconnect_button"),
                    border = BorderStroke(1.dp, status.critical.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.LinkOff,
                        contentDescription = null,
                        tint = status.critical,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_disconnect),
                        color = status.critical
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onScanEnet,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("scan_enet_button")
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_scan_enet), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenDirectIp,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("direct_ip_button")
                    ) {
                        Icon(Icons.Filled.SettingsEthernet, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_connect_ip), maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onEnableSimulation,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("enable_simulation_button"),
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = status.warn)
                ) {
                    Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Safety Simulation (No Car)")
                }
            }
        }
    }
}

@Composable
private fun ActionModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 96.dp).testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) accent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = if (enabled) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.9f else 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
