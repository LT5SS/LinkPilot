package com.linkpilot.app.diag

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.linkpilot.app.BuildConfig
import com.linkpilot.app.data.ConfigStore
import com.linkpilot.app.privilege.PrivilegeManager
import com.linkpilot.app.privilege.RootExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticsCollector {

    suspend fun collectFullReport(
        context: Context,
        configStore: ConfigStore,
        privilegeManager: PrivilegeManager,
        lspActive: Boolean,
        browserAliasEnabled: Boolean,
        shareAliasEnabled: Boolean
    ): String = withContext(Dispatchers.IO) {
        val status = privilegeManager.refreshAll()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        val romVersion = buildRomSummary(privilegeManager, status.hasPrivilege)
        val defaultBrowser = resolveCurrentDefaultBrowser(context)
        val config = configStore.getConfigSnapshot()

        val configSummary = buildString {
            appendLine("enabled=${config.enabled}, globalCleanTracking=${config.globalCleanTracking}, globalExpandShortLinks=${config.globalExpandShortLinks}")
            appendLine("fallbackBrowserPackage=${config.fallbackBrowserPackage.ifBlank { "(auto)" }}")
            appendLine("worldReadablePrefs=${configStore.isWorldReadable}")
            appendLine("extraTrackingParams=${config.extraTrackingParams}")
            appendLine("rules (${config.rules.size}):")
            config.rules.sortedBy { it.priority }.forEach { r ->
                appendLine(
                    "  - [P${r.priority}][${if (r.enabled) "ON" else "OFF"}] ${r.name} | " +
                        "src=${r.sourcePackages} | host=${r.hostPattern} | regex=${r.urlRegex} | " +
                        "action=${r.action} | target=${r.targetPackage}/${r.targetActivity} | " +
                        "rewrite=${r.rewriteUrlTemplate} | root=${r.forceRootLaunch} | share=${r.sendAsShareText}"
                )
            }
        }.trimEnd()

        val lspLogs = if (status.rootAvailable) {
            val cmd = "f=\$(ls -t /data/adb/lspd/log/modules_*.log 2>/dev/null | head -n 1); " +
                "if [ -n \"\$f\" ]; then echo \"[file: \$f]\"; grep -i 'LinkPilot' \"\$f\" | tail -n 120; " +
                "else v=\$(ls -t /data/adb/lspd/log/verbose_*.log 2>/dev/null | head -n 1); " +
                "if [ -n \"\$v\" ]; then echo \"[file: \$v]\"; grep -i 'LinkPilot' \"\$v\" | tail -n 120; " +
                "else echo '(未找到 /data/adb/lspd/log/*.log)'; fi; fi"
            val res = RootExecutor.exec(cmd, timeoutSeconds = 10)
            if (res.stdout.isNotBlank()) res.stdout else res.stderr
        } else {
            "(需要 Root 权限读取 /data/adb/lspd/log)"
        }

        val logcat = if (status.hasPrivilege) {
            val cmd = "logcat -d -t 500 -v time | grep -iE 'LinkPilot|LSPosed|Xposed|ActivityStarter|DomainVerification' | tail -n 200"
            val res = privilegeManager.exec(cmd)
            if (res.stdout.isNotBlank()) res.stdout else res.stderr.ifBlank { "(无匹配 logcat 记录)" }
        } else {
            runCatching {
                val p = ProcessBuilder("logcat", "-d", "-t", "200", "-v", "time").start()
                p.inputStream.bufferedReader().use { it.readText() }
            }.getOrDefault("(无权限读取系统 logcat)")
        }

        val privilegeSummary = "active=${status.activeBackend}, mode=${status.backendMode}, " +
            "root=${status.rootAvailable}, shizukuRunning=${status.shizukuRunning}, shizukuGranted=${status.shizukuGranted}"

        val snapshot = DiagnosticSnapshot(
            generatedAt = now,
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceSummary = "${Build.MANUFACTURER} / ${Build.BRAND} / ${Build.MODEL}",
            androidVersion = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, patch=${Build.VERSION.SECURITY_PATCH})",
            romVersion = romVersion,
            privilegeSummary = privilegeSummary,
            lspStatus = if (lspActive) "已激活 (worldReadable=${configStore.isWorldReadable})" else "未激活",
            defaultBrowser = defaultBrowser,
            aliasStatus = "BrowserRouterAlias=$browserAliasEnabled, ShareRouterAlias=$shareAliasEnabled",
            configSummary = configSummary,
            lastCrash = AppLogger.readLastCrash(),
            lspModuleLogs = lspLogs,
            systemLogcat = logcat,
            appLogs = AppLogger.entries.value
        )
        DiagnosticFormatter.formatReport(snapshot)
    }

    fun writeShareableReportFile(context: Context, reportText: String): File {
        val dir = File(context.cacheDir, "reports")
        if (!dir.exists()) dir.mkdirs()
        // Keep only recent report files
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "linkpilot_report_$stamp.txt")
        file.writeText(reportText, Charsets.UTF_8)
        return file
    }

    private suspend fun buildRomSummary(privilegeManager: PrivilegeManager, hasPrivilege: Boolean): String {
        val base = "Display=${Build.DISPLAY}, Fingerprint=${Build.FINGERPRINT}"
        if (!hasPrivilege) return base
        val cmd = "echo \"oplusrom=\$(getprop ro.build.version.oplusrom)\"; " +
            "echo \"display_id=\$(getprop ro.build.display.id)\"; " +
            "echo \"market=\$(getprop ro.vendor.oplus.market.name)\""
        val res = privilegeManager.exec(cmd)
        return if (res.isSuccess && res.stdout.isNotBlank()) {
            base + "\n" + res.stdout.trim()
        } else {
            base
        }
    }

    private fun resolveCurrentDefaultBrowser(context: Context): String {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            val ri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            ri?.activityInfo?.packageName ?: "(未设置或解析失败)"
        }.getOrElse { "(解析异常: ${it.message})" }
    }
}
