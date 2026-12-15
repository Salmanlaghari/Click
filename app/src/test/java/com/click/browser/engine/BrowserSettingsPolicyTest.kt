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

    // ---------- normalizeExceptionHost ----------

    @Test
    fun normalizeExceptionHost_validHosts() {
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("  Example.COM  "))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("www.example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com."))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("www.example.com."))
        assertEquals("sub.example.co.uk", BrowserSettingsPolicy.normalizeExceptionHost("sub.example.co.uk"))
    }

    @Test
    fun normalizeExceptionHost_stripsSchemePathAndPort() {
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("http://example.com"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("https://www.example.com/login"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("https://example.com:8080/path?x=1"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("example.com/path"))
        assertEquals("example.com", BrowserSettingsPolicy.normalizeExceptionHost("HTTPS://WWW.EXAMPLE.COM:443/"))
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
        assertEquals("file", BrowserSettingsPolicy.downloadDeleteModeValue(DownloadDeleteMode.DELETE_FILE))
        assertEquals("history", BrowserSettingsPolicy.downloadDeleteModeValue(DownloadDeleteMode.HISTORY_ONLY))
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
