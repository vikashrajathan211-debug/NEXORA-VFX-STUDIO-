package com.example.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val tag: String) {
    DEBUG("DBG"),
    INFO("INF"),
    WARN("WRN"),
    ERROR("ERR"),
}

data class LogEntry(
    val timestampMs: Long,
    val formattedTime: String,
    val level: LogLevel,
    val subsystem: String,
    val message: String,
)

object NexoraLogger {
    private const val MAX_ENTRIES = 250
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun d(subsystem: String, message: String) = record(LogLevel.DEBUG, subsystem, message, null)
    fun i(subsystem: String, message: String) = record(LogLevel.INFO, subsystem, message, null)
    fun w(subsystem: String, message: String, throwable: Throwable? = null) = record(LogLevel.WARN, subsystem, message, throwable)
    fun e(subsystem: String, message: String, throwable: Throwable? = null) = record(LogLevel.ERROR, subsystem, message, throwable)

    private fun record(level: LogLevel, subsystem: String, message: String, throwable: Throwable?) {
        val now = System.currentTimeMillis()
        val fullMsg = if (throwable != null) "$message (${throwable.javaClass.simpleName}: ${throwable.message})" else message
        val formatted = synchronized(lock) { timeFormat.format(Date(now)) }
        val entry = LogEntry(now, formatted, level, subsystem, fullMsg)
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
            buffer.addLast(entry)
            _entries.value = buffer.toList()
        }
        val androidTag = "Nexora/$subsystem"
        runCatching {
            when (level) {
                LogLevel.DEBUG -> Log.d(androidTag, fullMsg)
                LogLevel.INFO -> Log.i(androidTag, fullMsg)
                LogLevel.WARN -> Log.w(androidTag, fullMsg, throwable)
                LogLevel.ERROR -> Log.e(androidTag, fullMsg, throwable)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }
}
