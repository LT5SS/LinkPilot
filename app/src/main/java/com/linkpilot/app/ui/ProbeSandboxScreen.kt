package com.linkpilot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkpilot.app.core.PresetRules
import com.linkpilot.app.model.AppProbeResult
import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import com.linkpilot.app.ui.theme.StatusAmber
import com.linkpilot.app.ui.theme.StatusBlue
import com.linkpilot.app.ui.theme.StatusGreen
import com.linkpilot.app.ui.theme.StatusSlate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProbeSandboxScreen(viewModel: MainViewModel) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Probe, 1 = Sandbox
    val installedApps by viewModel.installedApps.collectAsState()
    val probeResult by viewModel.probeResult.collectAsState()
    val isProbing by viewModel.isProbing.collectAsState()
    val isSimulating by viewModel.isSimulating.collectAsState()
    val preview by viewModel.pipelinePreview.collectAsState()

    var selectedPkg by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("探针与测试", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                if (mode == 0 && selectedPkg != null) {
                    IconButton(onClick = { selectedPkg = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回列表")
                    }
                }
            }
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            SegmentedButton(
                selected = mode == 0,
                onClick = { mode = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text("应用探针") }
            SegmentedButton(
                selected = mode == 1,
                onClick = { mode = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) { Text("链接沙盒") }
        }

        if (mode == 0) {
            if (selectedPkg == null) {
                var query by remember { mutableStateOf("") }
                val focusManager = LocalFocusManager.current
                BackHandler(enabled = query.isNotEmpty()) {
                    query = ""
                    focusManager.clearFocus()
                }
                val filtered = remember(installedApps, query) {
                    val q = query.trim().lowercase()
                    installedApps.filter {
                        if (q.isEmpty()) !it.isSystemApp
                        else it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索任意应用探测 Scheme / Activity") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = {
                                query = ""
                                focusManager.clearFocus()
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "清除搜索")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPkg = app.packageName
                                    viewModel.probeApp(app.packageName)
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                AppIconImage(app.packageName, app.label, size = 38.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill("探测", StatusBlue)
                            }
                        }
                    }
                }
            } else {
                BackHandler(enabled = true) {
                    selectedPkg = null
                }
                if (isProbing || probeResult?.packageName != selectedPkg) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator()
                    }
                } else {
                    probeResult?.let { result ->
                        ProbeDetailView(
                            result = result,
                            onCreateRule = { viewModel.openRuleEditorFromDraft(it) }
                        )
                    }
                }
            }
        } else {
            var testUrl by remember { mutableStateOf("https://b23.tv/") }
            var sourcePkg by remember { mutableStateOf("") }
            var showSourcePicker by remember { mutableStateOf(false) }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                OutlinedTextField(
                    value = testUrl,
                    onValueChange = { testUrl = it },
                    label = { Text("粘贴测试网址或包含链接的分享文案") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showSourcePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (sourcePkg.isBlank()) "模拟来源应用：未指定（点击选择）" else "模拟来源应用：$sourcePkg",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.simulateUrl(testUrl, sourcePkg) },
                        enabled = !isSimulating,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSimulating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("模拟解析")
                    }
                    OutlinedButton(
                        onClick = { viewModel.testLaunchUrl(testUrl, sourcePkg) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("实测拉起")
                    }
                }

                preview?.let { p ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text("解析流水线结果", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            PipelineRow("1. 原始链接", p.originalUrl)
                            if (p.didExpand) {
                                PipelineRow("2. 短链展开", p.expandedUrl)
                            }
                            if (p.strippedParams.isNotEmpty()) {
                                PipelineRow("3. 清理参数", "已移除：${p.strippedParams.joinToString(", ")}")
                            }
                            PipelineRow(
                                "4. 命中规则",
                                p.matchedRule?.let { "[P${it.rule.priority}] ${it.rule.name}" } ?: "未命中规则"
                            )
                            HorizontalDivider()
                            PipelineRow("最终动作", p.finalActionLabel)
                            if (p.finalTargetPackage.isNotBlank()) {
                                PipelineRow(
                                    "最终目标",
                                    if (p.finalTargetActivity.isNotBlank()) "${p.finalTargetPackage}/${p.finalTargetActivity}"
                                    else p.finalTargetPackage
                                )
                            }
                            PipelineRow("最终 URL", p.finalUrl)
                            p.notes.forEach { note ->
                                Text(note, style = MaterialTheme.typography.bodySmall, color = StatusAmber)
                            }
                        }
                    }
                }
            }

            if (showSourcePicker) {
                SingleAppPickerDialog(
                    title = "选择模拟来源应用",
                    apps = installedApps,
                    selectedPackage = sourcePkg,
                    onDismiss = { showSourcePicker = false },
                    onSelect = { sourcePkg = it }
                )
            }
        }
    }
}

@Composable
private fun PipelineRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProbeDetailView(
    result: AppProbeResult,
    onCreateRule: (RouteRule) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(result.packageName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("网页域名 ${result.webHosts.size}", StatusBlue)
                        StatusPill("自定义协议 ${result.customSchemes.size}", StatusGreen)
                        if (result.supportsSendText) StatusPill("支持分享接收", StatusGreen)
                        if (!result.usedPrivilegedDumpsys) StatusPill("仅基础扫描", StatusAmber)
                    }
                }
            }
        }

        if (result.supportsSendText) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("支持 ACTION_SEND (text/plain)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                result.sendActivities.joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            onCreateRule(
                                RouteRule(
                                    id = PresetRules.newId(),
                                    name = "分享转发到 ${result.packageName.substringAfterLast('.')}",
                                    action = RouteAction.OPEN_IN_APP,
                                    targetPackage = result.packageName,
                                    sendAsShareText = true
                                )
                            )
                        }) {
                            Text("建规则")
                        }
                    }
                }
            }
        }

        if (result.webHosts.isNotEmpty()) {
            item {
                Text("网页域名入口 (${result.webHosts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(result.webHosts) { host ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${host.scheme}://${host.host}${host.pathHint}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                host.activityName.substringAfterLast('.'),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            onCreateRule(
                                RouteRule(
                                    id = PresetRules.newId(),
                                    name = "${host.host} → ${result.packageName.substringAfterLast('.')}",
                                    hostPattern = host.host,
                                    action = RouteAction.OPEN_IN_APP,
                                    targetPackage = result.packageName,
                                    targetActivity = host.activityName
                                )
                            )
                        }) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "建规则")
                        }
                    }
                }
            }
        }

        if (result.customSchemes.isNotEmpty()) {
            item {
                Text("自定义 Scheme (${result.customSchemes.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(result.customSchemes) { s ->
                val uriPreview = buildString {
                    append(s.scheme).append("://")
                    if (s.host.isNotBlank()) append(s.host)
                    if (s.pathHint.isNotBlank()) append(s.pathHint)
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(uriPreview, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                s.activityName.substringAfterLast('.'),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            onCreateRule(
                                RouteRule(
                                    id = PresetRules.newId(),
                                    name = "改写为 ${s.scheme}://",
                                    action = RouteAction.OPEN_IN_APP,
                                    targetPackage = result.packageName,
                                    targetActivity = s.activityName,
                                    rewriteUrlTemplate = "${s.scheme}://${s.host.ifBlank { "\$1" }}"
                                )
                            )
                        }) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "建规则")
                        }
                    }
                }
            }
        }

        item {
            Text("声明的 Activity (${result.activities.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(result.activities) { act ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            act.className.substringAfterLast('.'),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            act.className,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        if (act.exported) StatusPill("已导出", StatusGreen)
                        else StatusPill("未导出 · 需Root强拉", StatusSlate)
                    }
                    IconButton(onClick = {
                        onCreateRule(
                            RouteRule(
                                id = PresetRules.newId(),
                                name = "拉起 ${act.className.substringAfterLast('.')}",
                                action = RouteAction.OPEN_IN_APP,
                                targetPackage = result.packageName,
                                targetActivity = act.className,
                                forceRootLaunch = !act.exported
                            )
                        )
                    }) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "建规则")
                    }
                }
            }
        }
    }
}
