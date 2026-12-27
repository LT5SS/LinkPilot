package com.linkpilot.app.xposed

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.linkpilot.app.core.RuleMatcher
import com.linkpilot.app.core.ShortLinkExpander
import com.linkpilot.app.core.TrackingCleaner
import com.linkpilot.app.data.ConfigStore
import com.linkpilot.app.model.LinkPilotConfig
import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class XposedEntry : IXposedHookLoadPackage {

    companion object {
        const val MODULE_PACKAGE = "com.linkpilot.app"
        const val ROUTER_ACTIVITY = "com.linkpilot.app.router.RouterActivity"
        const val SYSTEM_CONFIG_PATH = "/data/system/linkpilot_config.json"
        const val ACTION_ROUTE = "com.linkpilot.action.ROUTE"
        const val EXTRA_HANDLED = "com.linkpilot.HANDLED"
        const val EXTRA_ORIGINAL_URL = "com.linkpilot.ORIGINAL_URL"
        const val EXTRA_SOURCE_PKG = "com.linkpilot.SOURCE_PKG"
        const val EXTRA_MATCHED_RULE_ID = "com.linkpilot.MATCHED_RULE_ID"
        private const val TAG = "[LinkPilot] "
    }

    @Volatile
    private var prefs: XSharedPreferences? = null
    @Volatile
    private var lastPrefsAttemptMs: Long = 0L
    @Volatile
    private var cachedConfig: LinkPilotConfig? = null
    @Volatile
    private var cachedFileLastModified: Long = -1L
    @Volatile
    private var cachedSource: String = ""
    @Volatile
    private var loggedMissingConfig: Boolean = false

    private fun logInfo(msg: String) {
        XposedBridge.log("$TAG$msg")
        runCatching { Log.i("LinkPilot/Xposed", msg) }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == MODULE_PACKAGE) {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    "com.linkpilot.app.xposed.XposedStatus",
                    lpparam.classLoader,
                    "isHooked",
                    XC_MethodReplacement.returnConstant(true)
                )
            }
            return
        }

        if (lpparam.packageName != "android") return

        try {
            // Do NOT construct XSharedPreferences at early boot (prefs path / CE storage isn't ready yet)
            val starterClass = XposedHelpers.findClass(
                "com.android.server.wm.ActivityStarter",
                lpparam.classLoader
            )

            XposedBridge.hookAllMethods(starterClass, "execute", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        handleActivityStart(param)
                    } catch (t: Throwable) {
                        logInfo("execute hook error:\n${Log.getStackTraceString(t)}")
                    }
                }
            })

            logInfo("Hooked ActivityStarter.execute() successfully (lazy config)")
        } catch (t: Throwable) {
            logInfo("Failed to initialize system_server hook:\n${Log.getStackTraceString(t)}")
        }
    }

    private fun handleActivityStart(param: XC_MethodHook.MethodHookParam) {
        val request = XposedHelpers.getObjectField(param.thisObject, "mRequest") ?: return
        val intent = XposedHelpers.getObjectField(request, "intent") as? Intent ?: return

        // Avoid loops & skip internal handoffs
        if (intent.getBooleanExtra(EXTRA_HANDLED, false)) return
        if (intent.action == ACTION_ROUTE) return
        if (intent.action != Intent.ACTION_VIEW) return

        val data = intent.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        val isHttp = scheme == "http" || scheme == "https"
        val rawUrl = data.toString()
        if (rawUrl.isBlank()) return

        val callingPkg = runCatching {
            XposedHelpers.getObjectField(request, "callingPackage") as? String
        }.getOrNull()

        // Skip intents originated by LinkPilot itself
        if (callingPkg == MODULE_PACKAGE) return

        val config = loadConfigCached() ?: return
        if (!config.enabled) return

        // Fast path: non-http schemes only proceed if an enabled rule mentions urlRegex
        if (!isHttp && config.rules.none { it.enabled && it.urlRegex.isNotBlank() }) return

        val matchResult = RuleMatcher.match(rawUrl, callingPkg, config.rules)

        // Case 1: Matched rule requires async short-link expansion or Root force-launch
        if (matchResult != null) {
            val rule = matchResult.rule
            val needsAsyncExpand = rule.expandShortLink && isHttp && ShortLinkExpander.isShortLink(rawUrl)
            val needsRootLaunch = rule.forceRootLaunch

            if (needsAsyncExpand || needsRootLaunch) {
                logInfo("REDIRECT [$callingPkg] rule=${rule.name} url=$rawUrl")
                redirectToRouter(request, rawUrl, callingPkg, rule.id)
                return
            }

            when (matchResult.effectiveAction) {
                RouteAction.BLOCK -> {
                    logInfo("BLOCK [$callingPkg] $rawUrl (rule=${rule.name})")
                    param.result = 0 // ActivityManager.START_SUCCESS
                    return
                }
                RouteAction.OPEN_IN_BROWSER -> {
                    val cleaned = if (rule.cleanTrackingParams && isHttp) {
                        TrackingCleaner.clean(matchResult.rewrittenUrl, config.extraTrackingParams).cleanedUrl
                    } else {
                        matchResult.rewrittenUrl
                    }
                    val browserPkg = rule.targetPackage.ifBlank { config.fallbackBrowserPackage }
                    val newIntent = Intent(Intent.ACTION_VIEW, Uri.parse(cleaned)).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addFlags(intent.flags and (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                        if (browserPkg.isNotBlank() && browserPkg != MODULE_PACKAGE) {
                            setPackage(browserPkg)
                        }
                        putExtra(EXTRA_HANDLED, true)
                    }
                    logInfo("OPEN_IN_BROWSER [$callingPkg] rule=${rule.name} target=$browserPkg")
                    replaceIntent(request, newIntent)
                    return
                }
                RouteAction.OPEN_IN_APP -> {
                    val cleaned = if (rule.cleanTrackingParams && isHttp) {
                        TrackingCleaner.clean(matchResult.rewrittenUrl, config.extraTrackingParams).cleanedUrl
                    } else {
                        matchResult.rewrittenUrl
                    }
                    val newIntent = if (rule.sendAsShareText) {
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, cleaned)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    } else {
                        Intent(Intent.ACTION_VIEW, Uri.parse(cleaned)).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            addFlags(intent.flags and (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                        }
                    }
                    val targetPkg = matchResult.targetPackage
                    val targetAct = matchResult.targetActivity
                    if (targetPkg.isNotBlank() && targetAct.isNotBlank()) {
                        val fullAct = if (targetAct.startsWith(".")) "$targetPkg$targetAct" else targetAct
                        newIntent.component = ComponentName(targetPkg, fullAct)
                    } else if (targetPkg.isNotBlank()) {
                        newIntent.setPackage(targetPkg)
                    }
                    newIntent.putExtra(EXTRA_HANDLED, true)
                    logInfo("OPEN_IN_APP [$callingPkg] rule=${rule.name} target=$targetPkg/$targetAct")
                    replaceIntent(request, newIntent)
                    return
                }
            }
        }

        // Case 2: Unmatched short link when global expansion is enabled
        if (isHttp && config.globalExpandShortLinks && ShortLinkExpander.isShortLink(rawUrl)) {
            val hasReason = config.globalCleanTracking || config.rules.any { it.enabled }
            if (hasReason) {
                redirectToRouter(request, rawUrl, callingPkg, null)
                return
            }
        }

        // Case 3: No rule matched, but global tracking cleaner changes the URL
        if (isHttp && config.globalCleanTracking) {
            val clean = TrackingCleaner.clean(rawUrl, config.extraTrackingParams)
            if (clean.strippedParams.isNotEmpty() && clean.cleanedUrl != rawUrl) {
                intent.data = Uri.parse(clean.cleanedUrl)
                intent.putExtra(EXTRA_HANDLED, true)
            }
        }
    }

    private fun redirectToRouter(
        request: Any,
        rawUrl: String,
        callingPkg: String?,
        ruleId: String?
    ) {
        val routerIntent = Intent(ACTION_ROUTE).apply {
            component = ComponentName(MODULE_PACKAGE, ROUTER_ACTIVITY)
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_ORIGINAL_URL, rawUrl)
            putExtra(EXTRA_HANDLED, true)
            if (!callingPkg.isNullOrBlank()) {
                putExtra(EXTRA_SOURCE_PKG, callingPkg)
            }
            if (!ruleId.isNullOrBlank()) {
                putExtra(EXTRA_MATCHED_RULE_ID, ruleId)
            }
        }
        replaceIntent(request, routerIntent)
    }

    private fun replaceIntent(request: Any, newIntent: Intent) {
        XposedHelpers.setObjectField(request, "intent", newIntent)
        runCatching { XposedHelpers.setObjectField(request, "activityInfo", null) }
        runCatching { XposedHelpers.setObjectField(request, "resolveInfo", null) }
        runCatching { XposedHelpers.setObjectField(request, "resolvedType", newIntent.type) }
    }

    private fun loadConfigCached(): LinkPilotConfig? {
        // 1. Try lazy LSPosed New XSharedPreferences
        val now = System.currentTimeMillis()
        var xp = prefs
        val xpUnusable = xp == null || xp.file == null || !xp.file.exists() || !xp.file.canRead()
        if (xpUnusable && now - lastPrefsAttemptMs > 3000L) {
            lastPrefsAttemptMs = now
            xp = runCatching {
                XSharedPreferences(MODULE_PACKAGE, ConfigStore.PREFS_NAME)
            }.getOrNull()
            prefs = xp
        }

        if (xp != null) {
            val xpOk = xp.file != null && xp.file.exists() && xp.file.canRead()
            if (xpOk) {
                if (cachedConfig != null && cachedSource == "xprefs" && !xp.hasFileChanged()) {
                    return cachedConfig
                }
                xp.reload()
                val raw = xp.getString(ConfigStore.KEY_CONFIG_JSON, null)
                if (!raw.isNullOrBlank()) {
                    val parsed = runCatching { parseConfigWithOrgJson(raw) }.getOrElse { err ->
                        logInfo("xprefs parse error: ${err.message}")
                        return cachedConfig
                    }
                    cachedConfig = parsed
                    cachedSource = "xprefs"
                    loggedMissingConfig = false
                    logInfo("Config loaded [xprefs]: enabled=${parsed.enabled}, rules=${parsed.rules.count { it.enabled }}/${parsed.rules.size}")
                    return parsed
                }
            }
        }

        // 2. Fallback: Root-synced mirror at /data/system/linkpilot_config.json (uid=1000 readable)
        val sysFile = File(SYSTEM_CONFIG_PATH)
        if (sysFile.exists() && sysFile.canRead()) {
            val mod = sysFile.lastModified()
            if (cachedConfig != null && cachedSource == "system_file" && mod == cachedFileLastModified) {
                return cachedConfig
            }
            val raw = runCatching { sysFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!raw.isNullOrBlank()) {
                val parsed = runCatching { parseConfigWithOrgJson(raw) }.getOrElse { err ->
                    logInfo("system_file parse error: ${err.message}")
                    return cachedConfig
                }
                cachedConfig = parsed
                cachedSource = "system_file"
                cachedFileLastModified = mod
                loggedMissingConfig = false
                logInfo("Config loaded [system_file]: enabled=${parsed.enabled}, rules=${parsed.rules.count { it.enabled }}/${parsed.rules.size}")
                return parsed
            }
        }

        if (!loggedMissingConfig) {
            loggedMissingConfig = true
            val f = xp?.file
            logInfo(
                "Config missing: xprefs=${f?.absolutePath}(exists=${f?.exists()},canRead=${f?.canRead()}), " +
                    "sysFile=$SYSTEM_CONFIG_PATH(exists=${sysFile.exists()},canRead=${sysFile.canRead()})"
            )
        }
        return cachedConfig
    }

    /**
     * Pure android-framework org.json parser so system_server never needs kotlinx.serialization reflection.
     */
    private fun parseConfigWithOrgJson(raw: String): LinkPilotConfig {
        val root = JSONObject(raw)
        val extraParams = mutableListOf<String>()
        root.optJSONArray("extraTrackingParams")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { extraParams.add(it) }
            }
        }
        val rules = mutableListOf<RouteRule>()
        val rulesArr: JSONArray? = root.optJSONArray("rules")
        if (rulesArr != null) {
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.optJSONObject(i) ?: continue
                val sources = mutableListOf<String>()
                obj.optJSONArray("sourcePackages")?.let { sArr ->
                    for (j in 0 until sArr.length()) {
                        sArr.optString(j).takeIf { it.isNotBlank() }?.let { sources.add(it) }
                    }
                }
                val actionStr = obj.optString("action", "OPEN_IN_APP")
                val action = runCatching { RouteAction.valueOf(actionStr) }.getOrDefault(RouteAction.OPEN_IN_APP)
                rules.add(
                    RouteRule(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        enabled = obj.optBoolean("enabled", true),
                        priority = obj.optInt("priority", 100),
                        sourcePackages = sources,
                        hostPattern = obj.optString("hostPattern"),
                        urlRegex = obj.optString("urlRegex"),
                        expandShortLink = obj.optBoolean("expandShortLink", false),
                        cleanTrackingParams = obj.optBoolean("cleanTrackingParams", true),
                        action = action,
                        targetPackage = obj.optString("targetPackage"),
                        targetActivity = obj.optString("targetActivity"),
                        rewriteUrlTemplate = obj.optString("rewriteUrlTemplate"),
                        forceRootLaunch = obj.optBoolean("forceRootLaunch", false),
                        sendAsShareText = obj.optBoolean("sendAsShareText", false)
                    )
                )
            }
        }
        return LinkPilotConfig(
            enabled = root.optBoolean("enabled", true),
            fallbackBrowserPackage = root.optString("fallbackBrowserPackage", ""),
            globalCleanTracking = root.optBoolean("globalCleanTracking", true),
            globalExpandShortLinks = root.optBoolean("globalExpandShortLinks", true),
            extraTrackingParams = extraParams,
            rules = rules
        )
    }
}
