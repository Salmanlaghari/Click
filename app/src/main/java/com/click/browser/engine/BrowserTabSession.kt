package com.click.browser.engine

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView

enum class BrowserTabEngine {
    WEBVIEW,
    GECKOVIEW
}

/**
 * Default engine per profile (Prince's order, 2026-12-03):
 * - Simple is the light, everyday profile: regular tabs run on the system
 *   Chromium engine (Android WebView) — best site compatibility, no bundled
 *   engine process, and the page behaves like a normal view across
 *   minimise/recents.
 * - Advance, Developer and Power keep the Firefox engine (GeckoView),
 *   which is what add-ons and the DevTools bridge run on.
 * - Private tabs use GeckoView in EVERY profile: a Gecko private session's
 *   storage is separate and discarded with the session, while the system
 *   WebView shares one cookie/storage jar that closing a private tab
 *   cannot clean (1.8.7 overhaul, A-list #4).
 */
internal fun defaultBrowserTabEngine(mode: BrowserMode, isIncognito: Boolean): BrowserTabEngine =
    when {
        isIncognito -> BrowserTabEngine.GECKOVIEW
        mode == BrowserMode.SIMPLE -> BrowserTabEngine.WEBVIEW
        else -> BrowserTabEngine.GECKOVIEW
    }

internal enum class GeckoRenderEvent {
    LOAD_STARTED,
    FIRST_COMPOSITE,
    PROCESS_CRASHED,
    PROCESS_KILLED,
    RECOVERY_STARTED,
    RECOVERY_RELOAD_STARTED,
    RECOVERY_FAILED,
    RECOVERY_RETRY_THROTTLED,
    /** An automatic (no user tap) recovery attempt began. The recovery card
     *  must NOT appear for this — it only shows when automatic recovery is
     *  exhausted or genuinely fails. */
    AUTO_RECOVERY_STARTED
}

internal fun geckoRendererRecoveryRequired(
    currentlyRequired: Boolean,
    event: GeckoRenderEvent
): Boolean = when (event) {
    GeckoRenderEvent.FIRST_COMPOSITE -> false
    GeckoRenderEvent.PROCESS_CRASHED,
    GeckoRenderEvent.PROCESS_KILLED,
    GeckoRenderEvent.RECOVERY_STARTED,
    GeckoRenderEvent.RECOVERY_RELOAD_STARTED,
    GeckoRenderEvent.RECOVERY_FAILED,
    GeckoRenderEvent.RECOVERY_RETRY_THROTTLED -> true
    GeckoRenderEvent.LOAD_STARTED,
    GeckoRenderEvent.AUTO_RECOVERY_STARTED -> currentlyRequired
}

/**
 * Automatic recovery policy (Prince's 2026-11-11 "page stopped rendering"
 * dead-end): when a tab's content process dies, Click first tries to rebuild
 * the session and restore the page BY ITSELF — the error card is a last
 * resort, not the first response. Attempts are capped so a page that keeps
 * killing its renderer cannot loop forever; once the cap is hit the card
 * shows and the user decides (Reload / Back / close).
 */
internal const val GECKO_AUTO_RECOVERY_MAX_ATTEMPTS = 2
internal const val GECKO_AUTO_RECOVERY_DELAY_MS = 600L

internal fun geckoAutoRecoveryAllowed(
    attemptsUsed: Int,
    sessionDestroyed: Boolean,
    recoveryInProgress: Boolean
): Boolean =
    !sessionDestroyed && !recoveryInProgress && attemptsUsed < GECKO_AUTO_RECOVERY_MAX_ATTEMPTS

/**
 * Whether a recovery attempt can actually succeed right now. A rebuilt
 * renderer only composites while its tab is in front (selected AND the
 * host resumed); anywhere else the attempt is spent on a session that
 * cannot paint — and a fresh renderer in a backgrounded app is the first
 * thing the system kills again. Deaths outside the foreground therefore
 * defer recovery to the next foreground return instead of burning the
 * bounded attempt budget (and surfacing the failure card) while nobody
 * is looking. Chrome brings the tab back when you come back to it;
 * Prince's report (2 Dec 2026) was the opposite: leave Click, return,
 * and the tab sat on the "stopped rendering" card waiting for a tap.
 */
internal fun geckoRecoveryMayRunNow(selected: Boolean, hostResumed: Boolean): Boolean =
    selected && hostResumed

/**
 * Silent renderer death (Prince, 2026-12-03): he left Click and came back
 * to a tab whose address bar still showed the page while the surface
 * stayed blank white forever — no error card, and even Reload was a
 * no-op, because the system killed the frozen content process without
 * GeckoView ever delivering onCrash/onKill, so no recovery ever started.
 * The foreground paint watchdog therefore treats a selected, resumed tab
 * that shows a real page yet produces NO sign of life (no composite, no
 * contentful paint, no page start/stop) within its grace period as a
 * renderer death. Every guard here exists to keep a healthy tab — still
 * loading, backgrounded, unselected, blank, or already recovering — from
 * ever being rebuilt underneath the user.
 */
internal fun foregroundPaintWatchdogShouldFire(
    destroyed: Boolean,
    selected: Boolean,
    hostResumed: Boolean,
    sessionOpen: Boolean,
    hasRealPage: Boolean,
    loadInFlight: Boolean,
    recoveryRequired: Boolean,
    recoveryInProgress: Boolean,
    signOfLifeSeen: Boolean
): Boolean =
    !destroyed && selected && hostResumed && sessionOpen && hasRealPage &&
        !loadInFlight && !recoveryRequired && !recoveryInProgress && !signOfLifeSeen

/**
 * Whether an in-flight load still explains a quiet surface for the paint
 * watchdog. A load that started BEFORE the app was last backgrounded does
 * not: if its renderer died silently while backgrounded, onPageStop never
 * arrives, the flag sticks, and the watchdog would stand down forever on
 * a blank tab. Such a load only keeps blocking while it is still young
 * and began after the last backgrounding (i.e. the renderer was provably
 * alive since the foreground return); a load older than
 * [GECKO_LOAD_IN_FLIGHT_STALE_MS] never blocks. The watchdog's own
 * sign-of-life check still protects a healthy load that paints or stops
 * during the grace period after resume.
 */
internal const val GECKO_LOAD_IN_FLIGHT_STALE_MS = 5 * 60_000L

internal fun geckoLoadInFlightBlocksPaintWatchdog(
    loadInFlight: Boolean,
    loadStartedAtElapsedMs: Long,
    lastBackgroundedAtElapsedMs: Long,
    nowElapsedMs: Long
): Boolean =
    loadInFlight &&
        loadStartedAtElapsedMs > lastBackgroundedAtElapsedMs &&
        nowElapsedMs - loadStartedAtElapsedMs < GECKO_LOAD_IN_FLIGHT_STALE_MS

/** What one recovery attempt should do with the tab's GeckoSession. */
internal enum class GeckoRecoveryPlan {
    IN_PROGRESS,
    /** Healthy session, ordinary reload — no rebuild needed. */
    RELOAD_SESSION,
    /** Session still reports open but its renderer is dead: reload() on it is
     *  a silent no-op, so close + reopen the same session object and restore
     *  its saved state (page + history stack) instead. */
    REBUILD_AND_RESTORE,
    REOPEN_AND_RESTORE_STATE,
    REOPEN_AND_LOAD_CURRENT_URL,
    REOPEN_BLANK
}

internal fun geckoRecoveryPlan(
    sessionIsOpen: Boolean,
    recoveryRequired: Boolean,
    recoveryInProgress: Boolean,
    hasSavedState: Boolean,
    hasCurrentUrl: Boolean
): GeckoRecoveryPlan = when {
    recoveryInProgress -> GeckoRecoveryPlan.IN_PROGRESS
    sessionIsOpen && recoveryRequired -> GeckoRecoveryPlan.REBUILD_AND_RESTORE
    sessionIsOpen -> GeckoRecoveryPlan.RELOAD_SESSION
    hasSavedState -> GeckoRecoveryPlan.REOPEN_AND_RESTORE_STATE
    hasCurrentUrl -> GeckoRecoveryPlan.REOPEN_AND_LOAD_CURRENT_URL
    else -> GeckoRecoveryPlan.REOPEN_BLANK
}

internal const val GECKO_RECOVERY_FAILURE_WINDOW_MS = 60_000L
internal const val GECKO_RECOVERY_FAILURE_LIMIT = 3

internal data class GeckoRendererRetryDecision(
    val retryAllowed: Boolean,
    val retryAfterMillis: Long,
    val recentFailureCount: Int
)

internal fun geckoRendererRetryDecision(
    failureTimesMillis: List<Long>,
    nowMillis: Long
): GeckoRendererRetryDecision {
    val recentFailures = failureTimesMillis
        .filter { failedAt -> failedAt <= nowMillis && nowMillis - failedAt < GECKO_RECOVERY_FAILURE_WINDOW_MS }
        .sorted()
    val isThrottled = recentFailures.size >= GECKO_RECOVERY_FAILURE_LIMIT
    val retryAt = if (isThrottled) {
        recentFailures[recentFailures.size - GECKO_RECOVERY_FAILURE_LIMIT] + GECKO_RECOVERY_FAILURE_WINDOW_MS
    } else {
        nowMillis
    }
    return GeckoRendererRetryDecision(
        retryAllowed = !isThrottled,
        retryAfterMillis = (retryAt - nowMillis).coerceAtLeast(0),
        recentFailureCount = recentFailures.size
    )
}

internal fun recordGeckoRendererFailure(
    failureTimesMillis: List<Long>,
    failedAtMillis: Long
): List<Long> = (failureTimesMillis.filter { failedAt ->
    failedAt <= failedAtMillis && failedAtMillis - failedAt < GECKO_RECOVERY_FAILURE_WINDOW_MS
} + failedAtMillis).takeLast(GECKO_RECOVERY_FAILURE_LIMIT)

internal enum class GeckoSessionRecoveryAction {
    IGNORE_IN_PROGRESS,
    RELOAD_OPEN_SESSION,
    REOPEN_AND_RESTORE_STATE,
    REOPEN_AND_LOAD_CURRENT_URL,
    REOPEN_BLANK_SESSION
}

internal fun geckoSessionRecoveryAction(
    sessionIsOpen: Boolean,
    recoveryInProgress: Boolean,
    hasSavedState: Boolean,
    hasCurrentUrl: Boolean
): GeckoSessionRecoveryAction = when {
    recoveryInProgress -> GeckoSessionRecoveryAction.IGNORE_IN_PROGRESS
    sessionIsOpen -> GeckoSessionRecoveryAction.RELOAD_OPEN_SESSION
    hasSavedState -> GeckoSessionRecoveryAction.REOPEN_AND_RESTORE_STATE
    hasCurrentUrl -> GeckoSessionRecoveryAction.REOPEN_AND_LOAD_CURRENT_URL
    else -> GeckoSessionRecoveryAction.REOPEN_BLANK_SESSION
}

/**
 * Navigation operations shared by a logical browser tab regardless of its
 * rendering engine. Keep profile-wide storage, cookies, history, downloads,
 * permissions, and app-specific page features outside this per-tab contract.
 */
internal interface BrowserTabNavigation {
    fun canGoBack(): Boolean
    fun goBack()
    fun canGoForward(): Boolean
    fun goForward()
    fun loadUrl(url: String)
    /** Apply the standard wide/mobile viewport without changing browser identity. */
    fun setWideLayout(enabled: Boolean) = Unit
    fun reload()
    fun stopLoading()
}

/**
 * The rendering/lifecycle owner for one Click tab.
 *
 * The view may be detached and reattached when Compose switches tabs. Only the
 * tab LRU path should destroy the underlying view. Simple regular tabs run on
 * WebView; Developer/Hack/Advance regular tabs and all private tabs run on
 * GeckoView (see [defaultBrowserTabEngine]).
 */
internal interface BrowserTabSession : BrowserTabNavigation {
    val view: View

    fun onPause()
    fun pauseTimers()
    fun onResume()
    fun resumeTimers()
    /** Called when this logical tab becomes (or ceases to be) the selected tab. */
    fun setSelected(selected: Boolean) = Unit
    fun detachFromParent()
    fun destroy()
}

/** Adapter for WebView tabs (Simple regular tabs) and explicit legacy screens. */
internal class WebViewBrowserTabSession(
    val webView: WebView,
) : BrowserTabSession {
    override val view: View get() = webView

    override fun canGoBack(): Boolean = webView.canGoBack()
    override fun goBack() = webView.goBack()
    override fun canGoForward(): Boolean = webView.canGoForward()
    override fun goForward() = webView.goForward()
    override fun loadUrl(url: String) = webView.loadUrl(url)
    override fun setWideLayout(enabled: Boolean) {
        val layout = DesktopLayoutPolicy.webViewLayout(enabled)
        webView.settings.useWideViewPort = layout.useWideViewPort
        webView.settings.loadWithOverviewMode = layout.loadWithOverviewMode
    }
    override fun reload() = webView.reload()
    override fun stopLoading() = webView.stopLoading()

    override fun onPause() = webView.onPause()
    override fun pauseTimers() = webView.pauseTimers()
    override fun onResume() = webView.onResume()
    override fun resumeTimers() = webView.resumeTimers()

    override fun detachFromParent() {
        (webView.parent as? ViewGroup)?.removeView(webView)
    }

    override fun destroy() = webView.destroy()
}

/**
 * Shared, testable browser-chrome behavior. A missing session or unavailable
 * history entry is a no-op; callers should preserve the currently rendered page.
 */
internal fun BrowserTabNavigation?.goBackIfPossible(): Boolean {
    if (this?.canGoBack() != true) return false
    goBack()
    return true
}

internal enum class BrowserBackResult { NAVIGATED_BACK, KEEP_CURRENT_PAGE }

/** Back without a history entry preserves the current page instead of navigating to about:blank. */
internal fun BrowserTabNavigation?.handleBrowserBackPress(): BrowserBackResult {
    if (this?.canGoBack() != true) return BrowserBackResult.KEEP_CURRENT_PAGE
    goBack()
    return BrowserBackResult.NAVIGATED_BACK
}

internal enum class WebPageBackAction {
    /** The tab has its own history: go back inside the tab. */
    IN_TAB,

    /**
     * Popup/child tab with no history of its own: close it and return to
     * the tab that opened it — that tab holds the page the user was reading.
     */
    RETURN_TO_OPENER,

    /** No in-tab history and no opener: nowhere to go back to. */
    GO_HOME
}

/**
 * Back on a web page (Prince's report, 14 Nov 2026): pressing Back on a
 * stuck junk/redirect page landed on Home instead of the previous page.
 * Root cause: such pages usually open via window.open into a NEW tab whose
 * own history holds only that one (never-committed) entry, so the engine
 * reports canGoBack=false and the chrome fell through to loading Home —
 * even though the user's actual previous page sits in the opener tab
 * right behind it. Rule: in-tab history wins; otherwise a still-open
 * opener tab is the previous page; only a genuinely history-less,
 * opener-less tab falls back to Home.
 */
internal fun webPageBackAction(
    canGoBackInTab: Boolean,
    openerTabStillOpen: Boolean
): WebPageBackAction = when {
    canGoBackInTab -> WebPageBackAction.IN_TAB
    openerTabStillOpen -> WebPageBackAction.RETURN_TO_OPENER
    else -> WebPageBackAction.GO_HOME
}

internal fun BrowserTabNavigation?.goForwardIfPossible(): Boolean {
    if (this?.canGoForward() != true) return false
    goForward()
    return true
}
