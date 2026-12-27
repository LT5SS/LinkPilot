package com.linkpilot.app.core

import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import com.linkpilot.app.model.RuleMatchResult
import java.net.URI
import java.util.UUID

object RuleMatcher {

    fun match(
        url: String,
        sourcePackage: String?,
        rules: List<RouteRule>
    ): RuleMatchResult? {
        val host = extractHost(url)
        val path = extractPathWithQuery(url)

        val sorted = rules
            .filter { it.enabled }
            .sortedBy { it.priority }

        for (rule in sorted) {
            if (!matchesSource(sourcePackage, rule.sourcePackages)) continue
            if (!matchesHostPattern(host, rule.hostPattern)) continue

            var regexMatch: MatchResult? = null
            if (rule.urlRegex.isNotBlank()) {
                val regex = runCatching { Regex(rule.urlRegex, RegexOption.IGNORE_CASE) }.getOrNull()
                    ?: continue
                regexMatch = regex.find(url) ?: continue
            } else if (rule.hostPattern.isBlank() && rule.sourcePackages.isEmpty()) {
                // Prevent accidental catch-all empty rule
                continue
            }

            val rewrittenUrl = applyRewrite(
                originalUrl = url,
                host = host,
                path = path,
                template = rule.rewriteUrlTemplate,
                matchResult = regexMatch
            )

            return RuleMatchResult(
                rule = rule,
                rewrittenUrl = rewrittenUrl,
                effectiveAction = rule.action,
                targetPackage = rule.targetPackage.trim(),
                targetActivity = rule.targetActivity.trim()
            )
        }
        return null
    }

    fun matchesSource(sourcePackage: String?, allowedSources: List<String>): Boolean {
        val cleaned = allowedSources.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return true
        val src = sourcePackage?.trim().orEmpty()
        if (src.isEmpty()) return false
        return cleaned.any { it.equals(src, ignoreCase = true) }
    }

    fun matchesHostPattern(host: String, rawPattern: String): Boolean {
        val trimmed = rawPattern.trim()
        if (trimmed.isEmpty()) return true
        if (host.isEmpty()) return false

        val normalizedHost = host.lowercase()
        val patterns = trimmed.split(',', ';', '\n')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (patterns.isEmpty()) return true

        return patterns.any { pattern ->
            when {
                pattern == "*" -> true
                pattern.startsWith("*.") -> {
                    val suffix = pattern.removePrefix("*.")
                    normalizedHost == suffix || normalizedHost.endsWith(".$suffix")
                }
                else -> normalizedHost == pattern
            }
        }
    }

    fun applyRewrite(
        originalUrl: String,
        host: String,
        path: String,
        template: String,
        matchResult: MatchResult?
    ): String {
        val tpl = template.trim()
        if (tpl.isEmpty()) return originalUrl

        var result = tpl
            .replace("{url}", originalUrl)
            .replace("{host}", host)
            .replace("{path}", path)

        if (matchResult != null) {
            // Replace highest index first so $10 doesn't collide with $1
            for (i in matchResult.groupValues.indices.reversed()) {
                result = result.replace("$$i", matchResult.groupValues[i])
            }
        }
        return result
    }

    fun extractHost(url: String): String {
        return runCatching {
            val uri = URI(url.trim())
            uri.host?.lowercase().orEmpty()
        }.getOrElse {
            val afterScheme = url.substringAfter("://", "")
            afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').lowercase()
        }
    }

    fun extractPathWithQuery(url: String): String {
        return runCatching {
            val uri = URI(url.trim())
            buildString {
                append(uri.rawPath.orEmpty())
                if (!uri.rawQuery.isNullOrEmpty()) {
                    append('?').append(uri.rawQuery)
                }
                if (!uri.rawFragment.isNullOrEmpty()) {
                    append('#').append(uri.rawFragment)
                }
            }
        }.getOrDefault("")
    }
}

object PresetRules {
    fun defaults(): List<RouteRule> = listOf(
        RouteRule(
            id = "preset-chrome-github",
            name = "Chrome 内 GitHub 留在浏览器（方便翻译）",
            enabled = true,
            priority = 10,
            sourcePackages = listOf("com.android.chrome"),
            hostPattern = "*.github.com",
            urlRegex = "",
            expandShortLink = false,
            cleanTrackingParams = true,
            action = RouteAction.OPEN_IN_BROWSER,
            targetPackage = "com.android.chrome"
        ),
        RouteRule(
            id = "preset-xiaoheihe-post",
            name = "小黑盒帖子直达客户端",
            enabled = true,
            priority = 15,
            sourcePackages = emptyList(),
            hostPattern = "www.xiaoheihe.cn, api.xiaoheihe.cn",
            urlRegex = """https?://(?:www|api)\.xiaoheihe\.cn/(?:app/bbs/link/|[^\s]*[?&]link_id=)([0-9A-Za-z]+)""",
            expandShortLink = false,
            cleanTrackingParams = true,
            action = RouteAction.OPEN_IN_APP,
            targetPackage = "com.max.xiaoheihe",
            targetActivity = "com.max.xiaoheihe.RouterActivity",
            rewriteUrlTemplate = "https://c.xiaoheihe.cn/bbs/post_share?link_id=$1"
        ),
        RouteRule(
            id = "preset-bilibili-scheme",
            name = "B 站视频直达客户端（示例）",
            enabled = false,
            priority = 20,
            sourcePackages = emptyList(),
            hostPattern = "*.bilibili.com, b23.tv",
            urlRegex = """https?://(?:www\.|m\.)?bilibili\.com/video/(BV[0-9A-Za-z]+)""",
            expandShortLink = true,
            cleanTrackingParams = true,
            action = RouteAction.OPEN_IN_APP,
            targetPackage = "tv.danmaku.bili",
            rewriteUrlTemplate = "bilibili://video/$1"
        ),
        RouteRule(
            id = "preset-zhihu-browser",
            name = "知乎链接留在浏览器（防强制跳 App）",
            enabled = false,
            priority = 30,
            sourcePackages = emptyList(),
            hostPattern = "*.zhihu.com",
            urlRegex = "",
            expandShortLink = false,
            cleanTrackingParams = true,
            action = RouteAction.OPEN_IN_BROWSER,
            targetPackage = ""
        )
    )

    fun newId(): String = "rule-${UUID.randomUUID().toString().take(8)}"
}
