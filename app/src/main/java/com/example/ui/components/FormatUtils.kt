package com.example.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val seconds = ms / 1000.0
    return if (seconds >= 60.0) {
        val m = (seconds / 60).toInt()
        val s = (seconds % 60).toInt()
        String.format(Locale.US, "%dm %02ds", m, s)
    } else {
        String.format(Locale.US, "%.1fs", seconds)
    }
}

fun formatSpeed(bps: Long): String {
    if (bps <= 0L) return "—"
    return if (bps >= 1024L) {
        String.format(Locale.US, "%.1f KB/s", bps / 1024.0)
    } else {
        "$bps B/s"
    }
}

fun formatTimestamp(ms: Long): String =
    SimpleDateFormat("MMM d, HH:mm:ss", Locale.US).format(Date(ms))
