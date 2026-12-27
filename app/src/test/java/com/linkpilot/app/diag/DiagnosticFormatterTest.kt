package com.linkpilot.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticFormatterTest {

    @Test
    fun formatsAllSectionsWithCrashPresent() {
        val snapshot = DiagnosticSnapshot(
            generatedAt = "2026-12-27 17:05:00",
            appVersion = "1.0.1 (2)",
            deviceSummary = "OnePlus / OnePlus / PKG110",
            androidVersion = "15 (SDK 35, patch=2026-12-01)",
            romVersion = "oplusrom=V15.0",
            privilegeSummary = "active=ROOT, root=true",
            lspStatus = "已激活",
            defaultBrowser = "com.android.chrome",
            aliasStatus = "BrowserRouterAlias=true, ShareRouterAlias=true",
            configSummary = "rules (1): chrome-github",
            lastCrash = "java.lang.IllegalStateException: boom",
            lspModuleLogs = "[LinkPilot] Hooked ActivityStarter.execute() successfully",
            systemLogcat = "12-27 17:04:59.000 I LinkPilot/App: started",
            appLogs = listOf(
                LogEntry("2026-12-27 17:04:59.000", "I", "App", "LinkPilot v1.0.1 started")
            )
        )

        val report = DiagnosticFormatter.formatReport(snapshot)
        assertTrue(report.contains("=== 设备与系统 ==="))
        assertTrue(report.contains("=== 权限与引擎 ==="))
        assertTrue(report.contains("=== 路由配置摘要 ==="))
        assertTrue(report.contains("=== 上次崩溃记录 ==="))
        assertTrue(report.contains("java.lang.IllegalStateException: boom"))
        assertTrue(report.contains("=== LSPosed 模块日志 ==="))
        assertTrue(report.contains("=== 系统 Logcat 片段 ==="))
        assertTrue(report.contains("=== 应用内运行日志 (1 条) ==="))
        assertTrue(report.contains("[I/App] LinkPilot v1.0.1 started"))
    }

    @Test
    fun formatsEmptyCrashSectionCleanly() {
        val snapshot = DiagnosticSnapshot(
            generatedAt = "2026-12-27 17:05:00",
            appVersion = "1.0.1 (2)",
            deviceSummary = "OnePlus",
            androidVersion = "15",
            romVersion = "ColorOS 15",
            privilegeSummary = "active=NONE",
            lspStatus = "未激活",
            defaultBrowser = "com.android.chrome",
            aliasStatus = "all true",
            configSummary = "",
            lastCrash = null,
            lspModuleLogs = "",
            systemLogcat = "",
            appLogs = emptyList()
        )
        val report = DiagnosticFormatter.formatReport(snapshot)
        assertTrue(report.contains("(无崩溃记录)"))
        assertTrue(report.contains("(未采集到 LSPosed 日志)"))
        assertTrue(report.contains("(暂无应用内日志)"))
    }

    @Test
    fun trimsOversizedLogsFromTailPreservingNewestLines() {
        val head = "OLD_LINE_" + "A".repeat(100)
        val tail = "NEWEST_LINE_END"
        val raw = "$head\n$tail"
        val trimmed = DiagnosticFormatter.trimLogText(raw, maxChars = 40)

        assertFalse(trimmed.contains("OLD_LINE_"))
        assertTrue(trimmed.contains("已截断"))
        assertTrue(trimmed.endsWith(tail))
    }

    @Test
    fun truncatesInlineStrings() {
        assertEquals("hello world", DiagnosticFormatter.truncateInline("hello\nworld", 50))
        assertTrue(DiagnosticFormatter.truncateInline("x".repeat(300), 20).endsWith("..."))
    }
}
