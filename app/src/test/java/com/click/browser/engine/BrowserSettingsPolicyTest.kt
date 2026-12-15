package com.click.browser.engine

import com.click.browser.engine.BrowserSettingsPolicy.DownloadDeleteAction
import com.click.browser.engine.BrowserSettingsPolicy.DownloadDeleteMode
import com.click.browser.engine.BrowserSettingsPolicy.LinkLaunch
import com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode
import com.click.browser.engine.BrowserSettingsPolicy.SavePasswordMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSettingsPolicyTest {

    // ---------- SavePasswordMode normalization / values ----------

    @Test
    fun savePasswordMode_defaultsToAsk() {
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode(null))
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode(""))
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode("   "))
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode("ask"))
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode("unknown"))
        assertEquals(SavePasswordMode.ASK, BrowserSettingsPolicy.normalizeSavePasswordMode("always"))
    }

    @Test
    fun savePasswordMode_neverValue() {
        assertEquals(SavePasswordMode.NEVER, BrowserSettingsPolicy.normalizeSavePasswordMode("never"))
        assertEquals(SavePasswordMode.NEVER, BrowserSettingsPolicy.normalizeSavePasswordMode(" NEVER "))
        assertEquals(SavePasswordMode.NEVER, BrowserSettingsPolicy.normalizeSavePasswordMode("Never"))
    }

    @Test
    fun savePasswordMode_valuesRoundTrip() {
        assertEquals("ask", BrowserSettingsPolicy.savePasswordModeValue(SavePasswordMode.ASK))
        assertEquals("never", BrowserSettingsPolicy.savePasswordModeValue(SavePasswordMode.NEVER))
        for (mode in SavePasswordMode.values()) {
            assertEquals(
                mode,
                BrowserSettingsPolicy.normalizeSavePasswordMode(
                    BrowserSettingsPolicy.savePasswordModeValue(mode)
                )
            )
        }
    }

    // ---------- shouldOfferPasswordSave ----------

    @Test
    fun shouldOffer_neverBlocks() {
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.NEVER, "example.com", emptySet()
            )
        )
    }

    @Test
    fun shouldOffer_askAllowsNormalHost() {
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "example.com", emptySet()
            )
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "sub.example.com", setOf("other.com")
            )
        )
    }

    @Test
    fun shouldOffer_blankOrNullHostNeverOffered() {
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, null, emptySet()))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "", emptySet()))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "   ", emptySet()))
    }

    @Test
    fun shouldOffer_exceptionExactMatch() {
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "example.com", setOf("example.com")
            )
        )
    }

    @Test
    fun shouldOffer_exceptionMatchesIgnoringWwwCaseAndTrailingDot() {
        val exceptions = setOf("example.com")
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "www.example.com", exceptions)
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "EXAMPLE.COM", exceptions)
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "Example.Com.", exceptions)
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "  www.EXAMPLE.com.  ", exceptions)
        )
    }

    @Test
    fun shouldOffer_exceptionWithWwwMatchesBareHost() {
        val exceptions = setOf("www.example.com")
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "example.com", exceptions)
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "WWW.Example.COM.", exceptions)
        )
    }

    @Test
    fun shouldOffer_doesNotMatchDifferentHosts() {
        val exceptions = setOf("example.com")
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "sub.example.com", exceptions)
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "notexample.com", exceptions)
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "example.org", exceptions)
        )
    }

    @Test
    fun shouldOffer_doubleWwwMatchesItselfNotBare() {
        val exceptions = setOf("www.www.example.com")
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "www.www.example.com", exceptions)
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "example.com", exceptions)
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "www.example.com", exceptions)
        )
        // Stored via normalize is idempotent and still matches double-www live host.
        val stored = BrowserSettingsPolicy.normalizeExceptionHost("www.www.example.com")!!
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "www.www.example.com", setOf(stored))
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "example.com", setOf(stored))
        )
    }

    @Test
    fun shouldOffer_idnPunycodeEquivalence() {
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "münchen.de", setOf("xn--mnchen-3ya.de")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "xn--mnchen-3ya.de", setOf("münchen.de")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "www.münchen.de", setOf("xn--mnchen-3ya.de")
            )
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "münchen.de", setOf("example.com")
            )
        )
    }

    @Test
    fun shouldOffer_ipv6BracketedAndBareMatch() {
        val exceptions = setOf("[::1]")
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "::1", exceptions))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "[::1]", exceptions))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "[::1]:8080", exceptions))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "https://[::1]:8080/path", exceptions))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "0:0:0:0:0:0:0:1", exceptions))
        assertTrue(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "[::2]", exceptions))
        assertTrue(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "example.com", exceptions))
    }

    @Test
    fun shouldOffer_userinfoAndNonHttpScheme() {
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "https://user:pass@example.com", setOf("example.com")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "https://example.com@evil.com", setOf("evil.com")
            )
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "https://example.com@evil.com", setOf("example.com")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "ftp://example.com", setOf("example.com")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "ftp://example.com:21/path", setOf("example.com")
            )
        )
    }

    @Test
    fun shouldOffer_underscoreAndValidIpv4() {
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "_dmarc.example.com", setOf("_dmarc.example.com")
            )
        )
        assertFalse(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "192.168.1.1", setOf("192.168.1.1")
            )
        )
        assertTrue(
            BrowserSettingsPolicy.shouldOfferPasswordSave(
                SavePasswordMode.ASK, "192.168.1.2", setOf("192.168.1.1")
            )
        )
    }

    @Test
    fun shouldOffer_localhostSingleLabelStillWorks() {
        assertTrue(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "localhost", emptySet()))
        assertFalse(BrowserSettingsPolicy.shouldOfferPasswordSave(SavePasswordMode.ASK, "localhost", setOf("localhost")))
    }

    // ---------- normalizeExceptionHost ----------

    @Test
    fun normalizeExceptionHost_validHosts() {
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("  Example.COM  "))
        // www. is preserved by normalize (canonical comparison strips exactly one).
        assertEquals("www.example.com", BrowserSettingsPolicy.normalizeExceptionHost("www.example.com"))
        assertEquals("www.www.example.com", BrowserSettingsPolicy.normalizeExceptionHost("www.www.example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com."))
        assertEquals("www.example.com", BrowserSettingsPolicy.normalizeExceptionHost("www.example.com."))
        assertEquals("sub.example.co.uk", BrowserSettingsPolicy.normalizeExceptionHost("sub.example.co.uk"))
    }

    @Test
    fun normalizeExceptionHost_idempotent() {
        for (input in listOf("www.example.com", "www.www.example.com", "example.com", "münchen.de", "[::1]", "::1", "192.168.1.1", "_dmarc.example.com")) {
            val once = BrowserSettingsPolicy.normalizeExceptionHost(input)
            assertEquals("not null for $input", true, once != null)
            assertEquals(once, BrowserSettingsPolicy.normalizeExceptionHost(once))
        }
    }

    @Test
    fun normalizeExceptionHost_stripsSchemePathAndPort() {
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("http://example.com"))
        assertEquals("www.example.com", BrowserSettingsPolicy.normalizeExceptionHost("https://www.example.com/login"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("https://example.com:8080/path?x=1"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com/path"))
        assertEquals("www.example.com", BrowserSettingsPolicy.normalizeExceptionHost("HTTPS://WWW.EXAMPLE.COM:443/"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("ftp://example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("https://user:pass@example.com"))
        assertEquals("evil.com", BrowserSettingsPolicy.normalizeExceptionHost("https://example.com@evil.com"))
    }

    @Test
    fun normalizeExceptionHost_idnToPunycode() {
        assertEquals("xn--mnchen-3ya.de", BrowserSettingsPolicy.normalizeExceptionHost("münchen.de"))
        assertEquals("xn--mnchen-3ya.de", BrowserSettingsPolicy.normalizeExceptionHost("MÜNCHEN.DE"))
        assertEquals("xn--mnchen-3ya.de", BrowserSettingsPolicy.normalizeExceptionHost("xn--mnchen-3ya.de"))
        assertEquals("www.xn--mnchen-3ya.de", BrowserSettingsPolicy.normalizeExceptionHost("www.münchen.de"))
    }

    @Test
    fun normalizeExceptionHost_ipv6AndIpv4() {
        assertEquals("[::1]", BrowserSettingsPolicy.normalizeExceptionHost("[::1]"))
        assertEquals("[::1]", BrowserSettingsPolicy.normalizeExceptionHost("::1"))
        assertEquals("[::1]", BrowserSettingsPolicy.normalizeExceptionHost("[::1]:8080"))
        assertEquals("[::1]", BrowserSettingsPolicy.normalizeExceptionHost("https://[::1]:8080/path"))
        assertEquals("192.168.1.1", BrowserSettingsPolicy.normalizeExceptionHost("192.168.1.1"))
        assertEquals("192.168.1.1", BrowserSettingsPolicy.normalizeExceptionHost("192.168.1.1:8080"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("[not-ipv6]"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("[::1"))
    }

    @Test
    fun normalizeExceptionHost_underscoreAccepted() {
        assertEquals("_dmarc.example.com", BrowserSettingsPolicy.normalizeExceptionHost("_dmarc.example.com"))
        assertEquals("my_host.example.com", BrowserSettingsPolicy.normalizeExceptionHost("my_host.example.com"))
    }

    @Test
    fun normalizeExceptionHost_invalidHostsReturnNull() {
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost(null))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost(""))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("   "))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("localhost"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("www.localhost"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("not a host.com"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("exa mple.com"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost(".example.com"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("example..com"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("."))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("https://"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("-example.com"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("example-.com"))
    }

    @Test
    fun normalizeExceptionHost_rejectsNumericAndInvalidIpForms() {
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("example.123"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("999.999.999.999"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("1.2.3.4.5"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("0x7f.0.0.1"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("256.1.1.1"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("1.2.3"))
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost("12345"))
        // Valid IPv4 is still accepted.
        assertEquals("192.168.1.1", BrowserSettingsPolicy.normalizeExceptionHost("192.168.1.1"))
        assertEquals("10.0.0.1", BrowserSettingsPolicy.normalizeExceptionHost("10.0.0.1"))
    }

    @Test
    fun normalizeExceptionHost_rejectsOversizedLabelAndTotal() {
        val label64 = "a".repeat(64) + ".com"
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost(label64))
        val label63 = "a".repeat(63) + ".com"
        assertEquals(label63, BrowserSettingsPolicy.normalizeExceptionHost(label63))
        val total254 = ("a".repeat(63) + ".") + ("b".repeat(63) + ".") + ("c".repeat(63) + ".") + ("d".repeat(61) + ".com")
        // total254 is 254 chars including final ".com"; ensure >253.
        assertTrue(total254.length > 253)
        assertNull(BrowserSettingsPolicy.normalizeExceptionHost(total254))
        val total253Host = ("a".repeat(63) + ".") + ("b".repeat(63) + ".") + ("c".repeat(63) + ".") + "d".repeat(57) + ".com"
        assertEquals(253, total253Host.length)
        assertEquals(total253Host, BrowserSettingsPolicy.normalizeExceptionHost(total253Host))
    }

    // ---------- OpenLinksMode normalization / values ----------

    @Test
    fun openLinksMode_defaultsToAsk() {
        assertEquals(OpenLinksMode.ASK, BrowserSettingsPolicy.normalizeOpenLinksMode(null))
        assertEquals(OpenLinksMode.ASK, BrowserSettingsPolicy.normalizeOpenLinksMode(""))
        assertEquals(OpenLinksMode.ASK, BrowserSettingsPolicy.normalizeOpenLinksMode("ask"))
        assertEquals(OpenLinksMode.ASK, BrowserSettingsPolicy.normalizeOpenLinksMode("unknown"))
    }

    @Test
    fun openLinksMode_openAndNeverValues() {
        assertEquals(OpenLinksMode.OPEN, BrowserSettingsPolicy.normalizeOpenLinksMode("open"))
        assertEquals(OpenLinksMode.OPEN, BrowserSettingsPolicy.normalizeOpenLinksMode(" OPEN "))
        assertEquals(OpenLinksMode.NEVER, BrowserSettingsPolicy.normalizeOpenLinksMode("never"))
        assertEquals(OpenLinksMode.NEVER, BrowserSettingsPolicy.normalizeOpenLinksMode("Never"))
    }

    @Test
    fun openLinksMode_valuesRoundTrip() {
        assertEquals("ask", BrowserSettingsPolicy.openLinksModeValue(OpenLinksMode.ASK))
        assertEquals("open", BrowserSettingsPolicy.openLinksModeValue(OpenLinksMode.OPEN))
        assertEquals("never", BrowserSettingsPolicy.openLinksModeValue(OpenLinksMode.NEVER))
        for (mode in OpenLinksMode.values()) {
            assertEquals(
                mode,
                BrowserSettingsPolicy.normalizeOpenLinksMode(
                    BrowserSettingsPolicy.openLinksModeValue(mode)
                )
            )
        }
    }

    // ---------- linkLaunch ----------

    @Test
    fun linkLaunch_allCombinations() {
        // NEVER always blocks.
        assertEquals(LinkLaunch.BLOCK, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.NEVER, hasUserGesture = true))
        assertEquals(LinkLaunch.BLOCK, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.NEVER, hasUserGesture = false))

        // OPEN always launches immediately.
        assertEquals(LinkLaunch.LAUNCH_NOW, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.OPEN, hasUserGesture = true))
        assertEquals(LinkLaunch.LAUNCH_NOW, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.OPEN, hasUserGesture = false))

        // ASK launches only with a user gesture, otherwise asks first.
        assertEquals(LinkLaunch.LAUNCH_NOW, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.ASK, hasUserGesture = true))
        assertEquals(LinkLaunch.LAUNCH_NOW, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.ASK, hasUserGesture = false))

        assertEquals(LinkLaunch.ASK_FIRST, BrowserSettingsPolicy.linkLaunch(OpenLinksMode.ASK, hasUserGesture = false))
    }

    // ---------- DownloadDeleteMode normalization / values / action mapping ----------

    @Test
    fun downloadDeleteMode_defaultsToAsk() {
        assertEquals(DownloadDeleteMode.ASK, BrowserSettingsPolicy.normalizeDownloadDeleteMode(null))
        assertEquals(DownloadDeleteMode.ASK, BrowserSettingsPolicy.normalizeDownloadDeleteMode(""))
        assertEquals(DownloadDeleteMode.ASK, BrowserSettingsPolicy.normalizeDownloadDeleteMode("ask"))
        assertEquals(DownloadDeleteMode.ASK, BrowserSettingsPolicy.normalizeDownloadDeleteMode("unknown"))
    }

    @Test
    fun downloadDeleteMode_fileAndHistoryValues() {
        assertEquals(DownloadDeleteMode.DELETE_FILE, BrowserSettingsPolicy.normalizeDownloadDeleteMode("file"))
        assertEquals(DownloadDeleteMode.DELETE_FILE, BrowserSettingsPolicy.normalizeDownloadDeleteMode(" FILE "))
        assertEquals(DownloadDeleteMode.HISTORY_ONLY, BrowserSettingsPolicy.normalizeDownloadDeleteMode("history"))
        assertEquals(DownloadDeleteMode.HISTORY_ONLY, BrowserSettingsPolicy.normalizeDownloadDeleteMode("History"))
    }

    @Test
    fun downloadDeleteMode_valuesRoundTrip() {
        assertEquals("ask", BrowserSettingsPolicy.downloadDeleteModeValue(DownloadDeleteMode.ASK))
        assertEquals("never", BrowserSettingsPolicy.downloadDeleteModeValue(DownloadDeleteMode.NEVER))
        for (mode in DownloadDeleteMode.values()) {
            assertEquals(
                mode,
                BrowserSettingsPolicy.normalizeDownloadDeleteMode(
                    BrowserSettingsPolicy.downloadDeleteModeValue(mode)
                )
            )
        }
    }

    @Test
    fun downloadDeleteAction_mapping() {
        assertEquals(
            DownloadDeleteAction.ASK_USER,
            BrowserSettingsPolicy.downloadDeleteAction(DownloadDeleteMode.ASK)
        )
        assertEquals(
            DownloadDeleteAction.DELETE_FILE_AND_HISTORY,
            BrowserSettingsPolicy.downloadDeleteAction(DownloadDeleteMode.DELETE_FILE)
        )
        assertEquals(
            DownloadDeleteAction.HISTORY_ONLY,
            BrowserSettingsPolicy.downloadDeleteAction(DownloadDeleteMode.HISTORY_ONLY)
        )
    }
}
