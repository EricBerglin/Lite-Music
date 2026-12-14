package com.bilipure.music.core.util

import java.util.Locale

object Formatters {
    fun formatTimeMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        return formatDurationSec(totalSec)
    }

    fun formatDurationSec(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun parseBiliDuration(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        raw.toIntOrNull()?.let { return it }
        val parts = raw.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    fun formatPlayCount(count: Long): String {
        return when {
            count >= 100_000_000L -> String.format(Locale.US, "%.1f亿", count / 100_000_000.0)
            count >= 10_000L -> String.format(Locale.US, "%.1f万", count / 10_000.0)
            count > 0L -> count.toString()
            else -> ""
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
