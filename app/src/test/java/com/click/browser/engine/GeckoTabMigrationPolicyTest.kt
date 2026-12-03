package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeckoTabMigrationPolicyTest {
    @Test
    fun restorableSnapshotPreservesEngineAndActiveIndexAfterFilteringPrivateTabs() {
        val (tabs, activeIndex) = buildRestorableSnapshot(
            tabStates = listOf(
                RestorableTabState(
                    url = "https://example.com/",
                    title = "WebView tab",
                    isIncognito = false,
                    engine = BrowserTabEngine.WEBVIEW
                ),
                RestorableTabState(
                    url = "https://private.example/",
                    title = "Private tab",
                    isIncognito = true,
                    engine = BrowserTabEngine.WEBVIEW
                ),
                RestorableTabState(
                    url = "https://gecko.example/",
                    title = "Gecko tab",
                    isIncognito = false,
                    engine = BrowserTabEngine.GECKOVIEW,
                    geckoSessionState = "serialized-gecko-state"
                ),
                RestorableTabState(
                    url = "about:blank",
                    title = "Blank",
                    isIncognito = false,
                    engine = BrowserTabEngine.GECKOVIEW
                )
            ),
            activeIdx = 2
        )

        assertEquals(2, tabs.size)
        assertEquals("https://example.com/", tabs[0].url)
        assertEquals(BrowserTabEngine.WEBVIEW, tabs[0].engine)
        assertEquals("https://gecko.example/", tabs[1].url)
        assertEquals(BrowserTabEngine.GECKOVIEW, tabs[1].engine)
        assertEquals("serialized-gecko-state", tabs[1].geckoSessionState)
        assertEquals(null, tabs[0].geckoSessionState)
        assertEquals(1, activeIndex)
    }

    @Test
    fun oversizedGeckoStateFallsBackToUrlAndTitleOnly() {
        val oversized = "x".repeat(SessionRestore.MAX_GECKO_STATE_CHARS + 1)
        val (tabs, _) = buildRestorableSnapshot(
            tabStates = listOf(
                RestorableTabState(
                    url = "https://example.com/",
                    title = "Example",
                    isIncognito = false,
                    engine = BrowserTabEngine.GECKOVIEW,
                    geckoSessionState = oversized
                )
            ),
            activeIdx = 0
        )

        assertEquals(1, tabs.size)
        assertEquals(null, tabs.single().geckoSessionState)
    }

    @Test
    fun oldSavedTabRecordsDefaultToGeckoView() {
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            SavedTab(url = "https://legacy.example/", title = "Legacy").engine
        )
    }

    // Engine policy (Prince's order, 2026-12-03): Simple regular tabs run
    // on the system Chromium (WebView); every other profile's regular tabs
    // and ALL private tabs run on GeckoView.
    @Test
    fun simpleRegularTabsDefaultToWebViewOtherModesToGecko() {
        assertEquals(
            BrowserTabEngine.WEBVIEW,
            defaultBrowserTabEngine(BrowserMode.SIMPLE, isIncognito = false)
        )
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            defaultBrowserTabEngine(BrowserMode.ADVANCED, isIncognito = false)
        )
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            defaultBrowserTabEngine(BrowserMode.DEVELOPER, isIncognito = false)
        )
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            defaultBrowserTabEngine(BrowserMode.HACK, isIncognito = false)
        )
    }

    @Test
    fun privateTabsDefaultToGeckoInEveryMode() {
        for (mode in BrowserMode.entries) {
            assertEquals(
                BrowserTabEngine.GECKOVIEW,
                defaultBrowserTabEngine(mode, isIncognito = true)
            )
        }
    }

    @Test
    fun restoredRegularTabsTakeTheirProfilesDefaultEngine() {
        assertEquals(
            BrowserTabEngine.WEBVIEW,
            migrateRestoredRegularTabEngine(BrowserTabEngine.WEBVIEW, BrowserMode.SIMPLE)
        )
        assertEquals(
            BrowserTabEngine.WEBVIEW,
            migrateRestoredRegularTabEngine(BrowserTabEngine.GECKOVIEW, BrowserMode.SIMPLE)
        )
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            migrateRestoredRegularTabEngine(BrowserTabEngine.WEBVIEW, BrowserMode.ADVANCED)
        )
        assertEquals(
            BrowserTabEngine.GECKOVIEW,
            migrateRestoredRegularTabEngine(BrowserTabEngine.GECKOVIEW, BrowserMode.ADVANCED)
        )
    }

    @Test
    fun geckoContextsAreIsolatedPerModeProfile() {
        // Per-mode profiles: every mode gets its own Gecko storage partition.
        // SIMPLE and ADVANCED keep their historical ids so existing users keep
        // their signed-in sessions; DEVELOPER and HACK start fresh by design.
        assertEquals("click-profile-default", geckoContextIdFor(BrowserMode.SIMPLE))
        assertEquals("click-profile-advanced", geckoContextIdFor(BrowserMode.ADVANCED))
        assertEquals("click-profile-developer", geckoContextIdFor(BrowserMode.DEVELOPER))
        assertEquals("click-profile-hack", geckoContextIdFor(BrowserMode.HACK))
        assertEquals(
            BrowserMode.values().size,
            BrowserMode.values().map { geckoContextIdFor(it) }.distinct().size
        )
    }

    @Test
    fun exitCleanupIncludesBootAndUsedContextsAndDeduplicates() {
        val defaultProfile = geckoContextIdFor(BrowserMode.SIMPLE)
        val advancedProfile = geckoContextIdFor(BrowserMode.ADVANCED)

        assertEquals(
            listOf(defaultProfile),
            geckoContextIdsToClearOnExit(BrowserMode.SIMPLE, emptyList())
        )
        assertEquals(
            listOf(defaultProfile, advancedProfile),
            geckoContextIdsToClearOnExit(BrowserMode.SIMPLE, listOf(advancedProfile))
        )
        assertEquals(
            listOf(advancedProfile, defaultProfile),
            geckoContextIdsToClearOnExit(BrowserMode.ADVANCED, listOf(defaultProfile))
        )
        assertEquals(
            listOf(defaultProfile),
            geckoContextIdsToClearOnExit(
                BrowserMode.SIMPLE,
                listOf(defaultProfile, defaultProfile)
            )
        )
        assertEquals(
            listOf(
                defaultProfile,
                geckoContextIdFor(BrowserMode.DEVELOPER),
                geckoContextIdFor(BrowserMode.HACK)
            ),
            geckoContextIdsToClearOnExit(
                BrowserMode.SIMPLE,
                listOf(geckoContextIdFor(BrowserMode.DEVELOPER), geckoContextIdFor(BrowserMode.HACK))
            )
        )
    }

    @Test
    fun targetBlankAllowsWebPagesAndBlankButRejectsExecutableOrExternalSchemes() {
        assertTrue(isAllowedGeckoNewWindowUri("https://example.com/path"))
        assertTrue(isAllowedGeckoNewWindowUri("http://example.org/"))
        assertTrue(isAllowedGeckoNewWindowUri("about:blank"))
        assertFalse(isAllowedGeckoNewWindowUri("javascript:alert(1)"))
        assertFalse(isAllowedGeckoNewWindowUri("file:///etc/passwd"))
        assertFalse(isAllowedGeckoNewWindowUri("intent://open"))
    }

    @Test
    fun targetBlankMustNotBypassNavigationPolicyUrlChanges() {
        assertTrue(shouldAcceptGeckoNewWindowUri("https://example.com/", "https://example.com/"))
        assertTrue(shouldAcceptGeckoNewWindowUri("about:blank", "about:blank"))
        assertFalse(shouldAcceptGeckoNewWindowUri("http://example.com/", "https://example.com/"))
        assertFalse(shouldAcceptGeckoNewWindowUri("https://example.com/?utm_source=x", "https://example.com/"))
        assertFalse(shouldAcceptGeckoNewWindowUri("javascript:alert(1)", "javascript:alert(1)"))
    }

    @Test
    fun adoptedChildSessionIsOpenedAndNavigatedOnlyByGecko() {
        assertEquals(
            GeckoSessionStartupPlan(openLocally = false, restoreSavedState = false, loadInitialUrl = false),
            geckoSessionStartupPlan(
                adoptedChildSession = true,
                hasRestorableState = true,
                initialUrl = "https://child.example/"
            )
        )
    }

    @Test
    fun initialUrlLoadIsRestoreOnlyForTabsThatAlreadyHadThePage() {
        val urlOnlyPlan = geckoSessionStartupPlan(false, false, "https://restored.example/")
        // Restored snapshot tab whose Gecko state did not survive: its
        // URL-only first load is a re-display and gets restore protection.
        assertTrue(geckoInitialUrlLoadIsRestore(urlOnlyPlan, tabAlreadyHadPage = true))
        // A brand-new tab opening the same URL is a fresh navigation: a
        // failure must surface normally, never be silently retried.
        assertFalse(geckoInitialUrlLoadIsRestore(urlOnlyPlan, tabAlreadyHadPage = false))
        // State restores already carry their own marking, and blank or
        // adopted sessions load nothing here at all.
        assertFalse(
            geckoInitialUrlLoadIsRestore(
                geckoSessionStartupPlan(false, true, "https://restored.example/"),
                tabAlreadyHadPage = true
            )
        )
        assertFalse(
            geckoInitialUrlLoadIsRestore(
                geckoSessionStartupPlan(false, false, "about:blank"),
                tabAlreadyHadPage = true
            )
        )
        assertFalse(
            geckoInitialUrlLoadIsRestore(
                geckoSessionStartupPlan(true, false, "https://child.example/"),
                tabAlreadyHadPage = true
            )
        )
    }

    @Test
    fun ordinarySessionOpensOnceAndChoosesRestoreStateOrInitialUrl() {
        assertEquals(
            GeckoSessionStartupPlan(openLocally = true, restoreSavedState = true, loadInitialUrl = false),
            geckoSessionStartupPlan(false, true, "https://restored.example/")
        )
        assertEquals(
            GeckoSessionStartupPlan(openLocally = true, restoreSavedState = false, loadInitialUrl = true),
            geckoSessionStartupPlan(false, false, "https://new.example/")
        )
        assertEquals(
            GeckoSessionStartupPlan(openLocally = true, restoreSavedState = false, loadInitialUrl = false),
            geckoSessionStartupPlan(false, false, "about:blank")
        )
    }
}
