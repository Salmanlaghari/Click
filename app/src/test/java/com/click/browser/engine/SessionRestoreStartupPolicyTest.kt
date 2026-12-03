package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRestoreStartupPolicyTest {
    @Test
    fun savedTabsAutomaticallyRestoreAfterAnOrdinaryCleanLaunch() {
        assertEquals(
            SessionRestoreStartupAction.AUTOMATIC_RESTORE,
            sessionRestoreStartupAction(savedTabCount = 2, clearOnExit = false)
        )
    }

    @Test
    fun savedTabsAutomaticallyRestoreAfterAnUncleanExitWithoutARepeatPrompt() {
        assertEquals(
            SessionRestoreStartupAction.AUTOMATIC_RESTORE,
            sessionRestoreStartupAction(savedTabCount = 1, clearOnExit = false)
        )
    }

    @Test
    fun clearOnExitAlwaysSuppressesSessionRestore() {
        assertEquals(
            SessionRestoreStartupAction.NONE,
            sessionRestoreStartupAction(savedTabCount = 2, clearOnExit = true)
        )
    }

    @Test
    fun emptySnapshotDoesNotTriggerRestore() {
        assertEquals(
            SessionRestoreStartupAction.NONE,
            sessionRestoreStartupAction(savedTabCount = 0, clearOnExit = false)
        )
    }

    @Test
    fun restoreDisabledByUserPreferenceSuppressesSessionRestore() {
        assertEquals(
            SessionRestoreStartupAction.NONE,
            sessionRestoreStartupAction(
                savedTabCount = 3,
                clearOnExit = false,
                restoreEnabled = false
            )
        )
    }

    // Home-prepend policy: a plain launch keeps a home tab at the front
    // of the restored list (the dashboard stays one tap away), but the
    // previously active restored tab keeps the selection — a returning
    // user lands back on their page (Prince's device report, 29 Nov
    // 2026). An external-link launch gets no home tab prepended; the
    // link lands in front instead.
    @Test
    fun plainLaunchPrependsHomeTab() {
        assertEquals(true, shouldPrependHomeTab(startViewUrl = null))
    }

    @Test
    fun externalLinkLaunchDoesNotPrependHomeTab() {
        assertEquals(
            false,
            shouldPrependHomeTab(startViewUrl = "https://example.com/article")
        )
    }
}
