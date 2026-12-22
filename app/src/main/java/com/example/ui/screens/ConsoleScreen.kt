package com.example.ui.screens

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.protocol.ConsoleFrame
import com.example.protocol.FrameDirection
import com.example.ui.theme.BimmerTheme
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ConsoleFilter(val label: String) {
    ALL("All"),
    TX_RX("TX / RX"),
    ERR("Errors")
}

@Composable
fun ConsoleScreen(
    frames: List<ConsoleFrame>,
    onSendRaw: (String) -> Unit,
    onClearConsole: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var commandText by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ConsoleFilter.ALL) }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    val filtered = remember(frames, filter) {
        when (filter) {
            ConsoleFilter.ALL -> frames
            ConsoleFilter.TX_RX -> frames.filter { it.direction == FrameDirection.TX || it.direction == FrameDirection.RX }
            ConsoleFilter.ERR -> frames.filter { it.direction == FrameDirection.ERR }
        }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.animateScrollToItem(filtered.lastIndex)
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("UDS / HSFZ Console", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${frames.size} frame(s) captured",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(
                        onClick = {
                            val dump = frames.joinToString("\n") {
                                "${timeFmt.format(Date(it.timestampMs))} [${it.direction}/${it.protocolTag}] ${it.hexPayload} — ${it.annotation}"
                            }
                            clipboard.setText(AnnotatedString(dump))
                            onShowMessage("Console trace copied")
                        },
                        modifier = Modifier.testTag("copy_console_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy trace")
                    }
                    IconButton(
                        onClick = onClearConsole,
                        modifier = Modifier.testTag("clear_console_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear console")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConsoleFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Console trace surface
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No frames matching filter",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { frame ->
                            ConsoleFrameRow(frame = frame, timeStr = timeFmt.format(Date(frame.timestampMs)))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick UDS Preset Chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "TesterPresent" to "3E 00",
                    "Read VIN" to "22 F1 90",
                    "Voltage" to "22 F4 42",
                    "Read DTC" to "19 02 FF",
                    "Ext Session" to "10 03"
                ).forEach { (label, hex) ->
                    AssistChip(
                        onClick = { onSendRaw(hex) },
                        label = { Text("$label ($hex)", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Raw Hex UDS Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    label = { Text("Raw UDS Hex (e.g. 22 F4 42)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier.weight(1f).testTag("raw_uds_input")
                )
                Button(
                    onClick = {
                        onSendRaw(commandText)
                        commandText = ""
                    },
                    modifier = Modifier.heightIn(min = 52.dp).testTag("send_raw_uds_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send frame", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ConsoleFrameRow(frame: ConsoleFrame, timeStr: String) {
    val status = BimmerTheme.status
    val dirColor = when (frame.direction) {
        FrameDirection.TX -> MaterialTheme.colorScheme.primary
        FrameDirection.RX -> status.ok
        FrameDirection.ERR -> status.critical
        FrameDirection.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${frame.direction.name} • ${frame.protocolTag}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = dirColor
            )
            Text(
                text = timeStr,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = frame.hexPayload,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = frame.annotation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
