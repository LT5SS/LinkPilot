package com.linkpilot.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DumpsysProbeParserTest {

    private val sampleDumpsys = """
        Activity Resolver Table:
          MIME Typed Actions:
            android.intent.action.SEND:
              ab12cd3 tv.danmaku.bili/.share.ShareActivity filter 123456
                Action: "android.intent.action.SEND"
                Category: "android.intent.category.DEFAULT"
                StaticType: "text/plain"
            android.intent.action.SENDTO:
              ef45gh6 tv.danmaku.bili/.other.OtherActivity filter 789012
                Action: "android.intent.action.SENDTO"
                StaticType: "text/plain"

          Schemes:
              bilibili:
                11aa22bb tv.danmaku.bili/.ui.intent.IntentHandlerActivity filter 33cc44dd
                  Action: "android.intent.action.VIEW"
                  Category: "android.intent.category.DEFAULT"
                  Category: "android.intent.category.BROWSABLE"
                  Scheme: "bilibili"
                  Authority: "video": -1
              https:
                55ee66ff tv.danmaku.bili/.ui.intent.WebIntentActivity filter 77aa88bb
                  Action: "android.intent.action.VIEW"
                  Category: "android.intent.category.DEFAULT"
                  Category: "android.intent.category.BROWSABLE"
                  Scheme: "https"
                  Authority: "www.bilibili.com": -1
                  Authority: "m.bilibili.com": -1
                  Path: "PatternMatcher{PREFIX: /video/}"

        Domain verification status:
          tv.danmaku.bili:
            ID: 12345
    """.trimIndent()

    @Test
    fun parsesHostsSchemesAndShareActions() {
        val result = DumpsysProbeParser.parse("tv.danmaku.bili", sampleDumpsys)

        assertTrue(result.supportsSendText)
        assertEquals(listOf("tv.danmaku.bili.share.ShareActivity"), result.sendActivities)

        assertEquals(1, result.customSchemes.size)
        val scheme = result.customSchemes.first()
        assertEquals("bilibili", scheme.scheme)
        assertEquals("video", scheme.host)
        assertEquals("tv.danmaku.bili.ui.intent.IntentHandlerActivity", scheme.activityName)

        assertEquals(2, result.webHosts.size)
        assertTrue(result.webHosts.any { it.host == "www.bilibili.com" && it.pathHint.contains("/video/*") })
        assertTrue(result.webHosts.any { it.host == "m.bilibili.com" })
    }
}
