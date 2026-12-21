package id.kakait.musemulti

import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.ProfileTransfer
import id.kakait.musemulti.data.QuotaInfo
import id.kakait.musemulti.data.RecoveryCode
import id.kakait.musemulti.update.GitHubUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun quotaPayloadParsed() {
        val q = QuotaInfo.parseBridgePayload(
            """{"planName":"Pro","weeklyUsedPercent":42,"weeklyResetText":"20 Des",""" +
                """"additionalUsedPercent":10,"additionalLeftText":"900 left",""" +
                """"additionalPermanent":true}"""
        )
        assertEquals(42, q?.weeklyUsedPercent)
        assertEquals("20 Des", q?.weeklyResetText)
        assertEquals(10, q?.additionalUsedPercent)
        assertTrue(q?.additionalPermanent == true)
    }

    @Test
    fun emptyQuotaPayloadRejected() {
        assertNull(QuotaInfo.parseBridgePayload("""{"planName":"Pro"}"""))
        assertNull(QuotaInfo.parseBridgePayload("bukan json"))
    }

    @Test
    fun unlimitedQuotaAcceptedWithoutPercents() {
        val q = QuotaInfo.parseBridgePayload(
            """{"planName":"Unlimited","unlimited":true}"""
        )
        assertTrue(q?.unlimited == true)
        assertNull(q?.weeklyUsedPercent)
        assertNull(q?.additionalUsedPercent)
    }

    @Test
    fun quotaWithoutPercentOrUnlimitedRejected() {
        val q = QuotaInfo.parseBridgePayload("""{"unlimited":false}""")
        assertNull(q)
    }

    @Test
    fun exportImportKeepsNameAndColorOnly() {
        val original = listOf(
            AccountProfile(name = "Utama", colorIndex = 2, detectedName = "Rahasia"),
            AccountProfile(name = "Cadangan", colorIndex = 5)
        )
        val exported = ProfileTransfer.exportJson(original)
        assertFalse(exported.contains("Rahasia"))
        val imported = ProfileTransfer.importJson(exported)
        assertEquals(2, imported.size)
        assertEquals("Utama", imported[0].name)
        assertEquals(2, imported[0].colorIndex)
        assertNotEquals(original[0].id, imported[0].id)
    }

    @Test
    fun museUrlValidation() {
        assertTrue(AccountProfile.isMuseUrl("https://muse.ai"))
        assertTrue(AccountProfile.isMuseUrl("https://app.muse.ai/chat/1"))
        assertTrue(AccountProfile.isMuseUrl("https://muse.ai:443/chat"))
        assertFalse(AccountProfile.isMuseUrl("https://muse.ai.evil.com"))
        assertFalse(AccountProfile.isMuseUrl("https://evil-muse.ai"))
        assertFalse(AccountProfile.isMuseUrl("https://muse.ai@evil.com"))
        assertFalse(AccountProfile.isMuseUrl("https://muse.ai:8443/chat"))
        assertFalse(AccountProfile.isMuseUrl("http://muse.ai"))
        assertFalse(AccountProfile.isMuseUrl(""))
    }

    @Test
    fun importRejectsUnknownFormatAndFutureVersion() {
        val badFormat = """{"format":"lain","version":1,"profiles":[]}"""
        assertTrue(runCatching { ProfileTransfer.importJson(badFormat) }.isFailure)
        val future = """{"format":"${ProfileTransfer.FORMAT}","version":99,"profiles":[]}"""
        assertTrue(runCatching { ProfileTransfer.importJson(future) }.isFailure)
        val trimmed = ProfileTransfer.importJson(
            """{"format":"${ProfileTransfer.FORMAT}","version":1,"profiles":[""" +
                """{"name":"  Nama Panjang ${"x".repeat(80)}  ","colorIndex":3}]}"""
        )
        assertEquals(48, trimmed.single().name.length)
        assertEquals(3, trimmed.single().colorIndex)
    }

    @Test
    fun recoveryCodeFormatAndNormalize() {
        val code = RecoveryCode.generate()
        assertEquals(14, code.length)
        assertEquals(2, code.count { it == '-' })
        assertEquals(
            RecoveryCode.normalize(code),
            RecoveryCode.normalize(code.lowercase().replace("-", " "))
        )
        assertEquals("ABCD-EFGH-JKMN", RecoveryCode.format("abcdefghjkmn"))
    }

    @Test
    fun versionComparison() {
        assertTrue(GitHubUpdate.isNewer("v0.1.1", "0.1.0"))
        assertTrue(GitHubUpdate.isNewer("v0.2.0", "0.1.0"))
        assertTrue(GitHubUpdate.isNewer("v1.0.0", "0.9.9"))
        assertFalse(GitHubUpdate.isNewer("v0.1.0", "0.1.0"))
        assertFalse(GitHubUpdate.isNewer("v0.1.0", "0.2.0"))
    }
}
