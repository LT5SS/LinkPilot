package com.linkpilot.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linkpilot.app.LinkPilotApp
import com.linkpilot.app.core.PresetRules
import com.linkpilot.app.core.RuleMatcher
import com.linkpilot.app.core.ShortLinkExpander
import com.linkpilot.app.core.TrackingCleaner
import com.linkpilot.app.data.ConfigStore
import com.linkpilot.app.data.EnrichedAppLink
import com.linkpilot.app.data.InstalledAppSummary
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.diag.DiagnosticsCollector
import com.linkpilot.app.diag.LogEntry
import com.linkpilot.app.model.AppBackupPayload
import com.linkpilot.app.model.AppProbeResult
import com.linkpilot.app.model.BackendMode
import com.linkpilot.app.model.DomainState
import com.linkpilot.app.model.LinkPilotConfig
import com.linkpilot.app.model.PipelinePreview
import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import com.linkpilot.app.privilege.PrivilegeStatus
import com.linkpilot.app.xposed.XposedEntry
import com.linkpilot.app.xposed.XposedStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString

enum class LinkFilter(val label: String) {
    ALL("全部"),
    ACTIVE("已接管"),
    UNVERIFIED("未验证"),
    DISABLED("已禁用"),
    CONFLICT("冲突")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LinkPilotApp
    private val pm = app.packageManager
    val configStore = app.configStore
    val privilegeManager = app.privilegeManager
    val repository = app.repository

    val privilegeStatus: StateFlow<PrivilegeStatus> = privilegeManager.status
    val config: StateFlow<LinkPilotConfig> = configStore.config
    val backendMode: StateFlow<BackendMode> = configStore.backendMode

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _appLinks = MutableStateFlow<List<EnrichedAppLink>>(emptyList())
    val appLinks: StateFlow<List<EnrichedAppLink>> = _appLinks.asStateFlow()

    private val _conflicts = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val conflicts: StateFlow<Map<String, List<String>>> = _conflicts.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _lastBackendUsed = MutableStateFlow("")
    val lastBackendUsed: StateFlow<String> = _lastBackendUsed.asStateFlow()

    private val _lastScanTimeMs = MutableStateFlow(0L)
    val lastScanTimeMs: StateFlow<Long> = _lastScanTimeMs.asStateFlow()

    private val _isFromCache = MutableStateFlow(false)
    val isFromCache: StateFlow<Boolean> = _isFromCache.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppSummary>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppSummary>> = _installedApps.asStateFlow()

    private val _browsers = MutableStateFlow<List<InstalledAppSummary>>(emptyList())
    val browsers: StateFlow<List<InstalledAppSummary>> = _browsers.asStateFlow()

    private val _isProbing = MutableStateFlow(false)
    val isProbing: StateFlow<Boolean> = _isProbing.asStateFlow()

    private val _probeResult = MutableStateFlow<AppProbeResult?>(null)
    val probeResult: StateFlow<AppProbeResult?> = _probeResult.asStateFlow()

    private val _isSimulating = MutableStateFlow(false)
    val isSimulating: StateFlow<Boolean> = _isSimulating.asStateFlow()

    private val _pipelinePreview = MutableStateFlow<PipelinePreview?>(null)
    val pipelinePreview: StateFlow<PipelinePreview?> = _pipelinePreview.asStateFlow()

    private val _lspActive = MutableStateFlow(XposedStatus.isLspActive(configStore))
    val lspActive: StateFlow<Boolean> = _lspActive.asStateFlow()

    private val _browserAliasEnabled = MutableStateFlow(isAliasEnabled(".BrowserRouterAlias"))
    val browserAliasEnabled: StateFlow<Boolean> = _browserAliasEnabled.asStateFlow()

    private val _shareAliasEnabled = MutableStateFlow(isAliasEnabled(".ShareRouterAlias"))
    val shareAliasEnabled: StateFlow<Boolean> = _shareAliasEnabled.asStateFlow()

    private val _currentDefaultBrowser = MutableStateFlow("")
    val currentDefaultBrowser: StateFlow<String> = _currentDefaultBrowser.asStateFlow()

    val onboardingCompleted: StateFlow<Boolean> = configStore.onboardingCompleted

    // Cross-tab rule draft when creating from Probe
    private val _draftRule = MutableStateFlow<RouteRule?>(null)
    val draftRule: StateFlow<RouteRule?> = _draftRule.asStateFlow()

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    val logEntries: StateFlow<List<LogEntry>> = AppLogger.entries
    val hasCrashLog: StateFlow<Boolean> = AppLogger.hasCrashLog

    private val _isGeneratingReport = MutableStateFlow(false)
    val isGeneratingReport: StateFlow<Boolean> = _isGeneratingReport.asStateFlow()

    private val _reportPreview = MutableStateFlow<String?>(null)
    val reportPreview: StateFlow<String?> = _reportPreview.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val cached = repository.loadCachedScan()
            if (cached != null && cached.items.isNotEmpty()) {
                _appLinks.value = cached.items
                _conflicts.value = cached.conflicts
                _lastBackendUsed.value = cached.backendUsed
                _lastScanTimeMs.value = cached.scannedAtEpochMs
                _isFromCache.value = true
            }

            val st = privilegeManager.refreshAll()
            _installedApps.value = repository.getInstalledApps()
            _browsers.value = repository.getInstalledBrowsers()
            _lspActive.value = XposedStatus.isLspActive(configStore)
            refreshDefaultBrowser()
            if (_appLinks.value.isEmpty() && st.hasPrivilege) {
                scanAppLinks()
            }
        }
    }

    fun refreshDefaultBrowser() {
        val pkg = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            val ri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    viewIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            ri?.activityInfo?.packageName.orEmpty()
        }.getOrDefault("")
        _currentDefaultBrowser.value = pkg
    }

    fun onResumeRefresh() {
        refreshDefaultBrowser()
        _lspActive.value = XposedStatus.isLspActive(configStore)
        _browserAliasEnabled.value = isAliasEnabled(".BrowserRouterAlias")
        _shareAliasEnabled.value = isAliasEnabled(".ShareRouterAlias")
    }

    fun completeOnboarding() {
        configStore.setOnboardingCompleted(true)
    }

    fun reopenOnboarding() {
        configStore.setOnboardingCompleted(false)
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index
    }

    fun refreshPrivileges() {
        viewModelScope.launch {
            val st = privilegeManager.refreshAll()
            _lspActive.value = XposedStatus.isLspActive(configStore)
            _browsers.value = repository.getInstalledBrowsers()
            _browserAliasEnabled.value = isAliasEnabled(".BrowserRouterAlias")
            _shareAliasEnabled.value = isAliasEnabled(".ShareRouterAlias")
            refreshDefaultBrowser()
            emitMessage(
                when {
                    st.activeBackend == "ROOT" -> "当前后端：Root"
                    st.activeBackend == "SHIZUKU" -> "当前后端：Shizuku"
                    else -> "未检测到可用的 Root / Shizuku 后端"
                }
            )
        }
    }

    fun setBackendMode(mode: BackendMode) {
        configStore.saveBackendMode(mode)
        privilegeManager.setBackendMode(mode)
    }

    fun requestShizukuPermission() {
        privilegeManager.shizukuExecutor.requestPermission()
    }

    fun scanAppLinks() {
        viewModelScope.launch {
            _isScanning.value = true
            _scanError.value = null
            val snapshot = repository.scanAll(userId = 0)
            _appLinks.value = snapshot.items
            _conflicts.value = snapshot.conflicts
            _lastBackendUsed.value = snapshot.backendUsed
            _lastScanTimeMs.value = snapshot.scannedAtEpochMs
            _isFromCache.value = snapshot.fromCache
            _scanError.value = snapshot.rawError
            _isScanning.value = false
            if (snapshot.rawError != null) {
                emitMessage("扫描失败：${snapshot.rawError}")
            } else {
                emitMessage("扫描完成：共 ${snapshot.items.size} 个应用，${snapshot.conflicts.size} 个域名冲突")
            }
        }
    }

    fun toggleAppLinksAllowed(packageName: String, allowed: Boolean) {
        viewModelScope.launch {
            // Optimistic UI update
            _appLinks.value = _appLinks.value.map { item ->
                if (item.record.packageName == packageName) {
                    item.copy(record = item.record.copy(linkHandlingAllowed = allowed))
                } else item
            }
            val res = repository.setAppLinksAllowed(packageName, allowed)
            if (res.isSuccess) {
                emitMessage("${if (allowed) "已开启" else "已关闭"} $packageName 的链接接管")
                scanAppLinksQuiet()
            } else {
                emitMessage("修改失败：${res.stderr.ifBlank { "exit=${res.exitCode}" }}")
                scanAppLinksQuiet()
            }
        }
    }

    fun toggleDomain(
        packageName: String,
        domain: String,
        selected: Boolean,
        currentState: DomainState
    ) {
        viewModelScope.launch {
            _appLinks.value = _appLinks.value.map { item ->
                if (item.record.packageName == packageName) {
                    val updatedDomains = item.record.domains.map { d ->
                        if (d.domain == domain) {
                            d.copy(userSelected = selected)
                        } else d
                    }
                    item.copy(record = item.record.copy(domains = updatedDomains))
                } else item
            }
            val res = repository.setDomainSelected(packageName, domain, selected, currentState)
            if (res.isSuccess) {
                emitMessage("${if (selected) "已启用" else "已禁用"} $domain → $packageName")
                scanAppLinksQuiet()
            } else {
                emitMessage("修改失败：${res.stderr.ifBlank { "exit=${res.exitCode}" }}")
                scanAppLinksQuiet()
            }
        }
    }

    fun switchDomainOwner(domain: String, newOwnerPkg: String) {
        viewModelScope.launch {
            val competing = _conflicts.value[domain.lowercase()].orEmpty()
            val res = repository.switchDomainOwner(domain, newOwnerPkg, competing)
            if (res.isSuccess) {
                emitMessage("已将 $domain 的接管权切换给 $newOwnerPkg")
                scanAppLinksQuiet()
            } else {
                emitMessage("切换失败：${res.stderr.ifBlank { "exit=${res.exitCode}" }}")
            }
        }
    }

    private suspend fun scanAppLinksQuiet() {
        val snapshot = repository.scanAll(userId = 0)
        if (snapshot.rawError == null) {
            _appLinks.value = snapshot.items
            _conflicts.value = snapshot.conflicts
            _lastBackendUsed.value = snapshot.backendUsed
            _lastScanTimeMs.value = snapshot.scannedAtEpochMs
            _isFromCache.value = false
        }
    }

    fun updateConfig(transform: (LinkPilotConfig) -> LinkPilotConfig) {
        val updated = transform(configStore.getConfigSnapshot())
        configStore.saveConfig(updated)
    }

    fun upsertRule(rule: RouteRule) {
        updateConfig { cfg ->
            val exists = cfg.rules.any { it.id == rule.id }
            val next = if (exists) {
                cfg.rules.map { if (it.id == rule.id) rule else it }
            } else {
                cfg.rules + rule
            }
            cfg.copy(rules = next.sortedBy { it.priority })
        }
        emitMessage("规则已保存：${rule.name}")
    }

    fun toggleRuleEnabled(ruleId: String, enabled: Boolean) {
        updateConfig { cfg ->
            cfg.copy(rules = cfg.rules.map { if (it.id == ruleId) it.copy(enabled = enabled) else it })
        }
    }

    fun deleteRule(ruleId: String) {
        updateConfig { cfg ->
            cfg.copy(rules = cfg.rules.filterNot { it.id == ruleId })
        }
        emitMessage("已删除规则")
    }

    fun importPresetRules() {
        updateConfig { cfg ->
            val existingIds = cfg.rules.map { it.id }.toSet()
            val toAdd = PresetRules.defaults().filterNot { it.id in existingIds }
            cfg.copy(rules = (cfg.rules + toAdd).sortedBy { it.priority })
        }
        emitMessage("已导入示例规则")
    }

    fun openRuleEditorFromDraft(rule: RouteRule) {
        _draftRule.value = rule
        _selectedTab.value = 1
    }

    fun consumeDraftRule() {
        _draftRule.value = null
    }

    fun probeApp(packageName: String) {
        viewModelScope.launch {
            _isProbing.value = true
            _probeResult.value = repository.probeApp(packageName)
            _isProbing.value = false
        }
    }

    fun simulateUrl(rawInput: String, sourcePackage: String) {
        val extracted = TrackingCleaner.extractFirstUrl(rawInput) ?: rawInput.trim()
        if (extracted.isBlank()) {
            emitMessage("请输入有效网址")
            return
        }
        viewModelScope.launch {
            _isSimulating.value = true
            val cfg = configStore.getConfigSnapshot()
            val notes = mutableListOf<String>()

            var expandedUrl = extracted
            var didExpand = false
            val preMatch = RuleMatcher.match(extracted, sourcePackage.ifBlank { null }, cfg.rules)
            val shouldExpand = (preMatch?.rule?.expandShortLink == true || cfg.globalExpandShortLinks) &&
                ShortLinkExpander.isShortLink(extracted)
            if (shouldExpand) {
                val res = ShortLinkExpander.expand(extracted)
                if (res.expanded) {
                    expandedUrl = res.finalUrl
                    didExpand = true
                    notes.add("短链已展开（${res.hops} 跳）")
                } else if (res.error != null) {
                    notes.add("短链展开失败：${res.error}")
                }
            }

            val match = RuleMatcher.match(expandedUrl, sourcePackage.ifBlank { null }, cfg.rules)
            val candidateUrl = match?.rewrittenUrl ?: expandedUrl

            val cleanEnabled = if (match != null) match.rule.cleanTrackingParams else cfg.globalCleanTracking
            val cleanRes = if (cleanEnabled) {
                TrackingCleaner.clean(candidateUrl, cfg.extraTrackingParams)
            } else {
                TrackingCleaner.CleanResult(candidateUrl, emptyList())
            }

            val actionLabel: String
            val finalPkg: String
            val finalAct: String

            if (match != null) {
                when (match.effectiveAction) {
                    RouteAction.BLOCK -> {
                        actionLabel = "静默拦截"
                        finalPkg = ""
                        finalAct = ""
                    }
                    RouteAction.OPEN_IN_BROWSER -> {
                        actionLabel = "留在浏览器"
                        finalPkg = match.targetPackage.ifBlank { cfg.fallbackBrowserPackage }
                        finalAct = ""
                    }
                    RouteAction.OPEN_IN_APP -> {
                        actionLabel = buildString {
                            append("指定应用打开")
                            if (match.rule.forceRootLaunch) append(" (Root强拉)")
                            if (match.rule.sendAsShareText) append(" (分享文本)")
                        }
                        finalPkg = match.targetPackage
                        finalAct = match.targetActivity
                    }
                }
            } else {
                actionLabel = "未命中规则 → 兜底浏览器"
                finalPkg = cfg.fallbackBrowserPackage.ifBlank { "系统默认浏览器" }
                finalAct = ""
            }

            if (!cfg.enabled) notes.add("注意：全局静默路由当前处于关闭状态")
            if (match != null && match.rule.sourcePackages.isNotEmpty() && !_lspActive.value) {
                notes.add("提示：来源应用过滤需要 LSPosed 模块激活才能全局生效")
            }

            _pipelinePreview.value = PipelinePreview(
                originalUrl = extracted,
                expandedUrl = expandedUrl,
                didExpand = didExpand,
                cleanedUrl = cleanRes.cleanedUrl,
                strippedParams = cleanRes.strippedParams,
                matchedRule = match,
                finalUrl = cleanRes.cleanedUrl,
                finalActionLabel = actionLabel,
                finalTargetPackage = finalPkg,
                finalTargetActivity = finalAct,
                notes = notes
            )
            _isSimulating.value = false
        }
    }

    fun testLaunchUrl(rawUrl: String, sourcePackage: String) {
        val url = TrackingCleaner.extractFirstUrl(rawUrl) ?: rawUrl.trim()
        if (url.isBlank()) return
        val intent = Intent(XposedEntry.ACTION_ROUTE).apply {
            component = ComponentName(app.packageName, XposedEntry.ROUTER_ACTIVITY)
            putExtra(XposedEntry.EXTRA_ORIGINAL_URL, url)
            if (sourcePackage.isNotBlank()) {
                putExtra(XposedEntry.EXTRA_SOURCE_PKG, sourcePackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure { emitMessage("启动测试失败：${it.message}") }
    }

    fun setAliasEnabled(aliasClassName: String, enabled: Boolean) {
        val cn = ComponentName(app.packageName, "${app.packageName}$aliasClassName")
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        pm.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP)
        if (aliasClassName == ".BrowserRouterAlias") _browserAliasEnabled.value = enabled
        if (aliasClassName == ".ShareRouterAlias") _shareAliasEnabled.value = enabled
        emitMessage("${if (enabled) "已开启" else "已关闭"}入口组件")
    }

    private fun isAliasEnabled(aliasClassName: String): Boolean {
        val cn = ComponentName(app.packageName, "${app.packageName}$aliasClassName")
        val state = pm.getComponentEnabledSetting(cn)
        return state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun createBackupJson(): String {
        val payload = repository.buildBackupPayload(configStore.getConfigSnapshot(), _appLinks.value)
        return ConfigStore.json.encodeToString(payload)
    }

    fun restoreFromBackupJson(jsonText: String) {
        viewModelScope.launch {
            val payload = runCatching {
                ConfigStore.json.decodeFromString<AppBackupPayload>(jsonText)
            }.getOrElse { err ->
                emitMessage("备份文件解析失败：${err.message}")
                return@launch
            }
            configStore.saveConfig(payload.config)
            if (payload.appLinks.isNotEmpty() && privilegeStatus.value.hasPrivilege) {
                val (ok, fail) = repository.restoreAppLinksBackup(payload.appLinks)
                emitMessage("恢复完成：规则已导入，App Links 成功 $ok / 失败 $fail")
                scanAppLinksQuiet()
            } else {
                emitMessage("规则配置已恢复（未连接权限后端，跳过 App Links 写入）")
            }
        }
    }

    fun openUrlInBrowser(url: String) {
        runCatching {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(i)
        }
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }

    suspend fun buildReportTextSuspend(): String {
        return DiagnosticsCollector.collectFullReport(
            context = app,
            configStore = configStore,
            privilegeManager = privilegeManager,
            lspActive = _lspActive.value,
            browserAliasEnabled = _browserAliasEnabled.value,
            shareAliasEnabled = _shareAliasEnabled.value
        )
    }

    fun generateDiagnosticReport() {
        if (_isGeneratingReport.value) return
        viewModelScope.launch {
            _isGeneratingReport.value = true
            try {
                _reportPreview.value = buildReportTextSuspend()
            } catch (t: Throwable) {
                AppLogger.e("Diag", "Failed to build report", t)
                emitMessage("生成报告失败：${t.message}")
            } finally {
                _isGeneratingReport.value = false
            }
        }
    }

    fun dismissReportPreview() {
        _reportPreview.value = null
    }

    fun clearDiagnosticLogs() {
        AppLogger.clearLogs()
        AppLogger.clearLastCrash()
        emitMessage("已清空应用日志与崩溃记录")
    }

    fun shareDiagnosticReport(context: Context) {
        if (_isGeneratingReport.value) return
        viewModelScope.launch {
            _isGeneratingReport.value = true
            try {
                val reportText = _reportPreview.value ?: buildReportTextSuspend()
                val file = DiagnosticsCollector.writeShareableReportFile(context, reportText)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "LinkPilot 诊断报告")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "分享诊断报告").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            } catch (t: Throwable) {
                AppLogger.e("Diag", "Share report failed", t)
                emitMessage("分享失败：${t.message}")
            } finally {
                _isGeneratingReport.value = false
            }
        }
    }
}
