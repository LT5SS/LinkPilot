package com.linkpilot.app.diag

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    private const val MAX_MEMORY_ENTRIES = 300
    private const val MAX_LOG_FILE_BYTES = 512L * 1024L
    private const val LOG_DIR_NAME = "logs"
    private const val LOG_FILE_NAME = "linkpilot.log"
    private const val CRASH_FILE_NAME = "last_crash.log"

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    private var logFile: File? = null
    private var crashFile: File? = null
    private var crashHandlerInstalled = false

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val _hasCrashLog = MutableStateFlow(false)
    val hasCrashLog: StateFlow<Boolean> = _hasCrashLog.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            val dir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            logFile = File(dir, LOG_FILE_NAME)
            crashFile = File(dir, CRASH_FILE_NAME)

            val loaded = readTailEntries(logFile!!)
            _entries.value = loaded
            _hasCrashLog.value = crashFile!!.exists() && crashFile!!.length() > 0

            if (!crashHandlerInstalled) {
                val previous = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    runCatching { recordCrash(thread, throwable) }
                    previous?.uncaughtException(thread, throwable)
                }
                crashHandlerInstalled = true
            }
        }
    }

    fun i(tag: String, message: String) {
        Log.i("LinkPilot/$tag", message)
        append("I", tag, message)
    }

    fun w(tag: String, message: String) {
        Log.w("LinkPilot/$tag", message)
        append("W", tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val fullMsg = if (throwable != null) {
            "$message\n${throwable.stackTraceToString()}"
        } else {
            message
        }
        Log.e("LinkPilot/$tag", fullMsg)
        append("E", tag, fullMsg)
    }

    fun readLastCrash(): String? = synchronized(lock) {
        val f = crashFile ?: return null
        if (!f.exists() || f.length() == 0L) return null
        return runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun clearLastCrash() = synchronized(lock) {
        crashFile?.let { if (it.exists()) it.delete() }
        _hasCrashLog.value = false
    }

    fun clearLogs() = synchronized(lock) {
        logFile?.let { if (it.exists()) it.writeText("", Charsets.UTF_8) }
        _entries.value = emptyList()
    }

    private fun recordCrash(thread: Thread, throwable: Throwable) {
        val ts = synchronized(lock) { timeFormat.format(Date()) }
        val text = buildString {
            appendLine("Time: $ts")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("StackTrace:")
            append(throwable.stackTraceToString())
        }
        synchronized(lock) {
            crashFile?.writeText(text, Charsets.UTF_8)
            _hasCrashLog.value = true
        }
        append("F", "Crash", "Uncaught exception on ${thread.name}: ${throwable.message}\n${throwable.stackTraceToString()}")
    }

    private fun append(level: String, tag: String, message: String) {
        synchronized(lock) {
            val entry = LogEntry(
                timestamp = timeFormat.format(Date()),
                level = level,
                tag = tag,
                message = message
            )
            val next = ArrayList<LogEntry>(_entries.value.size + 1)
            next.addAll(_entries.value)
            next.add(entry)
            if (next.size > MAX_MEMORY_ENTRIES) {
                next.subList(0, next.size - MAX_MEMORY_ENTRIES).clear()
            }
            _entries.value = next

            val file = logFile ?: return
            runCatching {
                file.appendText(entry.formatLine() + "\n", Charsets.UTF_8)
                if (file.length() > MAX_LOG_FILE_BYTES) {
                    val content = file.readText(Charsets.UTF_8)
                    val trimmed = content.takeLast((MAX_LOG_FILE_BYTES / 2).toInt())
                    val firstNewline = trimmed.indexOf('\n')
                    file.writeText(
                        if (firstNewline >= 0) trimmed.substring(firstNewline + 1) else trimmed,
                        Charsets.UTF_8
                    )
                }
            }
        }
    }

    private fun readTailEntries(file: File): List<LogEntry> {
        if (!file.exists()) return emptyList()
        val lineRegex = Regex("""^\[([^\]]+)]\s+\[([^/]+)/([^\]]+)]\s?(.*)$""")
        val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        val parsed = mutableListOf<LogEntry>()
        for (line in lines.takeLast(MAX_MEMORY_ENTRIES)) {
            val m = lineRegex.matchEntire(line)
            if (m != null) {
                parsed.add(
                    LogEntry(
                        timestamp = m.groupValues[1],
                        level = m.groupValues[2],
                        tag = m.groupValues[3],
                        message = m.groupValues[4]
                    )
                )
            } else if (parsed.isNotEmpty()) {
                val last = parsed.removeAt(parsed.lastIndex)
                parsed.add(last.copy(message = last.message + "\n" + line))
            }
        }
        return parsed
    }
}
