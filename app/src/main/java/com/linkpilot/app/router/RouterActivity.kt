package com.linkpilot.app.router

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.linkpilot.app.LinkPilotApp
import com.linkpilot.app.core.RuleMatcher
import com.linkpilot.app.core.ShortLinkExpander
import com.linkpilot.app.core.TrackingCleaner
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.xposed.XposedEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RouterActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(incoming: Intent?) {
        if (incoming == null) {
            finishSilent()
            return
        }

        val action = incoming.action
        val sourcePkg = incoming.getStringExtra(XposedEntry.EXTRA_SOURCE_PKG)
            ?: referrer?.host

        val initialUrl = when (action) {
            XposedEntry.ACTION_ROUTE -> incoming.getStringExtra(XposedEntry.EXTRA_ORIGINAL_URL)
            Intent.ACTION_VIEW -> incoming.dataString
            Intent.ACTION_SEND -> incoming.getStringExtra(Intent.EXTRA_TEXT)?.let {
                TrackingCleaner.extractFirstUrl(it)
            }
            else -> null
        }?.trim()

        if (initialUrl.isNullOrBlank()) {
            AppLogger.w("Router", "No valid URL found in action=$action source=$sourcePkg")
            Toast.makeText(this, "链控：未识别到有效网址", Toast.LENGTH_SHORT).show()
            finishSilent()
            return
        }

        AppLogger.i("Router", "Incoming action=$action source=$sourcePkg url=$initialUrl")
        val app = application as LinkPilotApp
        val config = app.configStore.reloadFromDisk()

        lifecycleScope.launch {
            try {
                var currentUrl = initialUrl
                val preMatch = RuleMatcher.match(currentUrl, sourcePkg, config.rules)

                val shouldExpand = config.enabled && (
                    (preMatch?.rule?.expandShortLink == true) || config.globalExpandShortLinks
                    ) && ShortLinkExpander.isShortLink(currentUrl)

                if (shouldExpand) {
                    val expanded = ShortLinkExpander.expand(currentUrl)
                    if (expanded.expanded) {
                        currentUrl = expanded.finalUrl
                    }
                }

                val match = if (config.enabled) {
                    RuleMatcher.match(currentUrl, sourcePkg, config.rules)
                } else {
                    null
                }

                if (match != null) {
                    val rule = match.rule
                    val cleanedUrl = if (rule.cleanTrackingParams) {
                        TrackingCleaner.clean(match.rewrittenUrl, config.extraTrackingParams).cleanedUrl
                    } else {
                        match.rewrittenUrl
                    }

                    when (match.effectiveAction) {
                        RouteAction.BLOCK -> {
                            AppLogger.i("Router", "BLOCK rule=${rule.name} url=$cleanedUrl")
                            Toast.makeText(this@RouterActivity, "已拦截：${rule.name}", Toast.LENGTH_SHORT).show()
                        }
                        RouteAction.OPEN_IN_BROWSER -> {
                            val browserPkg = match.targetPackage.ifBlank {
                                config.fallbackBrowserPackage.ifBlank { findFallbackBrowser() }
                            }
                            AppLogger.i("Router", "OPEN_IN_BROWSER rule=${rule.name} target=$browserPkg url=$cleanedUrl")
                            launchUrl(cleanedUrl, browserPkg, "", false, false)
                        }
                        RouteAction.OPEN_IN_APP -> {
                            AppLogger.i("Router", "OPEN_IN_APP rule=${rule.name} target=${match.targetPackage}/${match.targetActivity} root=${rule.forceRootLaunch} share=${rule.sendAsShareText} url=$cleanedUrl")
                            launchUrl(
                                url = cleanedUrl,
                                targetPackage = match.targetPackage,
                                targetActivity = match.targetActivity,
                                forceRoot = rule.forceRootLaunch,
                                asShareText = rule.sendAsShareText
                            )
                        }
                    }
                } else {
                    val finalUrl = if (config.enabled && config.globalCleanTracking) {
                        TrackingCleaner.clean(currentUrl, config.extraTrackingParams).cleanedUrl
                    } else {
                        currentUrl
                    }
                    val browserPkg = config.fallbackBrowserPackage.ifBlank { findFallbackBrowser() }
                    AppLogger.i("Router", "Fallback browser=$browserPkg url=$finalUrl")
                    launchUrl(finalUrl, browserPkg, "", false, false)
                }
            } catch (t: Throwable) {
                AppLogger.e("Router", "Routing failed for url=$initialUrl", t)
                Toast.makeText(this@RouterActivity, "链控跳转失败：${t.message}", Toast.LENGTH_SHORT).show()
            } finally {
                finishSilent()
            }
        }
    }

    private suspend fun launchUrl(
        url: String,
        targetPackage: String,
        targetActivity: String,
        forceRoot: Boolean,
        asShareText: Boolean
    ) {
        val app = application as LinkPilotApp
        if (forceRoot && targetPackage.isNotBlank()) {
            val res = app.privilegeManager.forceAmStart(url, targetPackage, targetActivity, asShareText)
            if (res.isSuccess) return
            withContext(Dispatchers.Main) {
                Toast.makeText(this@RouterActivity, "Root 强拉失败，尝试普通拉起", Toast.LENGTH_SHORT).show()
            }
        }

        val outIntent = if (asShareText) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        if (targetPackage.isNotBlank() && targetPackage != packageName) {
            if (targetActivity.isNotBlank()) {
                val fullAct = if (targetActivity.startsWith(".")) "$targetPackage$targetActivity" else targetActivity
                outIntent.component = ComponentName(targetPackage, fullAct)
            } else {
                outIntent.setPackage(targetPackage)
            }
        }
        outIntent.putExtra(XposedEntry.EXTRA_HANDLED, true)

        withContext(Dispatchers.Main) {
            runCatching {
                startActivity(outIntent)
            }.onFailure { err ->
                AppLogger.e("Router", "startActivity failed target=$targetPackage/$targetActivity url=$url", err)
                Toast.makeText(
                    this@RouterActivity,
                    "无法打开目标应用：${err.message ?: "未安装或未导出"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun findFallbackBrowser(): String {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                viewIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(viewIntent, PackageManager.MATCH_ALL)
        }
        val candidates = list.map { it.activityInfo.packageName }
            .distinct()
            .filter { it != packageName }

        // Prefer common browsers if installed
        val preferred = listOf(
            "com.android.chrome",
            "mark.via",
            "org.mozilla.firefox",
            "com.microsoft.emmx",
            "com.heytap.browser"
        )
        return preferred.firstOrNull { it in candidates } ?: candidates.firstOrNull().orEmpty()
    }

    private fun finishSilent() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
