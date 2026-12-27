package com.linkpilot.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingCleanerTest {

    @Test
    fun stripsTrackingAndPreservesFunctionalParamsAndFragment() {
        val url = "https://www.bilibili.com/video/BV1xx411c7mD?p=2&t=120&spm_id_from=333.1007&vd_source=abc&utm_source=wechat&fbclid=xyz#reply123"
        val res = TrackingCleaner.clean(url)

        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD?p=2&t=120#reply123", res.cleanedUrl)
        assertTrue(res.strippedParams.containsAll(listOf("spm_id_from", "vd_source", "utm_source", "fbclid")))
    }

    @Test
    fun supportsExtraCustomParams() {
        val url = "https://example.com/item?id=42&my_track=999"
        val res = TrackingCleaner.clean(url, extraParams = listOf("my_track"))

        assertEquals("https://example.com/item?id=42", res.cleanedUrl)
        assertEquals(listOf("my_track"), res.strippedParams)
    }

    @Test
    fun removesQuestionMarkWhenAllParamsStripped() {
        val url = "https://github.com/owner/repo?utm_campaign=share&si=123"
        val res = TrackingCleaner.clean(url)

        assertEquals("https://github.com/owner/repo", res.cleanedUrl)
    }

    @Test
    fun extractsFirstUrlFromChineseShareText() {
        val share = "【好视频推荐】https://b23.tv/AbCdEfG，快来看看！"
        assertEquals("https://b23.tv/AbCdEfG", TrackingCleaner.extractFirstUrl(share))

        val none = "这是一段没有链接的普通文字"
        assertNull(TrackingCleaner.extractFirstUrl(none))
    }
}
