package com.linkpilot.app.core

import com.linkpilot.app.model.DomainState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLinksParserTest {

    private val sampleOutput = """
        com.github.android:
          ID: 11111111-2222-3333-4444-555555555555
          Signatures: [AA:BB:CC]
          Domain verification state:
            github.com: verified
            gist.github.com: 1024
          User 0:
            Verification link handling allowed: true
            Selection state:
              Enabled:
                gist.github.com
              Disabled:
                raw.github.com
          User 999:
            Verification link handling allowed: false
            Selection state:
              Disabled:
                github.com

        com.example.githubclient:
          ID: 99999999-8888-7777-6666-555555555555
          Signatures: [DD:EE:FF]
          Domain verification state:
            github.com: none
            *.example.org: verified
          User 0:
            Verification link handling allowed: false
            Selection state:
              Enabled:
                github.com
    """.trimIndent()

    @Test
    fun parsesAndroid15OutputAndRespectsTargetUser() {
        val records = AppLinksParser.parse(sampleOutput, targetUserId = 0)
        assertEquals(2, records.size)

        val thirdParty = records.first { it.packageName == "com.example.githubclient" }
        assertFalse(thirdParty.linkHandlingAllowed)
        assertEquals(2, thirdParty.domains.size)
        val tpGithub = thirdParty.domains.first { it.domain == "github.com" }
        assertEquals(DomainState.NONE, tpGithub.state)
        assertTrue(tpGithub.userSelected)
        assertFalse(thirdParty.isDomainEffective(tpGithub))

        val github = records.first { it.packageName == "com.github.android" }
        assertTrue(github.linkHandlingAllowed) // must NOT be overwritten by User 999
        assertEquals("11111111-2222-3333-4444-555555555555", github.domainVerificationId)

        val mainDomain = github.domains.first { it.domain == "github.com" }
        assertEquals(DomainState.VERIFIED, mainDomain.state)
        assertFalse(mainDomain.userDisabled) // User 999 disabled must be ignored
        assertTrue(github.isDomainEffective(mainDomain))

        val gist = github.domains.first { it.domain == "gist.github.com" }
        assertEquals(DomainState.FAILED_CODE, gist.state)
        assertEquals("1024", gist.rawState)
        assertTrue(gist.userSelected)
        assertTrue(github.isDomainEffective(gist))

        val raw = github.domains.first { it.domain == "raw.github.com" }
        assertTrue(raw.userDisabled)
        assertFalse(github.isDomainEffective(raw))
    }

    @Test
    fun detectsConflictsAndOwner() {
        val records = AppLinksParser.parse(sampleOutput, targetUserId = 0)
        val conflicts = AppLinksParser.computeConflicts(records)

        assertEquals(listOf("com.example.githubclient", "com.github.android"), conflicts["github.com"])
        assertNull(conflicts["gist.github.com"])
        assertEquals("com.github.android", AppLinksParser.findDomainOwner(records, "github.com"))
    }

    @Test
    fun parsesAndroid16IndentedOutputWithInlineUuidAndVerifiedInDisabled() {
        val android16 = """
              com.google.android.youtube:
                ID: 5c4c711a-cc84-4b93-a5a8-b5f275bd75fc
                Signatures: [5A:AD:2B:EE]
                Domain verification state:
                  youtu.be: verified
                  youtube.com: verified
                User 0:
                  Verification link handling allowed: true
                  Selection state:
                    Disabled:
                      youtu.be
                      youtube.com
              com.quark.browser 1ac93b2e-c6e5-42e2-bb6a-1d53a684ffff:
                User 0:
                  Verification link handling allowed: true
                  Selection state:
                    Disabled:
                      m.taobao.com
              com.github.android:
                ID: dd50fbf7-5d1d-4909-bb2e-95a41980ef38
                Signatures: [DF:08:C9:F2]
                Domain verification state:
                  *.ghe.com: verified
                  github.com: verified
                User 0:
                  Verification link handling allowed: false
                  Selection state:
                    Disabled:
                      *.ghe.com
                      github.com
        """.trimIndent()

        val records = AppLinksParser.parse(android16, targetUserId = 0)
        assertEquals(3, records.size)

        val yt = records.first { it.packageName == "com.google.android.youtube" }
        assertTrue(yt.linkHandlingAllowed)
        val ytDomain = yt.domains.first { it.domain == "youtube.com" }
        assertEquals(DomainState.VERIFIED, ytDomain.state)
        assertTrue(ytDomain.userDisabled)
        assertTrue(yt.isDomainEffective(ytDomain))
        assertEquals("com.google.android.youtube", AppLinksParser.findDomainOwner(records, "youtube.com"))

        val quark = records.first { it.packageName == "com.quark.browser" }
        assertEquals("1ac93b2e-c6e5-42e2-bb6a-1d53a684ffff", quark.domainVerificationId)
        val taobao = quark.domains.first { it.domain == "m.taobao.com" }
        assertEquals(DomainState.NONE, taobao.state)
        assertFalse(quark.isDomainEffective(taobao))

        val github = records.first { it.packageName == "com.github.android" }
        assertFalse(github.linkHandlingAllowed)
        val ghDomain = github.domains.first { it.domain == "github.com" }
        assertEquals(DomainState.VERIFIED, ghDomain.state)
        assertFalse(github.isDomainEffective(ghDomain))
        assertNull(AppLinksParser.findDomainOwner(records, "github.com"))
    }
}
