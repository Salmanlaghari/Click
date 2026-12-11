package com.click.browser.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The foreground paint watchdog (Prince, 2026-12-03: return to Click and
 * the tab is blank white forever, no card, Reload a no-op) may fire ONLY
 * for the exact silent-death shape: a live, selected, resumed tab with an
 * open session showing a real page, no load in flight, no recovery
 * already running, and zero signs of life during the grace period. Every
 * other shape must stand down — a healthy tab is never rebuilt under the
 * user.
 */
class GeckoForegroundPaintWatchdogTest {

    private fun fire(
        destroyed: Boolean = false,
        selected: Boolean = true,
        hostResumed: Boolean = true,
        sessionOpen: Boolean = true,
        hasRealPage: Boolean = true,
        loadInFlight: Boolean = false,
        recoveryRequired: Boolean = false,
        recoveryInProgress: Boolean = false,
        signOfLifeSeen: Boolean = false
    ): Boolean = foregroundPaintWatchdogShouldFire(
        destroyed = destroyed,
        selected = selected,
        hostResumed = hostResumed,
        sessionOpen = sessionOpen,
        hasRealPage = hasRealPage,
        loadInFlight = loadInFlight,
        recoveryRequired = recoveryRequired,
        recoveryInProgress = recoveryInProgress,
        signOfLifeSeen = signOfLifeSeen
    )

    @Test
    fun firesOnlyForTheSilentDeathShape() {
        assertTrue(fire())
    }

    @Test
    fun anySignOfLifeStandsItDown() {
        assertFalse(fire(signOfLifeSeen = true))
    }

    @Test
    fun aLoadInFlightExplainsTheQuietSurface() {
        assertFalse(fire(loadInFlight = true))
    }

    @Test
    fun backgroundOrUnselectedTabsAreNeverTouched() {
        assertFalse(fire(selected = false))
        assertFalse(fire(hostResumed = false))
    }

    @Test
    fun blankPagesAndClosedOrDestroyedSessionsAreIgnored() {
        assertFalse(fire(hasRealPage = false))
        assertFalse(fire(sessionOpen = false))
        assertFalse(fire(destroyed = true))
    }

    @Test
    fun aLoadStartedBeforeBackgroundingDoesNotBlockTheWatchdog() {
        // Renderer died silently mid-load while backgrounded: onPageStop
        // never arrives, so this load must not stand the watchdog down.
        assertFalse(
            geckoLoadInFlightBlocksPaintWatchdog(
                loadInFlight = true,
                loadStartedAtElapsedMs = 1_000L,
                lastBackgroundedAtElapsedMs = 2_000L,
                nowElapsedMs = 3_000L
            )
        )
    }

    @Test
    fun aYoungLoadStartedAfterBackgroundingStillBlocks() {
        assertTrue(
            geckoLoadInFlightBlocksPaintWatchdog(
                loadInFlight = true,
                loadStartedAtElapsedMs = 5_000L,
                lastBackgroundedAtElapsedMs = 2_000L,
                nowElapsedMs = 6_000L
            )
        )
        assertFalse(
            geckoLoadInFlightBlocksPaintWatchdog(
                loadInFlight = false,
                loadStartedAtElapsedMs = 5_000L,
                lastBackgroundedAtElapsedMs = 2_000L,
                nowElapsedMs = 6_000L
            )
        )
    }

    @Test
    fun aVeryOldLoadNeverBlocks() {
        assertFalse(
            geckoLoadInFlightBlocksPaintWatchdog(
                loadInFlight = true,
                loadStartedAtElapsedMs = 5_000L,
                lastBackgroundedAtElapsedMs = 2_000L,
                nowElapsedMs = 5_000L + GECKO_LOAD_IN_FLIGHT_STALE_MS
            )
        )
    }

    @Test
    fun anExistingRecoveryOwnsTheTab() {
        assertFalse(fire(recoveryRequired = true))
        assertFalse(fire(recoveryInProgress = true))
    }
}
