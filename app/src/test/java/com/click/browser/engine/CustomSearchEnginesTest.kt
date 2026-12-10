package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CustomSearchEnginesTest {

    private val wiki = CustomSearchEngine("Wiki", "https://en.wikipedia.org/w/index.php?search=%s")

    @Test
    fun validateAcceptsWellFormedEngine() {
        assertNull(CustomSearchEngines.validate(wiki.name, wiki.template, emptyList()))
        assertNull(
            CustomSearchEngines.validate("Docs", "http://docs.example.com/find/%s/all", listOf(wiki))
        )
    }

    @Test
    fun validateRejectsBadNames() {
        assertNotNull(CustomSearchEngines.validate("  ", wiki.template, emptyList()))
        // Built-in names are taken (selection is by name).
        assertNotNull(CustomSearchEngines.validate("google", wiki.template, emptyList()))
        assertNotNull(CustomSearchEngines.validate("DuckDuckGo", wiki.template, emptyList()))
        // Duplicate custom name, case-insensitive.
        assertNotNull(CustomSearchEngines.validate("WIKI", "https://x.example/?q=%s", listOf(wiki)))
    }

    @Test
    fun validateRejectsBadTemplates() {
        // Missing placeholder.
        assertNotNull(CustomSearchEngines.validate("X", "https://x.example/search", emptyList()))
        // Non-web scheme.
        assertNotNull(CustomSearchEngines.validate("X", "ftp://x.example/%s", emptyList()))
        // No host.
        assertNotNull(CustomSearchEngines.validate("X", "https:///%s", emptyList()))
        // Garbage.
        assertNotNull(CustomSearchEngines.validate("X", "not a url %s", emptyList()))
    }

    @Test
    fun validateCapsTheList() {
        val full = (1..CustomSearchEngines.MAX_CUSTOM).map {
            CustomSearchEngine("E$it", "https://e$it.example/?q=%s")
        }
        assertNotNull(CustomSearchEngines.validate("OneMore", "https://m.example/?q=%s", full))
    }

    @Test
    fun buildUrlSubstitutesEncodedQuery() {
        assertEquals(
            "https://en.wikipedia.org/w/index.php?search=karachi%20weather",
            CustomSearchEngines.buildUrl(wiki.template, "karachi%20weather")
        )
    }

    @Test
    fun encodeDecodeRoundTripsAndToleratesGarbage() {
        val list = listOf(wiki, CustomSearchEngine("Docs", "http://docs.example.com/find/%s/all"))
        assertEquals(list, CustomSearchEngines.decode(CustomSearchEngines.encode(list)))
        assertEquals(emptyList<CustomSearchEngine>(), CustomSearchEngines.decode(null))
        assertEquals(emptyList<CustomSearchEngine>(), CustomSearchEngines.decode(""))
        assertEquals(emptyList<CustomSearchEngine>(), CustomSearchEngines.decode("not json"))
        // Entries without a placeholder are dropped, valid ones survive.
        val mixed = """[{"name":"Bad","template":"https://b.example/"},{"name":"Ok","template":"https://ok.example/?q=%s"}]"""
        assertEquals(
            listOf(CustomSearchEngine("Ok", "https://ok.example/?q=%s")),
            CustomSearchEngines.decode(mixed)
        )
    }

    @Test
    fun searchUrlResolvesCustomsBeforeFallback() {
        val customs = listOf(wiki)
        assertEquals(
            "https://en.wikipedia.org/w/index.php?search=test",
            ModePersonalization.searchUrl("Wiki", "test", customs)
        )
        // Built-ins still win their own names even with customs present.
        assertEquals(
            "https://www.google.com/search?q=test",
            ModePersonalization.searchUrl("Google", "test", customs)
        )
        // Unknown names keep the historical Google fallback.
        assertEquals(
            "https://www.google.com/search?q=test",
            ModePersonalization.searchUrl("Nope", "test", customs)
        )
    }

    @Test
    fun searchUrlResolvesCustomNamesCaseInsensitively() {
        // Validation/add/remove treat custom names case-insensitively, so a
        // saved selection with different casing must still resolve.
        val customs = listOf(wiki)
        assertEquals(
            "https://en.wikipedia.org/w/index.php?search=test",
            ModePersonalization.searchUrl("wiki", "test", customs)
        )
        assertEquals(
            "https://en.wikipedia.org/w/index.php?search=test",
            ModePersonalization.searchUrl("WIKI", "test", customs)
        )
    }
}
