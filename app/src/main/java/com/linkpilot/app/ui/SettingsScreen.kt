package com.linkpilot.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkpilot.app.model.BackendMode
import com.linkpilot.app.ui.theme.StatusAmber
import com.linkpilot.app.ui.theme.StatusGreen
import com.linkpilot.app.ui.theme.StatusRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportReport: () -> Unit,
    onShareReport: () -> Unit
) {
    val context = LocalContext.current
    val privilege by viewModel.privilegeStatus.collectAsState()
    val backendMode by viewModel.backendMode.collectAsState()
    val lspActive by viewModel.lspActive.collectAsState()
    val config by viewModel.config.collectAsState()
    val browsers by viewModel.browsers.collectAsState()
    val browserAliasEnabled by viewModel.browserAliasEnabled.collectAsState()
    val shareAliasEnabled by viewModel.shareAliasEnabled.collectAsState()
    val currentDefaultBrowser by viewModel.currentDefaultBrowser.collectAsState()
    val isDefaultSelf = currentDefaultBrowser == context.packageName
    val logEntries by viewModel.logEntries.collectAsState()
    val hasCrashLog by viewModel.hasCrashLog.collectAsState()
    val isGeneratingReport by viewModel.isGeneratingReport.collectAsState()
    val reportPreview by viewModel.reportPreview.collectAsState()

    var showBrowserPicker by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("权限与设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            actions = {
                IconButton(onClick = { viewModel.refreshPrivileges() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新状态")
                }
            }
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Privilege Status Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("权限后端状态", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                    StatusItemRow(
                        title = "Root (su)",
                        statusText = if (privilege.rootAvailable) "已可用" else "未授权/不可用",
                        color = if (privilege.rootAvailable) StatusGreen else StatusRed
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val txt = when {
                                privilege.shizukuRunning && privilege.shizukuGranted -> "运行中 · 已授权"
                                privilege.shizukuRunning -> "运行中 · 未授权"
                                else -> "未运行"
                            }
                            val clr = when {
                                privilege.shizukuRunning && privilege.shizukuGranted -> StatusGreen
                                privilege.shizukuRunning -> StatusAmber
                                else -> StatusRed
                            }
                            StatusPill(txt, clr)
                        }
                        if (privilege.shizukuRunning && !privilege.shizukuGranted) {
                            Button(onClick = { viewModel.requestShizukuPermission() }) {
                                Text("授权")
                            }
                        }
                    }

                    StatusItemRow(
                        title = "LSPosed 模块",
                        statusText = if (lspActive) "已激活" else "未激活",
                        color = if (lspActive) StatusGreen else StatusAmber
                    )
                    if (!lspActive) {
                        Text(
                            "如需系统级零弹窗拦截与「按来源 App 区分策略」：请在 LSPosed 管理器中启用「链控 LinkPilot」，勾选作用域「系统框架 (android)」，然后重启手机。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text("优先使用的权限后端", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = backendMode == BackendMode.AUTO,
                            onClick = { viewModel.setBackendMode(BackendMode.AUTO) },
                            label = { Text("自动") }
                        )
                        FilterChip(
                            selected = backendMode == BackendMode.ROOT,
                            onClick = { viewModel.setBackendMode(BackendMode.ROOT) },
                            label = { Text("仅 Root") }
                        )
                        FilterChip(
                            selected = backendMode == BackendMode.SHIZUKU,
                            onClick = { viewModel.setBackendMode(BackendMode.SHIZUKU) },
                            label = { Text("仅 Shizuku") }
                        )
                    }
                }
            }

            // Dual routing mode description & fallback browser card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("双路由工作模式说明", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("模式 A：静默默认浏览器", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            if (isDefaultSelf) "当前生效中" else "未设为默认浏览器",
                            if (isDefaultSelf) StatusGreen else StatusAmber
                        )
                    }
                    Text(
                        "免重启、免 LSPosed，设为系统默认浏览器即可无弹窗转发。命中规则直达目标 App，未命中自动交给下方「兜底真浏览器」。局限：不支持按来源 App 区分策略。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("模式 B：LSPosed 系统框架", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            if (lspActive) "已激活" else "未激活 · 需重启",
                            if (lspActive) StatusGreen else StatusAmber
                        )
                    }
                    Text(
                        "不占用默认浏览器位置，直接在系统框架 ActivityStarter 层拦截，支持「按来源 App 区分策略」（例如只在 Chrome 里点 GitHub 不跳 App）。启用模块勾选「系统框架 (android)」后重启生效；生效后建议把默认浏览器改回 Chrome。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val currentLabel = browsers.firstOrNull { it.packageName == config.fallbackBrowserPackage }?.label
                        ?: config.fallbackBrowserPackage.ifBlank { "自动选择（Chrome / Via 等）" }
                    OutlinedButton(
                        onClick = { showBrowserPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "兜底真浏览器：$currentLabel",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("打开系统「默认应用」设置")
                    }
                    TextButton(
                        onClick = { viewModel.reopenOnboarding() },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("重新打开快速上手指南")
                    }
                }
            }

            // Global Routing Settings Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("全局路由选项", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    SettingSwitchRow(
                        title = "启用静默路由引擎",
                        subtitle = "关闭后所有规则与全局清理均暂停生效",
                        checked = config.enabled,
                        onCheckedChange = { checked -> viewModel.updateConfig { it.copy(enabled = checked) } }
                    )
                    SettingSwitchRow(
                        title = "全局清理追踪参数",
                        subtitle = "自动去除 utm_*、spm_id_from、vd_source、fbclid 等",
                        checked = config.globalCleanTracking,
                        onCheckedChange = { checked -> viewModel.updateConfig { it.copy(globalCleanTracking = checked) } }
                    )
                    SettingSwitchRow(
                        title = "全局展开短链接",
                        subtitle = "自动还原 b23.tv、t.co、xhslink.com 等短链",
                        checked = config.globalExpandShortLinks,
                        onCheckedChange = { checked -> viewModel.updateConfig { it.copy(globalExpandShortLinks = checked) } }
                    )
                    SettingSwitchRow(
                        title = "作为可选默认浏览器出现",
                        subtitle = "未开 LSPosed 时使用（静默转发，不弹窗）",
                        checked = browserAliasEnabled,
                        onCheckedChange = { viewModel.setAliasEnabled(".BrowserRouterAlias", it) }
                    )
                    SettingSwitchRow(
                        title = "显示在系统分享菜单",
                        subtitle = "可在微信/微博内置浏览器点「分享 → 链控转发」",
                        checked = shareAliasEnabled,
                        onCheckedChange = { viewModel.setAliasEnabled(".ShareRouterAlias", it) }
                    )
                }
            }

            // Local Backup & Restore Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("本地备份与恢复", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "将当前全机的链接打开方式与路由配置导出为本地 JSON 文件，方便刷机或重装后一键恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导出备份")
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导入恢复")
                        }
                    }
                }
            }

            // Diagnostics & Error Report Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("诊断日志与错误报告", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill("${logEntries.size} 条", if (hasCrashLog) StatusRed else StatusGreen)
                    }
                    if (hasCrashLog) {
                        StatusPill("检测到上次崩溃记录，导出报告将一并附带", StatusRed)
                    }
                    Text(
                        "自动记录 Shell 命令、路由流水与崩溃堆栈；导出报告时会同时抓取设备信息、LSPosed 模块日志与系统 Logcat。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showLogDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("查看日志")
                        }
                        OutlinedButton(
                            onClick = { viewModel.generateDiagnosticReport() },
                            enabled = !isGeneratingReport,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isGeneratingReport) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("预览报告")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onExportReport,
                            enabled = !isGeneratingReport,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导出 .txt")
                        }
                        OutlinedButton(
                            onClick = onShareReport,
                            enabled = !isGeneratingReport,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("直接分享")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showBrowserPicker) {
        SingleAppPickerDialog(
            title = "选择兜底真浏览器",
            apps = browsers,
            selectedPackage = config.fallbackBrowserPackage,
            onDismiss = { showBrowserPicker = false },
            onSelect = { pkg ->
                viewModel.updateConfig { it.copy(fallbackBrowserPackage = pkg) }
                viewModel.emitMessage("已设置兜底浏览器")
            }
        )
    }

    if (showLogDialog) {
        val logText = remember(logEntries) {
            if (logEntries.isEmpty()) "(暂无应用内日志)"
            else logEntries.joinToString("\n") { it.formatLine() }
        }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("应用内运行日志 (${logEntries.size})") },
            text = {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = logText,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearDiagnosticLogs() }) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("清空")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        copyTextToClipboard(context, "LinkPilot Logs", logText)
                        viewModel.emitMessage("日志已复制到剪贴板")
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制")
                    }
                    TextButton(onClick = { showLogDialog = false }) { Text("关闭") }
                }
            }
        )
    }

    reportPreview?.let { text ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissReportPreview() },
            title = { Text("诊断报告预览") },
            text = {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    copyTextToClipboard(context, "LinkPilot Report", text)
                    viewModel.emitMessage("报告已复制到剪贴板")
                }) {
                    Text("复制")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onShareReport()
                        viewModel.dismissReportPreview()
                    }) { Text("分享") }
                    TextButton(onClick = {
                        onExportReport()
                        viewModel.dismissReportPreview()
                    }) { Text("导出") }
                    TextButton(onClick = { viewModel.dismissReportPreview() }) { Text("关闭") }
                }
            }
        )
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun StatusItemRow(
    title: String,
    statusText: String,
    color: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        StatusPill(statusText, color)
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
