package com.linkpilot.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.linkpilot.app.core.AppLinksParser
import com.linkpilot.app.core.DumpsysProbeParser
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.model.ActivityEntry
import com.linkpilot.app.model.AppBackupPayload
import com.linkpilot.app.model.AppLinkBackupEntry
import com.linkpilot.app.model.AppLinkRecord
import com.linkpilot.app.model.AppProbeResult
import com.linkpilot.app.model.CachedScanSnapshot
import com.linkpilot.app.model.DomainState
import com.linkpilot.app.model.LinkPilotConfig
import com.linkpilot.app.privilege.PrivilegeManager
import com.linkpilot.app.privilege.ShellResult
import com.linkpilot.app.privilege.shellQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

data class EnrichedAppLink(
    val record: AppLinkRecord,
    val label: String,
    val isSystemApp: Boolean
)

data class InstalledAppSummary(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

data class ScanSnapshot(
    val items: List<EnrichedAppLink>,
    val conflicts: Map<String, List<String>>,
    val backendUsed: String,
    val scannedAtEpochMs: Long = System.currentTimeMillis(),
    val fromCache: Boolean = false,
    val rawError: String? = null
)

class AppLinksRepository(
    private val context: Context,
    private val privilegeManager: PrivilegeManager
) {
    private val pm: PackageManager = context.packageManager
    private val cacheFile: File get() = File(context.filesDir, "scan_cache.json")

    suspend fun loadCachedScan(): ScanSnapshot? = withContext(Dispatchers.IO) {
        val f = cacheFile
        if (!f.exists() || f.length() == 0L) return@withContext null
        val cached = runCatching {
            val raw = f.readText(Charsets.UTF_8)
            ConfigStore.json.decodeFromString<CachedScanSnapshot>(raw)
        }.getOrNull() ?: return@withContext null
        if (cached.records.isEmpty()) return@withContext null

        val appInfoMap = queryInstalledAppMap()
        val conflicts = AppLinksParser.computeConflicts(cached.records)
        val enriched = enrichRecords(cached.records, appInfoMap)
        AppLogger.i("Scan", "Loaded ${enriched.size} cached apps (scannedAt=${cached.scannedAtEpochMs})")
        ScanSnapshot(
            items = enriched,
            conflicts = conflicts,
            backendUsed = cached.backendUsed,
            scannedAtEpochMs = cached.scannedAtEpochMs,
            fromCache = true
        )
    }

    private fun saveScanCache(records: List<AppLinkRecord>, backendUsed: String, scannedAtMs: Long) {
        runCatching {
            val payload = CachedScanSnapshot(
                scannedAtEpochMs = scannedAtMs,
                backendUsed = backendUsed,
                records = records
            )
            val tmp = File(context.filesDir, "scan_cache.json.tmp")
            tmp.writeText(ConfigStore.json.encodeToString(payload), Charsets.UTF_8)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(ConfigStore.json.encodeToString(payload), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun enrichRecords(
        records: List<AppLinkRecord>,
        appInfoMap: Map<String, ApplicationInfo>
    ): List<EnrichedAppLink> {
        return records.map { record ->
            val info = appInfoMap[record.packageName]
            val label = info?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: record.packageName
            val isSys = info != null && (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            EnrichedAppLink(record = record, label = label, isSystemApp = isSys)
        }.sortedWith(
            compareBy<EnrichedAppLink> { it.isSystemApp }
                .thenBy { it.label.lowercase() }
        )
    }

    suspend fun scanAll(userId: Int = 0): ScanSnapshot = withContext(Dispatchers.IO) {
        val result = privilegeManager.exec("pm get-app-links --user $userId")
        if (!result.isSuccess || result.stdout.isBlank()) {
            val err = result.stderr.ifBlank { "未获取到输出（exit=${result.exitCode}）" }
            AppLogger.w("Scan", "pm get-app-links failed: $err")
            return@withContext ScanSnapshot(
                items = emptyList(),
                conflicts = emptyMap(),
                backendUsed = result.backendUsed,
                rawError = err
            )
        }

        val parsed = AppLinksParser.parse(result.stdout, targetUserId = userId)
        val conflicts = AppLinksParser.computeConflicts(parsed)
        val appInfoMap = queryInstalledAppMap()
        val enriched = enrichRecords(parsed, appInfoMap)
        val now = System.currentTimeMillis()
        saveScanCache(parsed, result.backendUsed, now)

        AppLogger.i("Scan", "Parsed ${enriched.size} apps, ${conflicts.size} conflicts (backend=${result.backendUsed})")
        ScanSnapshot(
            items = enriched,
            conflicts = conflicts,
            backendUsed = result.backendUsed,
            scannedAtEpochMs = now,
            fromCache = false
        )
    }

    suspend fun setAppLinksAllowed(packageName: String, allowed: Boolean, userId: Int = 0): ShellResult {
        val cmd = "pm set-app-links-allowed --user $userId --package ${shellQuote(packageName)} $allowed"
        return privilegeManager.exec(cmd)
    }

    suspend fun setDomainSelected(
        packageName: String,
        domain: String,
        selected: Boolean,
        currentState: DomainState = DomainState.NONE,
        userId: Int = 0
    ): ShellResult {
        val cmd = if (selected) {
            "pm set-app-links-allowed --user $userId --package ${shellQuote(packageName)} true; " +
                "pm set-app-links-user-selection --user $userId --package ${shellQuote(packageName)} true ${shellQuote(domain)}"
        } else {
            val resetState = if (currentState == DomainState.VERIFIED || currentState == DomainState.APPROVED) {
                "pm set-app-links --package ${shellQuote(packageName)} 0 ${shellQuote(domain)}; "
            } else {
                ""
            }
            resetState +
                "pm set-app-links-user-selection --user $userId --package ${shellQuote(packageName)} false ${shellQuote(domain)}"
        }
        return privilegeManager.exec(cmd)
    }

    suspend fun switchDomainOwner(
        domain: String,
        newOwnerPkg: String,
        conflictingPackages: List<String>,
        userId: Int = 0
    ): ShellResult {
        val others = conflictingPackages.filter { it != newOwnerPkg }
        val cmds = mutableListOf<String>()
        for (old in others) {
            cmds.add("pm set-app-links --package ${shellQuote(old)} 0 ${shellQuote(domain)}")
            cmds.add("pm set-app-links-user-selection --user $userId --package ${shellQuote(old)} false ${shellQuote(domain)}")
        }
        cmds.add("pm set-app-links-allowed --user $userId --package ${shellQuote(newOwnerPkg)} true")
        cmds.add("pm set-app-links-user-selection --user $userId --package ${shellQuote(newOwnerPkg)} true ${shellQuote(domain)}")
        return privilegeManager.exec(cmds.joinToString("; "))
    }

    suspend fun probeApp(packageName: String): AppProbeResult = withContext(Dispatchers.IO) {
        val dumpsysResult = privilegeManager.exec("dumpsys package ${shellQuote(packageName)}")
        val parsed = if (dumpsysResult.isSuccess && dumpsysResult.stdout.isNotBlank()) {
            DumpsysProbeParser.parse(packageName, dumpsysResult.stdout)
        } else {
            AppProbeResult(packageName = packageName, usedPrivilegedDumpsys = false)
        }

        val activities = runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
            }
            pkgInfo.activities.orEmpty().map { ai ->
                ActivityEntry(
                    className = ai.name,
                    exported = ai.exported,
                    label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault("")
                )
            }.sortedWith(compareByDescending<ActivityEntry> { it.exported }.thenBy { it.className })
        }.getOrDefault(emptyList())

        val sendActivities = parsed.sendActivities.toMutableSet()
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                `package` = packageName
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(sendIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(sendIntent, 0)
            }
            resolved.forEach { sendActivities.add(it.activityInfo.name) }
        }

        AppLogger.i("Probe", "$packageName: dumpsys=${parsed.usedPrivilegedDumpsys}, hosts=${parsed.webHosts.size}, schemes=${parsed.customSchemes.size}, send=${sendActivities.isNotEmpty()}, acts=${activities.size}")
        parsed.copy(
            supportsSendText = sendActivities.isNotEmpty(),
            sendActivities = sendActivities.toList().sorted(),
            activities = activities
        )
    }

    suspend fun getInstalledApps(): List<InstalledAppSummary> = withContext(Dispatchers.IO) {
        queryInstalledAppMap().values.map { info ->
            val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: info.packageName
            val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            InstalledAppSummary(
                packageName = info.packageName,
                label = label,
                isSystemApp = isSys
            )
        }.sortedWith(compareBy<InstalledAppSummary> { it.isSystemApp }.thenBy { it.label.lowercase() })
    }

    suspend fun getInstalledBrowsers(): List<InstalledAppSummary> = withContext(Dispatchers.IO) {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                viewIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(viewIntent, PackageManager.MATCH_ALL)
        }
        resolved
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    InstalledAppSummary(
                        packageName = pkg,
                        label = info.loadLabel(pm).toString().ifBlank { pkg },
                        isSystemApp = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
    }

    fun buildBackupPayload(
        config: LinkPilotConfig,
        records: List<EnrichedAppLink>
    ): AppBackupPayload {
        val entries = records.map { item ->
            val r = item.record
            AppLinkBackupEntry(
                packageName = r.packageName,
                linkHandlingAllowed = r.linkHandlingAllowed,
                enabledDomains = r.domains.filter { it.userSelected }.map { it.domain },
                disabledDomains = r.domains.filter { it.userDisabled }.map { it.domain }
            )
        }
        return AppBackupPayload(
            version = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            config = config,
            appLinks = entries
        )
    }

    suspend fun restoreAppLinksBackup(entries: List<AppLinkBackupEntry>, userId: Int = 0): Pair<Int, Int> {
        var success = 0
        var failed = 0
        for (entry in entries) {
            val cmds = mutableListOf<String>()
            cmds.add("pm set-app-links-allowed --user $userId --package ${shellQuote(entry.packageName)} ${entry.linkHandlingAllowed}")
            for (d in entry.enabledDomains) {
                cmds.add("pm set-app-links-user-selection --user $userId --package ${shellQuote(entry.packageName)} true ${shellQuote(d)}")
            }
            for (d in entry.disabledDomains) {
                cmds.add("pm set-app-links-user-selection --user $userId --package ${shellQuote(entry.packageName)} false ${shellQuote(d)}")
            }
            val res = privilegeManager.exec(cmds.joinToString("; "))
            if (res.isSuccess) success++ else failed++
        }
        AppLogger.i("Backup", "Restored app links: ok=$success, failed=$failed")
        return Pair(success, failed)
    }

    private fun queryInstalledAppMap(): Map<String, ApplicationInfo> {
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        return list.associateBy { it.packageName }
    }
}
