package com.linkpilot.app.core

object TrackingCleaner {

    private val defaultExactParams = setOf(
        "fbclid", "gclid", "yclid", "msclkid", "ttclid", "twclid", "dclid",
        "igshid", "igsh", "si", "s", "t_id",
        "spm_id_from", "vd_source", "share_source", "share_medium", "share_plat",
        "share_session_id", "share_tag", "share_times", "share_from",
        "bbid", "buvid", "from_spmid", "unique_k", "is_story_h5", "mid",
        "timestamp", "up_id", "seid", "plat_id",
        "xsec_source", "xhsshare", "appuid", "apptime", "share_id",
        "mc_cid", "mc_eid", "_hsenc", "_hsmi", "hsa_cam", "hsa_grp", "hsa_mt",
        "wxfrom", "wx_lazy", "wx_co", "chksm", "scene", "subscene",
        "ref_src", "ref_url", "feature", "ab_channel", "pp",
        "smid", "sp", "spm", "scm", "ut_sk", "sourceType", "suid",
        "shareUniqueId", "un", "share_crt_v", "spm_id", "u_code", "did",
        "iid", "with_sec_did", "tt_from", "u_source", "share_app_id",
        "share_link_id", "share_author_id", "from_ssr", "is_from_webapp",
        "sender_device", "web_id"
    ).map { it.lowercase() }.toSet()

    private val defaultPrefixParams = listOf("utm_", "ga_", "pk_", "mtm_", "_openstat")

    private val urlExtractRegex = Regex("""https?://[^\s<>"'，。！？；：、（）【】《》]+""", RegexOption.IGNORE_CASE)

    data class CleanResult(
        val cleanedUrl: String,
        val strippedParams: List<String>
    )

    fun clean(rawUrl: String, extraParams: List<String> = emptyList()): CleanResult {
        val url = rawUrl.trim()
        val queryStart = url.indexOf('?')
        if (queryStart < 0) return CleanResult(url, emptyList())

        val hashStart = url.indexOf('#', startIndex = queryStart)
        val base = url.substring(0, queryStart)
        val query = if (hashStart >= 0) {
            url.substring(queryStart + 1, hashStart)
        } else {
            url.substring(queryStart + 1)
        }
        val fragment = if (hashStart >= 0) url.substring(hashStart) else ""

        if (query.isEmpty()) return CleanResult(base + fragment, emptyList())

        val extraLower = extraParams.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val kept = mutableListOf<String>()
        val stripped = mutableListOf<String>()

        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val keyLower = key.lowercase()

            val isTracking = keyLower in defaultExactParams ||
                keyLower in extraLower ||
                defaultPrefixParams.any { keyLower.startsWith(it) }

            if (isTracking) {
                stripped.add(key)
            } else {
                kept.add(pair)
            }
        }

        if (stripped.isEmpty()) return CleanResult(url, emptyList())

        val rebuilt = if (kept.isEmpty()) {
            base + fragment
        } else {
            "$base?${kept.joinToString("&")}$fragment"
        }
        return CleanResult(rebuilt, stripped)
    }

    fun extractFirstUrl(text: String): String? {
        val match = urlExtractRegex.find(text) ?: return null
        return match.value.trimEnd('.', ',', ';', ':', ')', ']', '}', '!', '?')
    }
}
