package com.click.browser.engine

/**
 * Pure membership logic for surfacing tab groups in the tab switcher.
 * Groups store tab IDs ([TabGroup.tabIds]); a group may reference tabs
 * that have since closed, so every lookup is against the live tab set.
 */
object TabGroupFilter {

    /** The group [tabId] belongs to, or null. A tab is in at most one group. */
    fun groupOf(groups: List<TabGroup>, tabId: String): TabGroup? =
        groups.firstOrNull { tabId in it.tabIds }

    /**
     * IDs to keep when [selectedGroupId] is the active filter, or null when
     * no filtering applies (nothing selected, or the selected group no
     * longer exists — e.g. it was deleted while the switcher was open).
     */
    fun visibleTabIds(groups: List<TabGroup>, selectedGroupId: String?): Set<String>? {
        if (selectedGroupId == null) return null
        val group = groups.firstOrNull { it.id == selectedGroupId } ?: return null
        return group.tabIds.toSet()
    }

    /** How many of the group's tabs are currently open. */
    fun openCount(group: TabGroup, openTabIds: Set<String>): Int =
        group.tabIds.count { it in openTabIds }
}
