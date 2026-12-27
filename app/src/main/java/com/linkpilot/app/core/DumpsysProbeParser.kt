package com.linkpilot.app.core

import com.linkpilot.app.model.AppProbeResult
import com.linkpilot.app.model.SchemeEntry
import com.linkpilot.app.model.WebHostEntry

object DumpsysProbeParser {

    private val componentRegex = Regex("""^\s*[0-9a-fA-F]+\s+([A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+)\s+filter\s+[0-9a-fA-F]+""")
    private val schemeHeaderRegex = Regex("""^([A-Za-z][A-Za-z0-9+.-]*):\s*$""")
    private val authorityRegex = Regex("""Authority:\s*"([^"]+)"""")
    private val schemePropRegex = Regex("""Scheme:\s*"([^"]+)"""")
    private val pathRegex = Regex("""Path:\s*"([^"]+)"""")
    private val pathPrefixRegex = Regex("""Path:\s*"PatternMatcher\{PREFIX:\s*([^}]+)\}"""")
    private val pathGlobRegex = Regex("""Path:\s*"PatternMatcher\{GLOB:\s*([^}]+)\}"""")
    private val pathAdvancedRegex = Regex("""Path:\s*"PatternMatcher\{ADVANCED:\s*([^}]+)\}"""")
    private val simplePathRegex = Regex("""Path:\s*"PatternMatcher\{LITERAL:\s*([^}]+)\}"""")

    fun parse(packageName: String, rawDumpsys: String): AppProbeResult {
        val lines = rawDumpsys.lineSequence().toList()
        val webHosts = linkedSetOf<WebHostEntry>()
        val customSchemes = linkedSetOf<SchemeEntry>()
        val sendActivities = linkedSetOf<String>()

        var inActivityResolver = false
        var inSchemes = false
        var inMimeTyped = false
        var currentSchemeHeader: String? = null
        var currentActivity: String? = null
        var currentActionSend = false
        var currentFilterSchemes = mutableListOf<String>()
        var currentFilterAuthorities = mutableListOf<String>()
        var currentFilterPaths = mutableListOf<String>()

        fun flushFilter() {
            val activity = currentActivity ?: return
            val resolvedActivity = normalizeComponent(packageName, activity)
            if (currentActionSend) {
                sendActivities.add(resolvedActivity)
            }
            if (currentFilterSchemes.isNotEmpty()) {
                val pathHint = if (currentFilterPaths.size > 3) {
                    currentFilterPaths.take(3).joinToString(", ") + " (+${currentFilterPaths.size - 3})"
                } else {
                    currentFilterPaths.joinToString(", ")
                }
                for (scheme in currentFilterSchemes) {
                    val lower = scheme.lowercase()
                    if (lower == "http" || lower == "https") {
                        if (currentFilterAuthorities.isEmpty()) {
                            webHosts.add(WebHostEntry(lower, "*", pathHint, resolvedActivity))
                        } else {
                            for (auth in currentFilterAuthorities) {
                                webHosts.add(WebHostEntry(lower, auth, pathHint, resolvedActivity))
                            }
                        }
                    } else if (lower != "content" && lower != "file" && lower != "package") {
                        if (currentFilterAuthorities.isEmpty()) {
                            customSchemes.add(SchemeEntry(lower, "", pathHint, resolvedActivity))
                        } else {
                            for (auth in currentFilterAuthorities) {
                                customSchemes.add(SchemeEntry(lower, auth, pathHint, resolvedActivity))
                            }
                        }
                    }
                }
            }
            currentActionSend = false
            currentFilterSchemes = mutableListOf()
            currentFilterAuthorities = mutableListOf()
            currentFilterPaths = mutableListOf()
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r')
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            if (line.startsWith("Activity Resolver Table:")) {
                inActivityResolver = true
                inSchemes = false
                inMimeTyped = false
                continue
            }
            if (inActivityResolver && isTopLevelSection(line)) {
                flushFilter()
                break
            }
            if (!inActivityResolver) continue

            if (trimmed == "Schemes:") {
                flushFilter()
                inSchemes = true
                inMimeTyped = false
                currentActivity = null
                currentSchemeHeader = null
                continue
            }
            if (trimmed == "MIME Typed Actions:") {
                flushFilter()
                inSchemes = false
                inMimeTyped = true
                currentActivity = null
                currentSchemeHeader = null
                continue
            }
            if (trimmed == "Non-Data Actions:" || trimmed == "Full MIME Types:" || trimmed == "Base MIME Types:" || trimmed == "Wild MIME Types:") {
                flushFilter()
                inSchemes = false
                inMimeTyped = false
                currentActivity = null
                currentSchemeHeader = null
                continue
            }

            if (inMimeTyped) {
                if (trimmed == "android.intent.action.SEND:" || trimmed == "android.intent.action.SEND_MULTIPLE:") {
                    currentActionSend = true
                    currentActivity = null
                    continue
                }
                if (trimmed.endsWith(":") && trimmed.startsWith("android.intent.action.")) {
                    currentActionSend = false
                    currentActivity = null
                    continue
                }
                val comp = componentRegex.find(line)
                if (comp != null && currentActionSend && line.contains("text/plain", ignoreCase = true)) {
                    sendActivities.add(normalizeComponent(packageName, comp.groupValues[1]))
                    continue
                }
                // Check next lines for Type: "text/plain"
                if (comp != null && trimmed.contains("filter ")) {
                    currentActivity = comp.groupValues[1]
                    continue
                }
                if (currentActionSend && currentActivity != null && trimmed.contains("text/plain", ignoreCase = true)) {
                    sendActivities.add(normalizeComponent(packageName, currentActivity!!))
                    currentActivity = null
                    continue
                }
                continue
            }

            if (!inSchemes) continue

            val indent = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }

            // Scheme block header (e.g. "      https:" or "      bilibili:")
            if (indent in 4..8) {
                val schemeHeader = schemeHeaderRegex.matchEntire(trimmed)
                if (schemeHeader != null) {
                    flushFilter()
                    currentSchemeHeader = schemeHeader.groupValues[1]
                    currentActivity = null
                    continue
                }
            }

            // Component entry under scheme
            val compMatch = componentRegex.find(line)
            if (compMatch != null) {
                flushFilter()
                currentActivity = compMatch.groupValues[1]
                currentSchemeHeader?.let {
                    if (it !in currentFilterSchemes) currentFilterSchemes.add(it)
                }
                continue
            }

            if (currentActivity == null) continue

            schemePropRegex.find(trimmed)?.let { m ->
                val s = m.groupValues[1]
                if (s !in currentFilterSchemes) currentFilterSchemes.add(s)
            }
            authorityRegex.find(trimmed)?.let { m ->
                val rawAuth = m.groupValues[1]
                val a = if (trimmed.contains("WILD") && rawAuth.startsWith(".")) {
                    "*$rawAuth"
                } else {
                    rawAuth
                }
                if (a !in currentFilterAuthorities) currentFilterAuthorities.add(a)
            }
            when {
                trimmed.startsWith("Path:") -> {
                    val path = pathPrefixRegex.find(trimmed)?.groupValues?.get(1)?.let { "$it*" }
                        ?: pathGlobRegex.find(trimmed)?.groupValues?.get(1)
                        ?: pathAdvancedRegex.find(trimmed)?.groupValues?.get(1)
                        ?: simplePathRegex.find(trimmed)?.groupValues?.get(1)
                        ?: pathRegex.find(trimmed)?.groupValues?.get(1)
                    if (!path.isNullOrBlank() && path !in currentFilterPaths) {
                        currentFilterPaths.add(path)
                    }
                }
            }
        }

        flushFilter()

        return AppProbeResult(
            packageName = packageName,
            webHosts = webHosts.toList().sortedWith(compareBy({ it.host.lowercase() }, { it.scheme })),
            customSchemes = customSchemes.toList().sortedWith(compareBy({ it.scheme.lowercase() }, { it.host.lowercase() })),
            supportsSendText = sendActivities.isNotEmpty(),
            sendActivities = sendActivities.toList().sorted(),
            usedPrivilegedDumpsys = true
        )
    }

    private fun isTopLevelSection(line: String): Boolean {
        if (line.isEmpty() || line[0].isWhitespace()) return false
        return line.endsWith("Table:") || line.startsWith("Domain verification status:") || line.startsWith("Registered ContentProviders:")
    }

    private fun normalizeComponent(packageName: String, raw: String): String {
        val classPart = raw.substringAfter('/', raw)
        return when {
            classPart.startsWith(".") -> "$packageName$classPart"
            else -> classPart
        }
    }
}
