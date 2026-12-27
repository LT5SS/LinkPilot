package com.linkpilot.app.diag

data class LogEntry(
    val timestamp: String,
    val level: String,
    val tag: String,
    val message: String
) {
    fun formatLine(): String = "[$timestamp] [$level/$tag] $message"
}

data class DiagnosticSnapshot(
    val generatedAt: String,
    val appVersion: String,
    val deviceSummary: String,
    val androidVersion: String,
    val romVersion: String,
    val privilegeSummary: String,
    val lspStatus: String,
    val defaultBrowser: String,
    val aliasStatus: String,
    val configSummary: String,
    val lastCrash: String?,
    val lspModuleLogs: String,
    val systemLogcat: String,
    val appLogs: List<LogEntry>
)

object DiagnosticFormatter {

    fun formatReport(snapshot: DiagnosticSnapshot): String = buildString {
        appendLine("LinkPilot (链控) 诊断报告")
        appendLine("生成时间: ${snapshot.generatedAt}")
        appendLine("应用版本: ${snapshot.appVersion}")
        appendLine()

        appendLine("=== 设备与系统 ===")
        appendLine("机型: ${snapshot.deviceSummary}")
        appendLine("Android: ${snapshot.androidVersion}")
        appendLine("ROM / 系统构建: ${snapshot.romVersion}")
        appendLine()

        appendLine("=== 权限与引擎 ===")
        appendLine("权限后端: ${snapshot.privilegeSummary}")
        appendLine("LSPosed 模块: ${snapshot.lspStatus}")
        appendLine("当前默认浏览器: ${snapshot.defaultBrowser}")
        appendLine("入口组件状态: ${snapshot.aliasStatus}")
        appendLine()

        appendLine("=== 路由配置摘要 ===")
        appendLine(snapshot.configSummary.ifBlank { "(空)" })
        appendLine()

        appendLine("=== 上次崩溃记录 ===")
        if (snapshot.lastCrash.isNullOrBlank()) {
            appendLine("(无崩溃记录)")
        } else {
            appendLine(trimLogText(snapshot.lastCrash, maxChars = 16_000))
        }
        appendLine()

        appendLine("=== LSPosed 模块日志 ===")
        if (snapshot.lspModuleLogs.isBlank()) {
            appendLine("(未采集到 LSPosed 日志)")
        } else {
            appendLine(trimLogText(snapshot.lspModuleLogs, maxChars = 24_000))
        }
        appendLine()

        appendLine("=== 系统 Logcat 片段 ===")
        if (snapshot.systemLogcat.isBlank()) {
            appendLine("(未采集到 Logcat 日志)")
        } else {
            appendLine(trimLogText(snapshot.systemLogcat, maxChars = 32_000))
        }
        appendLine()

        appendLine("=== 应用内运行日志 (${snapshot.appLogs.size} 条) ===")
        if (snapshot.appLogs.isEmpty()) {
            appendLine("(暂无应用内日志)")
        } else {
            val joined = snapshot.appLogs.joinToString("\n") { it.formatLine() }
            appendLine(trimLogText(joined, maxChars = 32_000))
        }
    }

    fun trimLogText(raw: String, maxChars: Int = 32_000): String {
        val text = raw.trimEnd()
        if (text.length <= maxChars) return text
        val omitted = text.length - maxChars
        return "... [已截断前 $omitted 个字符，仅保留最新内容] ...\n" + text.takeLast(maxChars)
    }

    fun truncateInline(raw: String, maxChars: Int = 240): String {
        val singleLine = raw.replace('\n', ' ').replace('\r', ' ').trim()
        return if (singleLine.length <= maxChars) singleLine
        else singleLine.take(maxChars) + "..."
    }
}
