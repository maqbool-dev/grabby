package dev.azm.grabby.data

import java.util.Locale

/** Byte and duration formatting shared by every screen. */
object Fmt {
    fun bytes(value: Long): String {
        if (value <= 0) return "—"
        val kb = value / 1024.0
        // Anything under a megabyte rounded to "0 MB", which read as broken.
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024
        return if (mb >= 1024) String.format(Locale.US, "%.1f GB", mb / 1024)
        else String.format(Locale.US, "%.0f MB", mb)
    }

    fun speed(bytesPerSec: Double): String =
        if (bytesPerSec <= 0) "" else bytes(bytesPerSec.toLong()) + "/s"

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
}
