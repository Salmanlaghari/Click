package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class FindInPagePolicyTest {

    @Test
    fun blankAndWhitespaceQueriesClearMatches() {
        assertEquals(FindInPageAction.Clear, FindInPagePolicy.actionForQuery(""))
        assertEquals(FindInPageAction.Clear, FindInPagePolicy.actionForQuery(" \t\n "))
    }

    @Test
    fun nonBlankQueryIsPassedThroughUnchanged() {
        assertEquals(
            FindInPageAction.Search("  browser text  "),
            FindInPagePolicy.actionForQuery("  browser text  ")
        )
    }

    @Test
    fun matchLabelFormatsPositionAndClamps() {
        assertEquals("No results", FindInPagePolicy.matchLabel(0, 0))
        assertEquals("No results", FindInPagePolicy.matchLabel(3, -1))
        assertEquals("1 of 12", FindInPagePolicy.matchLabel(1, 12))
        assertEquals("3 of 12", FindInPagePolicy.matchLabel(3, 12))
        assertEquals("12 of 12", FindInPagePolicy.matchLabel(12, 12))
        // Stale engine reports are clamped into range.
        assertEquals("1 of 4", FindInPagePolicy.matchLabel(0, 4))
        assertEquals("4 of 4", FindInPagePolicy.matchLabel(9, 4))
    }

    @Test
    fun dismissClearsMatchesBeforeHidingTheDialog() {
        val events = mutableListOf<String>()

        FindInPagePolicy.dismiss(
            clearMatches = { events.add("clear") },
            hideDialog = { events.add("hide") }
        )

        assertEquals(listOf("clear", "hide"), events)
    }
}
