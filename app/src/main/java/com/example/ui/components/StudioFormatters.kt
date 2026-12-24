package com.example.ui.components

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

fun formatTimeMsPrecise(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val mins = clamped / 60_000L
    val secs = (clamped % 60_000L) / 1_000L
    val tenths = (clamped % 1_000L) / 100L
    return String.format(Locale.US, "%d:%02d.%d", mins, secs, tenths)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", kb)
    }
}

fun formatTimestampShort(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.US)
    return sdf.format(Date(timestamp.seconds * 1000L))
}
