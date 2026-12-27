package com.linkpilot.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.linkpilot.app.ui.theme.StatusAmber
import com.linkpilot.app.ui.theme.StatusGreen
import com.linkpilot.app.ui.theme.StatusRed
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    onFinish: () -> Unit,
    onExitApp: () -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val privilege by viewModel.privilegeStatus.collectAsState()
    val cs = MaterialTheme.colorScheme

    BackHandler(enabled = true) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            onExitApp()
        }
    }

    // Solid opaque Surface ensures proper dark/light LocalContentColor and zero window bleed-through
    Surface(
        color = cs.background,
        contentColor = cs.onBackground,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 12.dp)
            ) {
                if (pagerState.currentPage > 0) {
                    TextButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "上一步",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("上一步", color = cs.onSurfaceVariant)
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp)
                    ) {
                        Surface(
                            color = cs.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(17.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "链控 LinkPilot",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onBackground
                        )
                    }
                }
                if (pagerState.currentPage < 3) {
                    TextButton(onClick = onFinish) {
                        Text("跳过", color = cs.onSurfaceVariant)
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }

            // Swipeable pager with Telegram-style parallax
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                val heroModifier = Modifier.graphicsLayer {
                    translationX = pageOffset * -84f
                    scaleX = 1f - absOffset * 0.14f
                    scaleY = 1f - absOffset * 0.14f
                    rotationZ = pageOffset * -7f
                    alpha = (1f - absOffset * 0.65f).coerceIn(0.2f, 1f)
                }
                val contentModifier = Modifier.graphicsLayer {
                    translationX = pageOffset * -28f
                    alpha = (1f - absOffset * 0.55f).coerceIn(0.25f, 1f)
                }

                when (page) {
                    0 -> WelcomePage(heroModifier, contentModifier)
                    1 -> PrivilegePage(viewModel, privilege.hasPrivilege, heroModifier, contentModifier)
                    2 -> RoutingModePage(viewModel, heroModifier, contentModifier)
                    else -> QuickRecipesPage(heroModifier, contentModifier)
                }
            }

            // Bottom liquid indicator + Telegram-style full-width CTA button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                LiquidPageIndicator(
                    pagerState = pagerState,
                    pageCount = 4,
                    activeColor = cs.primary,
                    inactiveColor = cs.outlineVariant.copy(alpha = 0.55f)
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (pagerState.currentPage < 3) {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = pagerState.currentPage + 1,
                                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                )
                            }
                        } else {
                            onFinish()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    AnimatedContent(
                        targetState = pagerState.currentPage == 3,
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            (fadeIn(tween(200)) togetherWith fadeOut(tween(150)))
                                .using(SizeTransform(clip = false))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "cta_label"
                    ) { isLast ->
                        Text(
                            text = if (isLast) "开始使用链控" else "继续",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidPageIndicator(
    pagerState: PagerState,
    pageCount: Int,
    activeColor: Color,
    inactiveColor: Color
) {
    val currentPos = pagerState.currentPage + pagerState.currentPageOffsetFraction
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until pageCount) {
            val focus = (1f - abs(currentPos - i)).coerceIn(0f, 1f)
            val width = lerp(8.dp, 26.dp, focus)
            val color = lerp(inactiveColor, activeColor, focus)
            Box(
                modifier = Modifier
                    .height(7.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

// =========================================================================
// Page 0: Welcome (Harmonious Chain-Link Hero)
// =========================================================================
@Composable
private fun WelcomePage(
    heroModifier: Modifier,
    contentModifier: Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        ChainHeroCanvas(modifier = heroModifier)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = contentModifier
        ) {
            Text(
                text = "让手机里的网址乖乖听话",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = "该禁的 App 不准抢链接，该直达的客户端零弹窗静默跳转",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            FeatureSummaryCard(
                icon = Icons.Default.Link,
                tint = cs.primary,
                title = "链接总控",
                desc = "一键扫描全机 App Links，关闭抢链接或一键切换归属。"
            )
            FeatureSummaryCard(
                icon = Icons.AutoMirrored.Filled.AltRoute,
                tint = cs.tertiary,
                title = "静默路由",
                desc = "域名/正则改写、展开短链与去追踪，无弹窗直达目标 App。"
            )
            FeatureSummaryCard(
                icon = Icons.Default.BugReport,
                tint = cs.secondary,
                title = "探针与沙盒",
                desc = "探测任意 App 暴露的域名与 Scheme，一键生成规则。"
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ChainHeroCanvas(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val primary = cs.primary
    val tertiary = cs.tertiary
    val onPrimary = cs.onPrimary

    val infinite = rememberInfiniteTransition(label = "chain_hero")
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val orbit by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(10000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(152.dp)
    ) {
        val c = center
        val baseR = size.minDimension * 0.37f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.22f + 0.06f * breathe), Color.Transparent),
                center = c,
                radius = baseR * 1.48f
            ),
            radius = baseR * 1.48f,
            center = c
        )
        drawCircle(
            color = cs.primaryContainer.copy(alpha = 0.28f),
            radius = baseR * (1.02f + 0.04f * breathe),
            center = c
        )

        for (i in 0 until 3) {
            val ang = (orbit + i * 120f) * PI / 180.0
            val r = baseR * 1.2f
            val pt = Offset(c.x + (cos(ang) * r).toFloat(), c.y + (sin(ang) * r).toFloat())
            drawCircle(
                color = when (i) {
                    0 -> primary.copy(alpha = 0.8f)
                    1 -> tertiary.copy(alpha = 0.7f)
                    else -> cs.secondary.copy(alpha = 0.65f)
                },
                radius = if (i == 0) 5.dp.toPx() else 3.5.dp.toPx(),
                center = pt
            )
        }

        val shift = (1f - breathe) * 5.dp.toPx()
        val linkW = 50.dp.toPx()
        val linkH = 30.dp.toPx()
        val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        rotate(degrees = -18f, pivot = Offset(c.x - 16.dp.toPx() - shift, c.y)) {
            drawRoundRect(
                color = primary,
                topLeft = Offset(c.x - 16.dp.toPx() - linkW * 0.72f - shift, c.y - linkH / 2f),
                size = Size(linkW, linkH),
                cornerRadius = CornerRadius(linkH / 2f, linkH / 2f),
                style = stroke
            )
        }
        rotate(degrees = -18f, pivot = Offset(c.x + 16.dp.toPx() + shift, c.y)) {
            drawRoundRect(
                color = tertiary,
                topLeft = Offset(c.x + 16.dp.toPx() - linkW * 0.28f + shift, c.y - linkH / 2f),
                size = Size(linkW, linkH),
                cornerRadius = CornerRadius(linkH / 2f, linkH / 2f),
                style = stroke
            )
        }
        drawCircle(
            color = onPrimary,
            radius = 4.5.dp.toPx() + 2.dp.toPx() * breathe,
            center = c
        )
        drawCircle(
            color = primary,
            radius = 2.5.dp.toPx() + 1.dp.toPx() * breathe,
            center = c
        )
    }
}

// =========================================================================
// Page 1: Privilege Setup (Shield + Radar Sweep)
// =========================================================================
@Composable
private fun PrivilegePage(
    viewModel: MainViewModel,
    hasPrivilege: Boolean,
    heroModifier: Modifier,
    contentModifier: Modifier
) {
    val privilege by viewModel.privilegeStatus.collectAsState()
    val cs = MaterialTheme.colorScheme

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        ShieldRadarCanvas(isGranted = hasPrivilege, modifier = heroModifier)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = contentModifier
        ) {
            Text(
                text = "权限后端准备",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground
            )
            Text(
                text = "扫描/修改全机 App Links 需要 Root 或 Shizuku 二选一",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )

            OnboardingCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Root (su)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "完整权限：App Links、LSPosed 日志与强拉内页。",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        if (privilege.rootAvailable) "已可用" else "未授权",
                        if (privilege.rootAvailable) StatusGreen else StatusRed
                    )
                }
            }

            OnboardingCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku（免 Root）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "支持扫描/改写 App Links 与探测大多数协议。",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val txt = when {
                            privilege.shizukuRunning && privilege.shizukuGranted -> "已授权"
                            privilege.shizukuRunning -> "待授权"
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
                        Button(
                            onClick = { viewModel.requestShizukuPermission() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("一键授权 Shizuku") }
                    }
                }
            }

            OutlinedButton(
                onClick = { viewModel.refreshPrivileges() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("重新检测权限状态")
            }

            Text(
                text = "无权限也能先跳过，静默默认浏览器和分享菜单无需 Root。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ShieldRadarCanvas(isGranted: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val accent = if (isGranted) StatusGreen else cs.primary
    val infinite = rememberInfiniteTransition(label = "shield_radar")
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
    ) {
        val c = center
        val r = size.minDimension * 0.40f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.22f + 0.06f * pulse), Color.Transparent),
                center = c,
                radius = r * 1.45f
            ),
            radius = r * 1.45f,
            center = c
        )
        drawCircle(
            color = accent.copy(alpha = 0.16f),
            radius = r * 1.06f,
            center = c,
            style = Stroke(width = 2.dp.toPx())
        )
        drawArc(
            color = accent.copy(alpha = 0.78f),
            startAngle = sweep,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(c.x - r * 1.06f, c.y - r * 1.06f),
            size = Size(r * 2.12f, r * 2.12f),
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )

        val sw = r * 0.84f
        val sh = r * 1.00f
        val shield = Path().apply {
            moveTo(c.x, c.y - sh * 0.72f)
            lineTo(c.x + sw * 0.78f, c.y - sh * 0.42f)
            cubicTo(c.x + sw * 0.78f, c.y + sh * 0.22f, c.x + sw * 0.42f, c.y + sh * 0.56f, c.x, c.y + sh * 0.76f)
            cubicTo(c.x - sw * 0.42f, c.y + sh * 0.56f, c.x - sw * 0.78f, c.y + sh * 0.22f, c.x - sw * 0.78f, c.y - sh * 0.42f)
            close()
        }
        drawPath(path = shield, color = accent.copy(alpha = 0.18f + 0.05f * pulse))
        drawPath(path = shield, color = accent, style = Stroke(width = 3.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))

        val check = Path().apply {
            moveTo(c.x - 12.dp.toPx(), c.y + 1.dp.toPx())
            lineTo(c.x - 3.dp.toPx(), c.y + 10.dp.toPx())
            lineTo(c.x + 14.dp.toPx(), c.y - 8.dp.toPx())
        }
        drawPath(path = check, color = accent, style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// =========================================================================
// Page 2: Dual Routing Modes (Harmonious Branching Routes)
// =========================================================================
@Composable
private fun RoutingModePage(
    viewModel: MainViewModel,
    heroModifier: Modifier,
    contentModifier: Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val lspActive by viewModel.lspActive.collectAsState()
    val config by viewModel.config.collectAsState()
    val browsers by viewModel.browsers.collectAsState()
    val currentDefaultBrowser by viewModel.currentDefaultBrowser.collectAsState()
    val isDefaultSelf = currentDefaultBrowser == context.packageName

    var showBrowserPicker by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        DualRouteCanvas(modeAActive = isDefaultSelf, modeBActive = lspActive, modifier = heroModifier)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = contentModifier
        ) {
            Text(
                text = "两种路由工作模式",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground
            )

            OnboardingCard(highlightColor = if (isDefaultSelf) StatusGreen else null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "模式 A：静默默认浏览器",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            if (isDefaultSelf) "生效中" else "免重启",
                            if (isDefaultSelf) StatusGreen else cs.primary
                        )
                    }
                    Text(
                        "设为默认浏览器即刻生效：命中规则直达 App，未命中无感转交兜底浏览器。不支持按来源 App 区分。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    val fallbackLabel = browsers.firstOrNull { it.packageName == config.fallbackBrowserPackage }?.label
                        ?: config.fallbackBrowserPackage.ifBlank { "自动（Chrome / Via）" }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showBrowserPicker = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("兜底：$fallbackLabel", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isDefaultSelf) "管理" else "去设置", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            OnboardingCard(highlightColor = if (lspActive) StatusGreen else null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "模式 B：LSPosed 系统框架",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            if (lspActive) "已激活" else "需重启",
                            if (lspActive) StatusGreen else StatusAmber
                        )
                    }
                    Text(
                        "不占默认浏览器，在 ActivityStarter 层拦截，支持按来源 App 区分策略。在 LSPosed 勾选「系统框架 (android)」后重启生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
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
}

@Composable
private fun DualRouteCanvas(
    modeAActive: Boolean,
    modeBActive: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val primary = cs.primary
    val topColor = if (modeAActive) StatusGreen else cs.primary
    val bottomColor = if (modeBActive) StatusGreen else cs.tertiary

    val infinite = rememberInfiniteTransition(label = "dual_route")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "packet"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp)
    ) {
        val start = Offset(size.width * 0.14f, size.height * 0.50f)
        val split = Offset(size.width * 0.36f, size.height * 0.50f)
        val endTop = Offset(size.width * 0.84f, size.height * 0.25f)
        val endBot = Offset(size.width * 0.84f, size.height * 0.75f)

        drawLine(
            color = primary.copy(alpha = 0.5f),
            start = start,
            end = split,
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), -t * 44f)
        val topPath = Path().apply {
            moveTo(split.x, split.y)
            cubicTo(size.width * 0.54f, split.y, size.width * 0.60f, endTop.y, endTop.x, endTop.y)
        }
        val botPath = Path().apply {
            moveTo(split.x, split.y)
            cubicTo(size.width * 0.54f, split.y, size.width * 0.60f, endBot.y, endBot.x, endBot.y)
        }
        drawPath(topPath, color = topColor.copy(alpha = 0.5f), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
        drawPath(botPath, color = bottomColor.copy(alpha = 0.5f), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))

        val pTop = cubicPoint(t, split, Offset(size.width * 0.54f, split.y), Offset(size.width * 0.60f, endTop.y), endTop)
        val pBot = cubicPoint((t + 0.5f) % 1f, split, Offset(size.width * 0.54f, split.y), Offset(size.width * 0.60f, endBot.y), endBot)

        drawCircle(color = topColor.copy(alpha = 0.26f), radius = 11.dp.toPx(), center = pTop)
        drawCircle(color = topColor, radius = 5.dp.toPx(), center = pTop)
        drawCircle(color = bottomColor.copy(alpha = 0.26f), radius = 11.dp.toPx(), center = pBot)
        drawCircle(color = bottomColor, radius = 5.dp.toPx(), center = pBot)

        drawCircle(color = primary.copy(alpha = 0.2f), radius = 16.dp.toPx(), center = start)
        drawCircle(color = primary, radius = 7.dp.toPx(), center = start)
        drawCircle(color = primary, radius = 4.5.dp.toPx(), center = split)

        drawCircle(color = topColor.copy(alpha = 0.2f), radius = 16.dp.toPx(), center = endTop)
        drawCircle(color = topColor, radius = 8.dp.toPx(), center = endTop)

        drawCircle(color = bottomColor.copy(alpha = 0.2f), radius = 16.dp.toPx(), center = endBot)
        drawCircle(color = bottomColor, radius = 8.dp.toPx(), center = endBot)
    }
}

private fun cubicPoint(t: Float, p0: Offset, p1: Offset, p2: Offset, p3: Offset): Offset {
    val u = 1f - t
    val x = u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x
    val y = u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y
    return Offset(x, y)
}

// =========================================================================
// Page 3: Quick Recipes (Clean Telegram Paper Plane Hero)
// =========================================================================
@Composable
private fun QuickRecipesPage(
    heroModifier: Modifier,
    contentModifier: Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        ReadyLaunchHero(modifier = heroModifier)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = contentModifier
        ) {
            Text(
                text = "3 个高频玩法，立刻上手",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground
            )
            RecipeCard(
                step = "1",
                title = "禁止官方 App 抢链接",
                desc = "在「链接总控」搜 github 关闭总开关，网页留在浏览器翻译，不影响 2FA。"
            )
            RecipeCard(
                step = "2",
                title = "修复域名不匹配（如小黑盒）",
                desc = "已内置规则自动将 www.xiaoheihe.cn 改写为客户端识别的 c.xiaoheihe.cn。"
            )
            RecipeCard(
                step = "3",
                title = "适配任意第三方客户端",
                desc = "在「探针测试」选应用查看 Scheme 与 Activity，一键转成路由规则。"
            )
            Surface(
                color = StatusGreen.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = StatusGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "可在「权限设置 → 重新打开快速上手指南」随时回看",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ReadyLaunchHero(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val primary = cs.primary
    val tertiary = cs.tertiary
    val outline = cs.outlineVariant

    val infinite = rememberInfiniteTransition(label = "ready_launch_hero")
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "ripple"
    )
    val orbit by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )
    val floatY by infinite.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatY"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(152.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = center
            val orbitR = 52.dp.toPx()

            // Soft central aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.22f), Color.Transparent),
                    center = c,
                    radius = 74.dp.toPx()
                ),
                radius = 74.dp.toPx(),
                center = c
            )

            // 2 staggered expanding pulse ripples
            for (i in 0..1) {
                val p = (ripple + i * 0.5f) % 1f
                val r = 38.dp.toPx() + p * 32.dp.toPx()
                val alpha = (1f - p) * 0.42f
                drawCircle(
                    color = primary.copy(alpha = alpha),
                    radius = r,
                    center = c,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Hairline circular orbit track
            drawCircle(
                color = outline.copy(alpha = 0.35f),
                radius = orbitR,
                center = c,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Rotating glowing arc
            drawArc(
                color = primary.copy(alpha = 0.85f),
                startAngle = orbit,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(c.x - orbitR, c.y - orbitR),
                size = Size(orbitR * 2f, orbitR * 2f),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // 2 minimalist orbiting dots along the 52dp track
            val leadRad = (orbit + 84f) * PI / 180.0
            val leadPt = Offset(c.x + (cos(leadRad) * orbitR).toFloat(), c.y + (sin(leadRad) * orbitR).toFloat())
            drawCircle(color = primary, radius = 4.dp.toPx(), center = leadPt)

            val oppRad = (orbit + 264f) * PI / 180.0
            val oppPt = Offset(c.x + (cos(oppRad) * orbitR).toFloat(), c.y + (sin(oppRad) * orbitR).toFloat())
            drawCircle(color = tertiary.copy(alpha = 0.75f), radius = 3.dp.toPx(), center = oppPt)
        }

        Surface(
            shape = CircleShape,
            color = cs.primaryContainer,
            border = BorderStroke(1.5.dp, primary.copy(alpha = 0.4f)),
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer { translationY = floatY }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.RocketLaunch,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun OnboardingCard(
    highlightColor: Color? = null,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = highlightColor?.copy(alpha = 0.08f) ?: cs.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = highlightColor?.copy(alpha = 0.35f) ?: cs.outlineVariant.copy(alpha = 0.35f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun FeatureSummaryCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    desc: String
) {
    val cs = MaterialTheme.colorScheme
    OnboardingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = tint.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RecipeCard(step: String, title: String, desc: String) {
    val cs = MaterialTheme.colorScheme
    OnboardingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = cs.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = step,
                        color = cs.onPrimaryContainer,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
