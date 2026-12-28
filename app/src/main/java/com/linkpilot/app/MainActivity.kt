package com.linkpilot.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.linkpilot.app.ui.AppLinksScreen
import com.linkpilot.app.ui.MainViewModel
import com.linkpilot.app.ui.OnboardingScreen
import com.linkpilot.app.ui.ProbeSandboxScreen
import com.linkpilot.app.ui.RulesScreen
import com.linkpilot.app.ui.SettingsScreen
import com.linkpilot.app.ui.theme.LinkPilotTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LinkPilotTheme {
                val vm: MainViewModel = viewModel()
                val context = LocalContext.current
                val selectedTab by vm.selectedTab.collectAsState()
                val onboardingCompleted by vm.onboardingCompleted.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            vm.onResumeRefresh()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(Unit) {
                    vm.messages.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                val exportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            val jsonText = vm.createBackupJson()
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(jsonText.toByteArray(Charsets.UTF_8))
                            }
                            vm.emitMessage("备份已导出")
                        }.onFailure {
                            vm.emitMessage("导出失败：${it.message}")
                        }
                    }
                }

                val importLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                                input.bufferedReader(Charsets.UTF_8).readText()
                            }.orEmpty()
                            vm.restoreFromBackupJson(text)
                        }.onFailure {
                            vm.emitMessage("读取备份失败：${it.message}")
                        }
                    }
                }

                val exportReportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/plain")
                ) { uri ->
                    if (uri != null) {
                        scope.launch {
                            runCatching {
                                vm.emitMessage("正在采集日志并生成报告…")
                                val reportText = vm.buildReportTextSuspend()
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(reportText.toByteArray(Charsets.UTF_8))
                                }
                                vm.emitMessage("诊断报告已导出")
                            }.onFailure {
                                vm.emitMessage("导出报告失败：${it.message}")
                            }
                        }
                    }
                }

                val triggerExportReport = {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    exportReportLauncher.launch("linkpilot_report_$stamp.txt")
                }

                if (!onboardingCompleted) {
                    OnboardingScreen(
                        viewModel = vm,
                        onFinish = { vm.completeOnboarding() },
                        onExitApp = { this@MainActivity.moveTaskToBack(true) }
                    )
                } else {
                    BackHandler(enabled = true) {
                        this@MainActivity.moveTaskToBack(true)
                    }

                    BackHandler(enabled = selectedTab != 0) {
                        vm.selectTab(0)
                    }

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { vm.selectTab(0) },
                                    icon = { BouncyNavIcon(Icons.Default.Link, selectedTab == 0) },
                                    label = { Text("链接总控") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { vm.selectTab(1) },
                                    icon = { BouncyNavIcon(Icons.AutoMirrored.Filled.AltRoute, selectedTab == 1) },
                                    label = { Text("静默路由") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { vm.selectTab(2) },
                                    icon = { BouncyNavIcon(Icons.Default.BugReport, selectedTab == 2) },
                                    label = { Text("探针测试") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { vm.selectTab(3) },
                                    icon = { BouncyNavIcon(Icons.Default.Settings, selectedTab == 3) },
                                    label = { Text("权限设置") }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        ) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val forward = targetState > initialState
                                    val slideIn = slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { w ->
                                        if (forward) w / 10 else -w / 10
                                    }
                                    val slideOut = slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { w ->
                                        if (forward) -w / 12 else w / 12
                                    }
                                    ((slideIn + fadeIn(tween(220))) togetherWith (slideOut + fadeOut(tween(160))))
                                        .using(SizeTransform(clip = false))
                                },
                                label = "tab_content"
                            ) { tab ->
                                when (tab) {
                                    0 -> AppLinksScreen(
                                        viewModel = vm,
                                        onExportReport = triggerExportReport
                                    )
                                    1 -> RulesScreen(viewModel = vm)
                                    2 -> ProbeSandboxScreen(viewModel = vm)
                                    3 -> SettingsScreen(
                                        viewModel = vm,
                                        onExportBackup = {
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportLauncher.launch("linkpilot_backup_$stamp.json")
                                        },
                                        onImportBackup = {
                                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        onExportReport = triggerExportReport,
                                        onShareReport = { vm.shareDiagnosticReport(context) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BouncyNavIcon(icon: ImageVector, selected: Boolean) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nav_icon_scale"
    )
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    )
}
