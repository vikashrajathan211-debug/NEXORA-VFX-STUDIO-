package com.example.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

object TimecodeUtil {

    fun formatSmpte(timeMs: Long, fps: Int): String {
        val safeFps = fps.coerceIn(1, 120)
        val clampedMs = timeMs.coerceAtLeast(0L)
        val totalSeconds = clampedMs / 1000L
        val msRemainder = clampedMs % 1000L
        val frame = ((msRemainder * safeFps) / 1000L).coerceIn(0L, (safeFps - 1).toLong())
        val seconds = totalSeconds % 60L
        val minutes = (totalSeconds / 60L) % 60L
        val hours = totalSeconds / 3600L
        return String.format(Locale.US, "%02d:%02d:%02d:%02d", hours, minutes, seconds, frame)
    }

    fun formatShort(timeMs: Long): String {
        val clampedMs = timeMs.coerceAtLeast(0L)
        val totalSeconds = clampedMs / 1000L
        val tenths = (clampedMs % 1000L) / 100L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatRulerTick(timeMs: Long): String {
        val clampedMs = timeMs.coerceAtLeast(0L)
        val totalSeconds = clampedMs / 1000L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        val ms = clampedMs % 1000L
        return if (ms == 0L) {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, ms / 100L)
        }
    }

    fun frameDurationMs(fps: Int): Long {
        val safeFps = fps.coerceIn(1, 120)
        return (1000.0 / safeFps).roundToLong().coerceAtLeast(8L)
    }

    fun snapToFrame(timeMs: Long, fps: Int): Long {
        val safeFps = fps.coerceIn(1, 120)
        val frameSize = 1000.0 / safeFps
        val frameIndex = floor((timeMs.coerceAtLeast(0L) + frameSize * 0.5) / frameSize)
        return (frameIndex * frameSize).roundToLong().coerceAtLeast(0L)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun linearToDb(gain: Float): String {
        if (gain <= 0.001f) return "-∞ dB"
        val db = 20.0 * kotlin.math.log10(gain.toDouble())
        return if (abs(db) < 0.05) "0.0 dB" else String.format(Locale.US, "%+.1f dB", db)
    }
}
