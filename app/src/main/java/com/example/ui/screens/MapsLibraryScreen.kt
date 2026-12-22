package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.EcuMapEntity
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily

private enum class MapFilter(val label: String) {
    ALL("All"),
    STOCK("Stock Backups"),
    TUNES("Tunes")
}

@Composable
fun MapsLibraryScreen(
    maps: List<EcuMapEntity>,
    onImportBin: () -> Unit,
    onExportBin: (EcuMapEntity) -> Unit,
    onInspectHex: (EcuMapEntity) -> Unit,
    onFlashMap: (EcuMapEntity) -> Unit,
    onCompareMaps: (EcuMapEntity, EcuMapEntity) -> Unit,
    onShareMap: (EcuMapEntity) -> Unit,
    onDeleteMap: (EcuMapEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(MapFilter.ALL) }
    var compareBase by remember { mutableStateOf<EcuMapEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<EcuMapEntity?>(null) }

    val filtered = remember(maps, filter) {
        when (filter) {
            MapFilter.ALL -> maps
            MapFilter.STOCK -> maps.filter { it.isStockBackup }
            MapFilter.TUNES -> maps.filter { !it.isStockBackup }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ECU Map Library",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${maps.size} stored .bin file(s) • SHA-256 & CRC32 verified",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onImportBin,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("import_bin_button")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_import_bin))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Compare mode banner
            compareBase?.let { base ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CompareArrows, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Select another map to diff against ${base.name}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = { compareBase = null }) {
                            Text("Cancel")
                        }
                    }
                }
            }

            // Filter chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MapFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.empty_maps_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_maps_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = onImportBin,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import .bin File")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { map ->
                        MapItemCard(
                            map = map,
                            isCompareBase = compareBase?.id == map.id,
                            inCompareMode = compareBase != null,
                            onInspectHex = { onInspectHex(map) },
                            onFlash = { onFlashMap(map) },
                            onExport = { onExportBin(map) },
                            onCompareClick = {
                                val base = compareBase
                                if (base == null) {
                                    compareBase = map
                                } else if (base.id == map.id) {
                                    compareBase = null
                                } else {
                                    compareBase = null
                                    onCompareMaps(base, map)
                                }
                            },
                            onShare = { onShareMap(map) },
                            onDelete = { deleteCandidate = map }
                        )
                    }
                }
            }
        }
    }

    deleteCandidate?.let { victim ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete ECU Map?") },
            text = { Text("Remove \"${victim.name}\" and its stored binary file from this device?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMap(victim)
                        deleteCandidate = null
                    }
                ) {
                    Text("Delete", color = BimmerTheme.status.critical)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MapItemCard(
    map: EcuMapEntity,
    isCompareBase: Boolean,
    inCompareMode: Boolean,
    onInspectHex: () -> Unit,
    onFlash: () -> Unit,
    onExport: () -> Unit,
    onCompareClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val status = BimmerTheme.status
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("map_card_${map.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isCompareBase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        label = if (map.isStockBackup) "STOCK" else "TUNE",
                        dotColor = if (map.isStockBackup) status.ok else MaterialTheme.colorScheme.primary,
                        containerColor = if (map.isStockBackup) status.okContainer else MaterialTheme.colorScheme.primaryContainer
                    )
                    if (map.isSimulated) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            label = "SIM",
                            dotColor = status.warn,
                            containerColor = status.warnContainer
                        )
                    }
                }
                Row {
                    IconButton(onClick = onShare, modifier = Modifier.testTag("share_map_${map.id}")) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = stringResource(R.string.btn_share_bin),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_map_${map.id}")) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete map",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = map.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${map.dmeFamily} • ${formatTimestamp(map.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))
            KeyValueRow("Size", formatBytes(map.fileSizeBytes))
            KeyValueRow("CRC32 / Sum16", "${map.crc32Hex} / ${map.checksum16Hex}")
            KeyValueRow("SHA-256", "${map.sha256.take(16)}…${map.sha256.takeLast(6)}")
            if (map.vin != "—") {
                KeyValueRow("VIN", map.vin)
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onInspectHex,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hex_map_${map.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Filled.Hexagon, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hex", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCompareClick,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("diff_map_${map.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Filled.CompareArrows, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (inCompareMode && !isCompareBase) "Select" else "Diff", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = "Export .bin", modifier = Modifier.size(18.dp))
                }
                Button(
                    onClick = onFlash,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("flash_map_${map.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Flash", maxLines = 1)
                }
            }
        }
    }
}
