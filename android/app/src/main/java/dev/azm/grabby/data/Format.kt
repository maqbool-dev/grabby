package dev.azm.grabby.data

import java.util.Locale

/** Byte, rate and duration formatting, matching the design's "12.4 MB" style. */
object Fmt {
    fun bytes(value: Long): String {
        if (value <= 0) return "—"
        val kb = value / 1024.0
        val mb = kb / 1024.0
        return when {
            mb < 0.1 -> String.format(Locale.US, "%.0f KB", kb)
            mb < 100 -> String.format(Locale.US, "%.1f MB", mb)
            mb < 1024 -> String.format(Locale.US, "%.0f MB", mb)
            else -> String.format(Locale.US, "%.1f GB", mb / 1024)
        }
    }

    /** Both sides in the same unit: "4.7 / 12.4 MB", "162 / 228 MB". */
    fun progress(done: Long, total: Long): String {
        if (total <= 0) return bytes(done)
        val totalText = bytes(total)
        val unit = totalText.substringAfter(' ')
        val divisor = when (unit) { "KB" -> 1024.0; "GB" -> 1024.0 * 1024 * 1024; else -> 1024.0 * 1024 }
        val d = done / divisor
        val doneText = if (unit == "MB" && total / divisor >= 100 || unit == "KB")
            String.format(Locale.US, "%.0f", d) else String.format(Locale.US, "%.1f", d)
        return "$doneText / $totalText"
    }

    fun rate(bytesPerSec: Double): String =
        if (bytesPerSec <= 0) "" else String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_000_000)

    fun duration(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun eta(seconds: Long): String =
        if (seconds <= 0) "" else duration(seconds.toInt()) + " left"

    /** "just now", "4 min ago", "2 h ago" — for the clipboard card. */
    fun ago(millis: Long): String {
        val s = ((System.currentTimeMillis() - millis) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "just now"
            s < 3600 -> "${s / 60} min ago"
            s < 86400 -> "${s / 3600} h ago"
            else -> "${s / 86400} d ago"
        }
    }
}
