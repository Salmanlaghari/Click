package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The minimise → return blank-tab fix (Prince's device report, 30 Nov
 * 2026): a blank report from a reopened/state-restored Gecko session must
 * never un-know the real page a tab is on.
 */
class GeckoKnownPageUrlPolicyTest {

    private val page = "https://muse.ai/login"

    @Test
    fun blankReportNeverOverwritesARealPage() {
        assertEquals(page, geckoKnownPageUrlAfterReport(page, "about:blank", explicitBlankLoad = false))
        assertEquals(page, geckoKnownPageUrlAfterReport(page, "", explicitBlankLoad = false))
    }

    @Test
    fun explicitBlankLoadMayReplaceTheKnownPage() {
        assertEquals(
            "about:blank",
            geckoKnownPageUrlAfterReport(page, "about:blank", explicitBlankLoad = true)
        )
    }

    @Test
    fun realReportsAlwaysReplaceTheKnownPage() {
        val next = "https://example.com/next"
        assertEquals(next, geckoKnownPageUrlAfterReport(page, next, explicitBlankLoad = false))
        assertEquals(next, geckoKnownPageUrlAfterReport("about:blank", next, explicitBlankLoad = false))
    }

    @Test
    fun blankReportOnABlankTabStaysBlank() {
        assertEquals(
            "about:blank",
            geckoKnownPageUrlAfterReport("about:blank", "about:blank", explicitBlankLoad = false)
        )
        assertEquals("", geckoKnownPageUrlAfterReport("", "", explicitBlankLoad = false))
    }

    @Test
    fun nonHttpKnownPagesAreNotProtected() {
        // Extension pages and other internal URLs keep the old behaviour:
        // any report replaces them.
        val extensionPage = "moz-extension://abc/options.html"
        assertEquals(
            "about:blank",
            geckoKnownPageUrlAfterReport(extensionPage, "about:blank", explicitBlankLoad = false)
        )
    }

    @Test
    fun spuriousBlankPredicateMatchesThePolicy() {
        assertTrue(isSpuriousBlankUrlReport("about:blank", page))
        assertTrue(isSpuriousBlankUrlReport("", page))
        assertFalse(isSpuriousBlankUrlReport("about:blank", "about:blank"))
        assertFalse(isSpuriousBlankUrlReport(page, page))
        assertFalse(isSpuriousBlankUrlReport("about:blank", "moz-extension://abc/options.html"))
    }
}
