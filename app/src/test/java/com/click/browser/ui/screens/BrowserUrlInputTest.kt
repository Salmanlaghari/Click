package com.click.browser.ui.screens

import com.click.browser.engine.ModePersonalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserUrlInputTest {
    @Test
    fun uppercaseAndMixedCaseHttpSchemesArePreservedAsUrls() {
        var searchCalled = false
        val searchUrl: (String, String) -> String = { _, _ ->
            searchCalled = true
            "https://search.example/?q=unexpected"
        }

        assertEquals(
            "HTTPS://example.com/path?q=one",
            formatBrowserInputUrl("HTTPS://example.com/path?q=one", "Google", searchUrl)
        )
        assertEquals(
            "HtTp://example.com/path",
            formatBrowserInputUrl("HtTp://example.com/path", "Google", searchUrl)
        )
        assertFalse(searchCalled)
    }

    @Test
    fun plainHostAndSearchTextKeepTheirExistingBehavior() {
        assertEquals(
            "https://example.com",
            formatBrowserInputUrl("example.com", "Google") { _, _ -> error("Host should not search") }
        )

        var receivedEngine = ""
        var receivedQuery = ""
        val result = formatBrowserInputUrl("two words", "DuckDuckGo") { engine, query ->
            receivedEngine = engine
            receivedQuery = query
            "https://duckduckgo.com/?q=$query"
        }

        assertEquals("DuckDuckGo", receivedEngine)
        assertEquals("two+words", receivedQuery)
        assertEquals("https://duckduckgo.com/?q=two+words", result)
    }

    @Test
    fun googleAddressQueryEncodesPunctuationAndUnicodeForSelectedProvider() {
        val query = """C++ "quotes" & 50% #1? café"""
        val result = formatBrowserInputUrl(query, "Google") { engine, encodedQuery ->
            assertEquals("Google", engine)
            ModePersonalization.searchUrl(engine, encodedQuery)
        }

        assertEquals(
            "https://www.google.com/search?q=C%2B%2B+%22quotes%22+%26+50%25+%231%3F+caf%C3%A9",
            result
        )
    }

    @Test
    fun displayUrlForBarShowsHostOnly() {
        assertEquals("example.com", displayUrlForBar("https://example.com"))
        assertEquals("example.com", displayUrlForBar("https://example.com/"))
        assertEquals("example.com", displayUrlForBar("http://example.com"))
        // Deep pages: path and query are dropped, host only.
        assertEquals(
            "en.wikipedia.org",
            displayUrlForBar("https://en.wikipedia.org/wiki/Click")
        )
        assertEquals(
            "shop.example.pk",
            displayUrlForBar("https://shop.example.pk/item/42?color=blue")
        )
        // A leading www. is stripped; other subdomains stay.
        assertEquals("example.com", displayUrlForBar("https://www.example.com/a?b=1"))
        assertEquals("example.com", displayUrlForBar("https://WWW.example.com/"))
        // Port stays (it is part of where the page lives); userinfo goes.
        assertEquals(
            "example.com:8080",
            displayUrlForBar("http://example.com:8080/a")
        )
        assertEquals("example.com:8080", displayUrlForBar("http://example.com:8080"))
        assertEquals("example.com", displayUrlForBar("https://user@example.com/x"))
        assertEquals(
            "Example.COM",
            displayUrlForBar("HTTPS://Example.COM/Path")
        )
        assertEquals("example.com", displayUrlForBar("HtTp://example.com/"))
    }

    @Test
    fun displayUrlForBarLeavesNonWebValuesUntouched() {
        assertEquals("", displayUrlForBar(""))
        assertEquals("about:blank", displayUrlForBar("about:blank"))
        assertEquals("click://settings", displayUrlForBar("click://settings"))
    }

    @Test
    fun clickInternalSchemeRemainsNormalizedForNativeInterception() {
        assertEquals(
            "click://settings",
            formatBrowserInputUrl("CLICK://Settings", "Google") { _, _ -> error("Internal page should not search") }
        )
        assertTrue(formatBrowserInputUrl("https://example.com", "Google") { _, _ -> error("URL should not search") }.startsWith("https://"))
    }

}
