package com.linkpilot.app.core

import com.linkpilot.app.model.RouteAction
import com.linkpilot.app.model.RouteRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RuleMatcherTest {

    @Test
    fun matchesPriorityAndSourcePackage() {
        val rules = listOf(
            RouteRule(
                id = "r-global",
                name = "Global GitHub",
                priority = 20,
                hostPattern = "*.github.com",
                action = RouteAction.OPEN_IN_APP,
                targetPackage = "com.github.android"
            ),
            RouteRule(
                id = "r-chrome",
                name = "Chrome GitHub stay in browser",
                priority = 10,
                sourcePackages = listOf("com.android.chrome"),
                hostPattern = "*.github.com",
                action = RouteAction.OPEN_IN_BROWSER,
                targetPackage = "com.android.chrome"
            )
        )

        val fromChrome = RuleMatcher.match("https://github.com/openai/whisper", "com.android.chrome", rules)
        assertNotNull(fromChrome)
        assertEquals("r-chrome", fromChrome!!.rule.id)
        assertEquals(RouteAction.OPEN_IN_BROWSER, fromChrome.effectiveAction)

        val fromTelegram = RuleMatcher.match("https://github.com/openai/whisper", "org.telegram.messenger", rules)
        assertNotNull(fromTelegram)
        assertEquals("r-global", fromTelegram!!.rule.id)
        assertEquals(RouteAction.OPEN_IN_APP, fromTelegram.effectiveAction)
    }

    @Test
    fun rewritesUrlWithRegexCaptureGroupsAndPlaceholders() {
        val rules = listOf(
            RouteRule(
                id = "r-bili",
                name = "Bilibili BV rewrite",
                priority = 1,
                hostPattern = "*.bilibili.com",
                urlRegex = """https?://(?:www\.|m\.)?bilibili\.com/video/(BV[0-9A-Za-z]+)""",
                action = RouteAction.OPEN_IN_APP,
                targetPackage = "tv.danmaku.bili",
                rewriteUrlTemplate = "bilibili://video/$1"
            )
        )

        val matched = RuleMatcher.match("https://m.bilibili.com/video/BV1AB411c7mD?p=1", null, rules)
        assertNotNull(matched)
        assertEquals("bilibili://video/BV1AB411c7mD", matched!!.rewrittenUrl)

        val nonVideo = RuleMatcher.match("https://www.bilibili.com/read/cv12345", null, rules)
        assertNull(nonVideo)
    }

    @Test
    fun supportsBlockActionAndWildcardSubdomains() {
        val rules = listOf(
            RouteRule(
                id = "r-block",
                name = "Block tracker",
                priority = 1,
                hostPattern = "*.ads.example.com",
                action = RouteAction.BLOCK
            )
        )

        val matched = RuleMatcher.match("https://sub.ads.example.com/pixel", null, rules)
        assertNotNull(matched)
        assertEquals(RouteAction.BLOCK, matched!!.effectiveAction)

        val rootMatched = RuleMatcher.match("https://ads.example.com/pixel", null, rules)
        assertNotNull(rootMatched)
        assertEquals(RouteAction.BLOCK, rootMatched!!.effectiveAction)
    }

    @Test
    fun matchesVerifiedXiaoheihePresetRule() {
        val rules = PresetRules.defaults()

        val appLink = RuleMatcher.match(
            "https://www.xiaoheihe.cn/app/bbs/link/201057121",
            "com.tencent.mobileqq",
            rules
        )
        assertNotNull(appLink)
        assertEquals("preset-xiaoheihe-post", appLink!!.rule.id)
        assertEquals("https://c.xiaoheihe.cn/bbs/post_share?link_id=201057121", appLink.rewrittenUrl)
        assertEquals("com.max.xiaoheihe", appLink.targetPackage)
        assertEquals("com.max.xiaoheihe.RouterActivity", appLink.targetActivity)

        val shareLink = RuleMatcher.match(
            "https://www.xiaoheihe.cn/bbs/post_share?link_id=201057121&from=qq",
            "com.tencent.mobileqq",
            rules
        )
        assertNotNull(shareLink)
        assertEquals("preset-xiaoheihe-post", shareLink!!.rule.id)
        assertEquals("https://c.xiaoheihe.cn/bbs/post_share?link_id=201057121", shareLink.rewrittenUrl)

        val apiShareLink = RuleMatcher.match(
            "https://api.xiaoheihe.cn/v3/bbs/app/api/web/share?h_camp=link&h_session_id=qjxkoLvEDq7zbQfQ&h_src=YXBwX3NoYXJl&link_id=486773149ca8&new_post_share_style_v2=1",
            "com.tencent.mobileqq",
            rules
        )
        assertNotNull(apiShareLink)
        assertEquals("preset-xiaoheihe-post", apiShareLink!!.rule.id)
        assertEquals("https://c.xiaoheihe.cn/bbs/post_share?link_id=486773149ca8", apiShareLink.rewrittenUrl)

        val alphaNumAppLink = RuleMatcher.match(
            "https://www.xiaoheihe.cn/app/bbs/link/486773149ca8?h_camp=link",
            "com.tencent.mobileqq",
            rules
        )
        assertNotNull(alphaNumAppLink)
        assertEquals("preset-xiaoheihe-post", alphaNumAppLink!!.rule.id)
        assertEquals("https://c.xiaoheihe.cn/bbs/post_share?link_id=486773149ca8", alphaNumAppLink.rewrittenUrl)
    }
}
