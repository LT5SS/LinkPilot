package com.linkpilot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkpilot.app.core.PresetRules
import com.linkpilot.app.data.InstalledAppSummary
import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import com.linkpilot.app.ui.theme.StatusAmber
import com.linkpilot.app.ui.theme.StatusBlue
import com.linkpilot.app.ui.theme.StatusGreen
import com.linkpilot.app.ui.theme.StatusRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(viewModel: MainViewModel) {
    val config by viewModel.config.collectAsState()
    val lspActive by viewModel.lspActive.collectAsState()
    val currentDefaultBrowser by viewModel.currentDefaultBrowser.collectAsState()
    val context = LocalContext.current
    val isDefaultSelf = currentDefaultBrowser == context.packageName
    val installedApps by viewModel.installedApps.collectAsState()
    val draftRule by viewModel.draftRule.collectAsState()

    var editingRule by remember { mutableStateOf<RouteRule?>(null) }

    LaunchedEffect(draftRule) {
        draftRule?.let {
            editingRule = it
            viewModel.consumeDraftRule()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("静默路由", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = when {
                                lspActive && isDefaultSelf -> "双模式均已启用（可把默认浏览器改回 Chrome）"
                                lspActive -> "模式 B · LSPosed 系统级接管已激活"
                                isDefaultSelf -> "模式 A · 静默默认浏览器模式生效中"
                                else -> "未启用拦截模式（可在权限设置开启）"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (lspActive || isDefaultSelf) StatusGreen else StatusAmber
                        )
                    }
                },
                actions = {
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { enabled ->
                            viewModel.updateConfig { it.copy(enabled = enabled) }
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRule = RouteRule(
                        id = PresetRules.newId(),
                        name = "",
                        priority = ((config.rules.maxOfOrNull { it.priority } ?: 0) + 10)
                    )
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建规则")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Surface(
                color = if (lspActive || isDefaultSelf) StatusGreen.copy(alpha = 0.12f) else StatusAmber.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = when {
                            lspActive && isDefaultSelf ->
                                "LSPosed 系统级 + 默认浏览器双生效（建议把默认浏览器改回 Chrome 以缩短跳转路径）。"
                            lspActive ->
                                "模式 B · LSPosed 系统级静默拦截已激活：不占默认浏览器，支持按来源 App 区分策略。"
                            isDefaultSelf ->
                                "模式 A · 静默默认浏览器模式生效中：免重启无弹窗转发，未命中自动交回兜底浏览器。"
                            else ->
                                "两种拦截模式均未启用：可在「权限设置」设为默认浏览器（免重启）或启用 LSPosed（需重启），也可通过分享菜单转发。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                AssistChip(
                    onClick = { viewModel.importPresetRules() },
                    label = { Text("导入示例规则") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            if (config.rules.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
                    Text("还没有路由规则，点击右下角 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(config.rules.sortedBy { it.priority }, key = { it.id }) { rule ->
                        RuleCard(
                            rule = rule,
                            onToggle = { viewModel.toggleRuleEnabled(rule.id, it) },
                            onEdit = { editingRule = rule },
                            onDelete = { viewModel.deleteRule(rule.id) }
                        )
                    }
                }
            }
        }
    }

    editingRule?.let { rule ->
        RuleEditorDialog(
            initialRule = rule,
            installedApps = installedApps,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                viewModel.upsertRule(updated)
                editingRule = null
            }
        )
    }
}

@Composable
private fun RuleCard(
    rule: RouteRule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val (actionLabel, actionColor) = when (rule.action) {
        RouteAction.OPEN_IN_BROWSER -> "留在浏览器" to StatusBlue
        RouteAction.OPEN_IN_APP -> "指定应用" to StatusGreen
        RouteAction.BLOCK -> "静默拦截" to StatusRed
    }

    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                StatusPill("P${rule.priority}", MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                StatusPill(actionLabel, actionColor)
                if (rule.forceRootLaunch) {
                    Spacer(Modifier.width(6.dp))
                    StatusPill("Root强拉", StatusAmber)
                }
                if (rule.sendAsShareText) {
                    Spacer(Modifier.width(6.dp))
                    StatusPill("分享模式", StatusBlue)
                }
                Spacer(Modifier.weight(1f))
                Switch(checked = rule.enabled, onCheckedChange = onToggle)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = rule.name.ifBlank { "未命名规则" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (rule.sourcePackages.isNotEmpty()) {
                Text(
                    text = "来源：${rule.sourcePackages.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (rule.hostPattern.isNotBlank()) {
                Text(
                    text = "域名：${rule.hostPattern}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (rule.urlRegex.isNotBlank()) {
                Text(
                    text = "正则：${rule.urlRegex}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (rule.rewriteUrlTemplate.isNotBlank()) {
                Text(
                    text = "改写：${rule.rewriteUrlTemplate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when {
                        rule.action == RouteAction.BLOCK -> "直接丢弃该跳转请求"
                        rule.targetPackage.isBlank() && rule.action == RouteAction.OPEN_IN_BROWSER -> "目标：默认兜底浏览器"
                        rule.targetActivity.isNotBlank() -> "目标：${rule.targetPackage}/${rule.targetActivity.substringAfterLast('.')}"
                        rule.targetPackage.isNotBlank() -> "目标：${rule.targetPackage}"
                        else -> "目标：未指定"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = StatusRed, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun RuleEditorDialog(
    initialRule: RouteRule,
    installedApps: List<InstalledAppSummary>,
    onDismiss: () -> Unit,
    onSave: (RouteRule) -> Unit
) {
    var name by remember { mutableStateOf(initialRule.name) }
    var priorityText by remember { mutableStateOf(initialRule.priority.toString()) }
    var sourcePackages by remember { mutableStateOf(initialRule.sourcePackages) }
    var hostPattern by remember { mutableStateOf(initialRule.hostPattern) }
    var urlRegex by remember { mutableStateOf(initialRule.urlRegex) }
    var rewriteTemplate by remember { mutableStateOf(initialRule.rewriteUrlTemplate) }
    var action by remember { mutableStateOf(initialRule.action) }
    var targetPackage by remember { mutableStateOf(initialRule.targetPackage) }
    var targetActivity by remember { mutableStateOf(initialRule.targetActivity) }
    var expandShort by remember { mutableStateOf(initialRule.expandShortLink) }
    var cleanTracking by remember { mutableStateOf(initialRule.cleanTrackingParams) }
    var forceRoot by remember { mutableStateOf(initialRule.forceRootLaunch) }
    var sendAsShare by remember { mutableStateOf(initialRule.sendAsShareText) }

    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRule.name.isBlank()) "新建路由规则" else "编辑路由规则") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priorityText,
                    onValueChange = { priorityText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("优先级（数字越小越优先）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showSourcePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (sourcePackages.isEmpty()) {
                            "来源应用：全部（点此限定，仅 LSPosed 生效）"
                        } else {
                            "来源：${sourcePackages.joinToString(", ")}"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedTextField(
                    value = hostPattern,
                    onValueChange = { hostPattern = it },
                    label = { Text("域名匹配（支持 *.example.com，逗号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = urlRegex,
                    onValueChange = { urlRegex = it },
                    label = { Text("URL 正则（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rewriteTemplate,
                    onValueChange = { rewriteTemplate = it },
                    label = { Text("URL 改写模板（支持 \$1、{url}、{host}、{path}）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("动作类型", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = action == RouteAction.OPEN_IN_APP,
                        onClick = { action = RouteAction.OPEN_IN_APP },
                        label = { Text("指定应用") }
                    )
                    FilterChip(
                        selected = action == RouteAction.OPEN_IN_BROWSER,
                        onClick = { action = RouteAction.OPEN_IN_BROWSER },
                        label = { Text("留在浏览器") }
                    )
                    FilterChip(
                        selected = action == RouteAction.BLOCK,
                        onClick = { action = RouteAction.BLOCK },
                        label = { Text("静默拦截") }
                    )
                }

                if (action != RouteAction.BLOCK) {
                    OutlinedButton(
                        onClick = { showTargetPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (targetPackage.isBlank()) {
                                if (action == RouteAction.OPEN_IN_BROWSER) "目标浏览器：默认兜底浏览器"
                                else "选择目标应用"
                            } else "目标包名：$targetPackage",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedTextField(
                        value = targetPackage,
                        onValueChange = { targetPackage = it },
                        label = { Text("目标包名（也可手动输入）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (action == RouteAction.OPEN_IN_APP) {
                        OutlinedTextField(
                            value = targetActivity,
                            onValueChange = { targetActivity = it },
                            label = { Text("目标 Activity 类名（可选，配合 Root 强拉）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ToggleRow("命中时展开短链", expandShort) { expandShort = it }
                ToggleRow("清理追踪参数", cleanTracking) { cleanTracking = it }
                if (action == RouteAction.OPEN_IN_APP) {
                    ToggleRow("Root 强拉未导出页面 (am start)", forceRoot) { forceRoot = it }
                    ToggleRow("转为分享文本 (ACTION_SEND) 发送", sendAsShare) { sendAsShare = it }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val saved = initialRule.copy(
                        name = name.trim().ifBlank { hostPattern.trim().ifBlank { "未命名规则" } },
                        priority = priorityText.toIntOrNull() ?: 100,
                        sourcePackages = sourcePackages,
                        hostPattern = hostPattern.trim(),
                        urlRegex = urlRegex.trim(),
                        rewriteUrlTemplate = rewriteTemplate.trim(),
                        action = action,
                        targetPackage = targetPackage.trim(),
                        targetActivity = targetActivity.trim(),
                        expandShortLink = expandShort,
                        cleanTrackingParams = cleanTracking,
                        forceRootLaunch = forceRoot,
                        sendAsShareText = sendAsShare
                    )
                    onSave(saved)
                }
            ) {
                Text("保存")
            }
        }
    )

    if (showSourcePicker) {
        MultiAppPickerDialog(
            title = "选择来源应用",
            apps = installedApps,
            selectedPackages = sourcePackages,
            onDismiss = { showSourcePicker = false },
            onConfirm = { sourcePackages = it }
        )
    }

    if (showTargetPicker) {
        SingleAppPickerDialog(
            title = "选择目标应用",
            apps = installedApps,
            selectedPackage = targetPackage,
            onDismiss = { showTargetPicker = false },
            onSelect = { targetPackage = it }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
