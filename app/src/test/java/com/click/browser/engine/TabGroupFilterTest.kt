package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabGroupFilterTest {

    private val work = TabGroup(id = "g1", name = "Work", color = 0xFF0000, tabIds = listOf("t1", "t2", "gone"))
    private val funGroup = TabGroup(id = "g2", name = "Fun", color = 0x00FF00, tabIds = listOf("t3"))
    private val groups = listOf(work, funGroup)

    @Test
    fun groupOfFindsMembership() {
        assertEquals(work, TabGroupFilter.groupOf(groups, "t2"))
        assertEquals(funGroup, TabGroupFilter.groupOf(groups, "t3"))
        assertNull(TabGroupFilter.groupOf(groups, "tX"))
        assertNull(TabGroupFilter.groupOf(emptyList(), "t1"))
    }

    @Test
    fun visibleTabIdsFiltersOnlyForExistingSelection() {
        assertNull(TabGroupFilter.visibleTabIds(groups, null))
        // Stale selection (group deleted) must not hide every tab.
        assertNull(TabGroupFilter.visibleTabIds(groups, "deleted-id"))
        assertEquals(setOf("t1", "t2", "gone"), TabGroupFilter.visibleTabIds(groups, "g1"))
    }

    @Test
    fun openCountIgnoresClosedTabs() {
        assertEquals(2, TabGroupFilter.openCount(work, setOf("t1", "t2", "t3")))
        assertEquals(0, TabGroupFilter.openCount(work, emptySet()))
        assertEquals(1, TabGroupFilter.openCount(funGroup, setOf("t3")))
    }
}
