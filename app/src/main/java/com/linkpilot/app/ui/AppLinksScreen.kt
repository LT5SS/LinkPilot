package com.linkpilot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkpilot.app.core.AppLinksParser
import com.linkpilot.app.data.EnrichedAppLink
import com.linkpilot.app.model.DomainEntry
import com.linkpilot.app.model.DomainState
import com.linkpilot.app.ui.theme.StatusAmber
import com.linkpilot.app.ui.theme.StatusBlue
import com.linkpilot.app.ui.theme.StatusGreen
import com.linkpilot.app.ui.theme.StatusRed
import com.linkpilot.app.ui.theme.StatusSlate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLinksScreen(
    viewModel: MainViewModel,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportReport: () -> Unit
) {
    val privilege by viewModel.privilegeStatus.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val items by viewModel.appLinks.collectAsState()
    val conflicts by viewModel.conflicts.collectAsState()
    val scanError by viewModel.scanError.collectAsState()
    val isFromCache by viewModel.isFromCache.collectAsState()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LinkFilter.ALL) }
    var hideSystem by remember { mutableStateOf(true) }
    val expandedPkgs = remember { mutableStateMapOf<String, Boolean>() }
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = query.isNotEmpty() || filter != LinkFilter.ALL) {
        if (query.isNotEmpty()) {
            query = ""
            focusManager.clearFocus()
        } else {
            filter = LinkFilter.ALL
        }
    }

    val rawRecords = remember(items) { items.map { it.record } }
    val packageLabelMap = remember(items) {
        items.associate { it.record.packageName to it.label }
    }
    val filtered = remember(items, query, filter, hideSystem, conflicts) {
        val q = query.trim().lowercase()
        items.filter { item ->
            if (hideSystem && item.isSystemApp) return@filter false
            if (q.isNotEmpty()) {
                val matchApp = item.label.lowercase().contains(q) ||
                    item.record.packageName.lowercase().contains(q) ||
                    item.record.domains.any { it.domain.lowercase().contains(q) }
                if (!matchApp) return@filter false
            }
            when (filter) {
                LinkFilter.ALL -> true
                LinkFilter.ACTIVE -> item.record.linkHandlingAllowed &&
                    item.record.domains.any { item.record.isDomainEffective(it) }
                LinkFilter.UNVERIFIED -> item.record.domains.any {
                    it.state == DomainState.NONE || it.state == DomainState.FAILED_CODE
                }
                LinkFilter.DISABLED -> !item.record.linkHandlingAllowed
                LinkFilter.CONFLICT -> item.record.domains.any {
                    conflicts.containsKey(it.domain.lowercase())
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("链接总控", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = when {
                            privilege.hasPrivilege && isFromCache ->
                                "后端：${privilege.activeBackend} · 缓存 ${items.size} 个应用（点右上角刷新）"
                            privilege.activeBackend == "ROOT" ->
                                "后端：Root · 已扫描 ${items.size} 个应用"
                            privilege.activeBackend == "SHIZUKU" ->
                                "后端：Shizuku · 已扫描 ${items.size} 个应用"
                            !privilege.rootChecked && items.isNotEmpty() ->
                                "已加载缓存 ${items.size} 个应用 · 正在检测权限"
                            !privilege.rootChecked ->
                                "正在检测权限…"
                            else -> "未检测到 Root / Shizuku 权限"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (privilege.hasPrivilege || items.isNotEmpty()) StatusGreen else StatusAmber
                    )
                }
            },
            actions = {
                IconButton(onClick = onExportBackup) {
                    Icon(Icons.Default.SaveAlt, contentDescription = "导出本地备份")
                }
                IconButton(onClick = onImportBackup) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "导入本地备份")
                }
                IconButton(onClick = { viewModel.scanAppLinks() }, enabled = !isScanning) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "一键扫描")
                    }
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索应用名、包名或域名（如 github）") },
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
                .padding(horizontal = 16.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            LinkFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = {
                        val labelText = if (f == LinkFilter.CONFLICT && conflicts.isNotEmpty()) {
                            "${f.label} (${conflicts.size})"
                        } else f.label
                        Text(labelText, maxLines = 1, softWrap = false)
                    }
                )
            }
            FilterChip(
                selected = hideSystem,
                onClick = { hideSystem = !hideSystem },
                label = { Text("隐藏系统应用", maxLines = 1, softWrap = false) }
            )
        }

        when {
            !privilege.rootChecked && items.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator()
                }
            }
            privilege.rootChecked && !privilege.hasPrivilege && items.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = StatusAmber,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("需要 Root 或 Shizuku 权限", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "扫描和修改全机 App Links 需要 Root (su) 或 Shizuku 授权。请前往「权限设置」完成授权。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { viewModel.selectTab(3) }) {
                            Text("前往权限设置")
                        }
                    }
                }
            }
            scanError != null && items.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("扫描失败", style = MaterialTheme.typography.titleMedium, color = StatusRed)
                        Spacer(Modifier.height(8.dp))
                        Text(scanError.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.scanAppLinks() }) { Text("重试扫描") }
                            TextButton(onClick = onExportReport) { Text("导出错误报告") }
                        }
                    }
                }
            }
            isScanning && items.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("正在扫描全机 App Links…")
                    }
                }
            }
            filtered.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
                    Text(
                        text = if (items.isEmpty()) "点击右上角刷新按钮开始扫描" else "当前筛选下没有匹配的应用",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.record.packageName }) { item ->
                        val pkg = item.record.packageName
                        val expanded = expandedPkgs[pkg] == true
                        AppLinkCard(
                            item = item,
                            expanded = expanded,
                            conflicts = conflicts,
                            allRecords = rawRecords,
                            packageLabelMap = packageLabelMap,
                            onToggleExpand = { expandedPkgs[pkg] = !expanded },
                            onToggleAllowed = { allowed -> viewModel.toggleAppLinksAllowed(pkg, allowed) },
                            onToggleDomain = { domain, selected, state ->
                                viewModel.toggleDomain(pkg, domain, selected, state)
                            },
                            onSwitchOwner = { domain ->
                                viewModel.switchDomainOwner(domain, pkg)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLinkCard(
    item: EnrichedAppLink,
    expanded: Boolean,
    conflicts: Map<String, List<String>>,
    allRecords: List<com.linkpilot.app.model.AppLinkRecord>,
    packageLabelMap: Map<String, String>,
    onToggleExpand: () -> Unit,
    onToggleAllowed: (Boolean) -> Unit,
    onToggleDomain: (String, Boolean, DomainState) -> Unit,
    onSwitchOwner: (String) -> Unit
) {
    val record = item.record
    val activeCount = record.domains.count { record.isDomainEffective(it) }
    val conflictCount = record.domains.count { conflicts.containsKey(it.domain.lowercase()) }
    val orderedDomains = remember(record.domains, conflicts) {
        record.domains.sortedByDescending { conflicts.containsKey(it.domain.lowercase()) }
    }

    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() }
                    .padding(12.dp)
            ) {
                AppIconImage(item.record.packageName, item.label, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (conflictCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            StatusPill("冲突 $conflictCount", StatusAmber)
                        }
                    }
                    Text(
                        text = record.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!record.linkHandlingAllowed) {
                            StatusPill("已总关", StatusRed)
                        } else if (activeCount > 0) {
                            StatusPill("生效 $activeCount/${record.domains.size}", StatusGreen)
                        } else {
                            StatusPill("域名 ${record.domains.size}", StatusSlate)
                        }
                    }
                }
                Switch(
                    checked = record.linkHandlingAllowed,
                    onCheckedChange = onToggleAllowed
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    if (record.domains.isEmpty()) {
                        Text(
                            text = "该应用未声明具体域名",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        orderedDomains.forEach { domain ->
                            val conflictPkgs = conflicts[domain.domain.lowercase()]
                            val isConflict = conflictPkgs != null && conflictPkgs.size > 1
                            val conflictingOtherLabels = if (isConflict) {
                                conflictPkgs
                                    .filter { it != record.packageName }
                                    .map { otherPkg -> packageLabelMap[otherPkg] ?: otherPkg }
                            } else emptyList()
                            val ownerPkg = if (isConflict) {
                                AppLinksParser.findDomainOwner(allRecords, domain.domain)
                            } else null
                            val ownerLabel = ownerPkg?.let { packageLabelMap[it] ?: it }
                            DomainRow(
                                entry = domain,
                                appAllowed = record.linkHandlingAllowed,
                                effective = record.isDomainEffective(domain),
                                isConflict = isConflict,
                                conflictingOtherLabels = conflictingOtherLabels,
                                currentOwnerPkg = ownerPkg,
                                currentOwnerLabel = ownerLabel,
                                thisPackage = record.packageName,
                                onToggle = { selected ->
                                    onToggleDomain(domain.domain, selected, domain.state)
                                },
                                onSwitchOwner = { onSwitchOwner(domain.domain) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainRow(
    entry: DomainEntry,
    appAllowed: Boolean,
    effective: Boolean,
    isConflict: Boolean,
    conflictingOtherLabels: List<String>,
    currentOwnerPkg: String?,
    currentOwnerLabel: String?,
    thisPackage: String,
    onToggle: (Boolean) -> Unit,
    onSwitchOwner: () -> Unit
) {
    Surface(
        color = if (isConflict) {
            StatusAmber.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.domain,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (entry.state) {
                            DomainState.VERIFIED -> StatusPill("官方已验证", StatusGreen)
                            DomainState.APPROVED -> StatusPill("已允许", StatusGreen)
                            DomainState.DENIED -> StatusPill("已拒绝", StatusRed)
                            DomainState.FAILED_CODE -> StatusPill("未过检(${entry.rawState})", StatusAmber)
                            DomainState.NONE -> StatusPill("未验证", StatusSlate)
                            DomainState.UNKNOWN -> StatusPill(entry.rawState, StatusSlate)
                        }
                        if (entry.userSelected) {
                            StatusPill("手动勾选", StatusBlue)
                        }
                        if (isConflict) {
                            when {
                                currentOwnerPkg == thisPackage -> StatusPill("冲突·当前归属", StatusAmber)
                                currentOwnerPkg != null -> StatusPill("冲突·被占用", StatusAmber)
                                else -> StatusPill("冲突", StatusAmber)
                            }
                        }
                    }
                }
                Switch(
                    checked = effective,
                    enabled = appAllowed || !effective,
                    onCheckedChange = onToggle
                )
            }
            if (isConflict) {
                Spacer(Modifier.height(6.dp))
                val othersText = conflictingOtherLabels.joinToString("、")
                val detailText = when {
                    currentOwnerPkg == thisPackage ->
                        "与 $othersText 冲突 · 当前归本应用接管"
                    currentOwnerLabel != null ->
                        "与 $othersText 冲突 · 当前归属：$currentOwnerLabel"
                    else ->
                        "与 $othersText 冲突 · 当前均未生效"
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentOwnerPkg != thisPackage) {
                        TextButton(onClick = onSwitchOwner) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("一键接管")
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}
