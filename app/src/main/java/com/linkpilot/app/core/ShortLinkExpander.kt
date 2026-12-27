package com.linkpilot.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

object ShortLinkExpander {

    private val shortHosts = setOf(
        "b23.tv",
        "t.co",
        "bit.ly",
        "tinyurl.com",
        "xhslink.com",
        "v.douyin.com",
        "m.tb.cn",
        "e.tb.cn",
        "u.jd.com",
        "3.cn",
        "s.weibo.com",
        "t.cn",
        "dwz.cn",
        "url.cn",
        "goo.gl",
        "amzn.to",
        "rb.gy",
        "is.gd",
        "shorturl.at",
        "163cn.tv",
        "c.y.qq.com",
        "kuaishou.com",
        "v.kuaishou.com"
    )

    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    data class ExpandResult(
        val originalUrl: String,
        val finalUrl: String,
        val hops: Int,
        val expanded: Boolean,
        val error: String? = null
    )

    fun isShortLink(url: String): Boolean {
        val host = RuleMatcher.extractHost(url)
        if (host.isEmpty()) return false
        return host in shortHosts
    }

    suspend fun expand(
        url: String,
        maxHops: Int = 6,
        timeoutMs: Int = 4000
    ): ExpandResult = withContext(Dispatchers.IO) {
        var current = url.trim()
        var hops = 0
        var lastError: String? = null

        while (hops < maxHops) {
            val next = try {
                resolveSingleHop(current, timeoutMs, "HEAD")
                    ?: resolveSingleHop(current, timeoutMs, "GET")
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
                null
            }

            if (next.isNullOrBlank() || next == current) break
            current = next
            hops++
        }

        ExpandResult(
            originalUrl = url,
            finalUrl = current,
            hops = hops,
            expanded = hops > 0 && current != url.trim(),
            error = lastError
        )
    }

    private fun resolveSingleHop(urlStr: String, timeoutMs: Int, method: String): String? {
        val conn = (URL(urlStr).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", MOBILE_UA)
            conn.setRequestProperty("Accept", "*/*")
            if (method == "GET") {
                conn.setRequestProperty("Range", "bytes=0-0")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")?.trim()
                if (!location.isNullOrEmpty()) {
                    return resolveRelative(urlStr, location)
                }
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveRelative(base: String, location: String): String {
        return runCatching {
            URI(base).resolve(location).toString()
        }.getOrDefault(location)
    }
}
