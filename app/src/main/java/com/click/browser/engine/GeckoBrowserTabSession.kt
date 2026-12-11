package com.click.browser.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.BasicSelectionActionDelegate
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.WebResponse
import com.click.browser.extensions.NormalTabExtensionRouter
import java.util.ArrayDeque
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Stable Gecko storage partition identifier for [mode].
 *
 * Per-mode profiles (Prince's product vision, 21 Nov 2026): every mode is its
 * own profile with isolated cookies / storage / site data. SIMPLE keeps the
 * historical "click-profile-default" partition and ADVANCED keeps
 * "click-profile-advanced", so existing users keep their signed-in sessions;
 * DEVELOPER and HACK get their own partitions and start fresh by design.
 */
internal fun geckoContextIdFor(mode: BrowserMode): String = when (mode) {
    BrowserMode.SIMPLE -> "click-profile-default"
    BrowserMode.ADVANCED -> "click-profile-advanced"
    BrowserMode.DEVELOPER -> "click-profile-developer"
    BrowserMode.HACK -> "click-profile-hack"
}

internal fun geckoContextIdsToClearOnExit(
    bootMode: BrowserMode,
    usedContextIds: Collection<String>
): List<String> = (listOf(geckoContextIdFor(bootMode)) + usedContextIds).distinct()

internal fun isAllowedGeckoNewWindowUri(uri: String): Boolean {
    if (uri == "about:blank") return true
    val scheme = runCatching { java.net.URI(uri).scheme?.lowercase() }.getOrNull()
    return scheme == "http" || scheme == "https"
}

internal fun shouldAcceptGeckoNewWindowUri(uri: String, policyUri: String?): Boolean =
    isAllowedGeckoNewWindowUri(uri) && policyUri == uri

internal data class GeckoSessionStartupPlan(
    val openLocally: Boolean,
    val restoreSavedState: Boolean,
    val loadInitialUrl: Boolean
)

internal fun geckoSessionStartupPlan(
    adoptedChildSession: Boolean,
    hasRestorableState: Boolean,
    initialUrl: String
): GeckoSessionStartupPlan = when {
    adoptedChildSession -> GeckoSessionStartupPlan(false, false, false)
    hasRestorableState -> GeckoSessionStartupPlan(true, true, false)
    initialUrl.isNotBlank() && initialUrl != "about:blank" -> GeckoSessionStartupPlan(true, false, true)
    else -> GeckoSessionStartupPlan(true, false, false)
}

/**
 * The URL a tab is known to be on after the engine reports [reported].
 *
 * A reopened or state-restored session can report "about:blank" before —
 * or instead of — re-displaying the tab's real page: the renderer process
 * is killed while Click is minimised (Prince's device report, 30 Nov
 * 2026: "minimize karke wapas aata hoon to Click meri activity kill kar
 * deta hai, main homepage par aa jata hoon"), recovery reopens the
 * session, and the blank report then overwrote the tab's URL everywhere —
 * the session snapshot dropped the tab (blank URLs are not restorable),
 * the next session recreation had nothing to load, and recovery itself
 * lost the page it was supposed to recover. A blank report must therefore
 * never un-know a real page. Only a blank load the app itself explicitly
 * requested through [GeckoBrowserTabSession.loadUrl] (an address-bar
 * "about:blank", the Home target) may replace the known URL.
 */
internal fun geckoKnownPageUrlAfterReport(
    current: String,
    reported: String,
    explicitBlankLoad: Boolean
): String {
    val reportedIsBlank = reported.isBlank() || reported.equals("about:blank", ignoreCase = true)
    val currentIsRealPage = current.startsWith("http://", ignoreCase = true) ||
        current.startsWith("https://", ignoreCase = true)
    return if (reportedIsBlank && currentIsRealPage && !explicitBlankLoad) current else reported
}

/** True when [reported] is a blank report that must not overwrite a tab's
 *  real (http/https) page URL in the UI tab state. */
internal fun isSpuriousBlankUrlReport(reported: String, currentTabUrl: String): Boolean =
    (reported.isBlank() || reported.equals("about:blank", ignoreCase = true)) &&
        (currentTabUrl.startsWith("http://", ignoreCase = true) ||
            currentTabUrl.startsWith("https://", ignoreCase = true))

/**
 * Snapshot of one Gecko tab's page-translation state, fed by GeckoView's
 * on-device translations engine (Prince's report, 2 Dec 2026: a Vietnamese
 * page opened in Click and nothing offered to translate it — the older
 * ML Kit sheet only ever worked on WebView tabs, so Gecko pages had no
 * page translation at all). The engine detects the page language and
 * translates entirely on the device; no page text leaves the phone.
 */
internal data class PageTranslateState(
    /** BCP-47 tag of the page's detected language, null until detected. */
    val detectedLanguageTag: String? = null,
    val isTranslated: Boolean = false,
    val translatedFromTag: String? = null,
    val isBusy: Boolean = false,
    val error: String? = null
)

/**
 * The language tag a translate offer should be shown for, or null when no
 * offer makes sense: nothing detected yet, an unknown tag, or the page is
 * already in the target language (compared loosely, so "en" and "en-US"
 * count as the same language).
 */
internal fun pageTranslateOfferTag(detectedTag: String?, targetTag: String): String? {
    val doc = detectedTag?.trim()?.lowercase().orEmpty()
    if (doc.isBlank() || doc == "und") return null
    val target = targetTag.trim().lowercase()
    if (target.isBlank()) return doc
    val sameLanguage = doc == target ||
        doc.startsWith("$target-") || target.startsWith("$doc-")
    return if (sameLanguage) null else doc
}

/**
 * Whether the session's initial-URL load re-displays a page its tab already
 * had — a tab restored from the saved snapshot whose Gecko state did not
 * survive (never captured, over the snapshot size cap, or unparseable), or
 * a session recreated for an existing tab after the tab was unloaded —
 * rather than a fresh navigation the user just asked for. Re-display loads
 * get the same transient-failure protection as state restores: at a cold
 * start the network/DNS/VPN path may still be coming back, and a plain
 * unmarked load would turn that into the sticky "Page couldn't load" card
 * (Prince's minimize → return report, 2026-11-21).
 */
internal fun geckoInitialUrlLoadIsRestore(
    plan: GeckoSessionStartupPlan,
    tabAlreadyHadPage: Boolean
): Boolean = tabAlreadyHadPage && plan.loadInitialUrl

/** Grace period after which a recovery that produced neither a composite nor
 *  a new crash is treated as a silent no-op and Reload is re-enabled. */
private const val RECOVERY_WATCHDOG_MS = 12_000L

/** Grace period after a foreground return (resume or tab selection) in
 *  which a tab showing a real page must produce SOME paint/navigation
 *  signal; silence past this means the renderer died without an event
 *  and the paint watchdog starts recovery itself. */
private const val FOREGROUND_PAINT_WATCHDOG_MS = 3_000L

/** Delay before a restore/background load that failed transiently is
 *  silently reloaded: long enough for the radio, DNS resolver or VPN path
 *  to finish coming back after the app returns to the foreground. */
private const val RESTORE_AUTO_RETRY_DELAY_MS = 2_000L

private const val GECKO_ACTION_EXPLAIN_SELECTED_TEXT = "com.click.browser.EXPLAIN_SELECTED_TEXT"
private const val GECKO_ACTION_TRANSLATE_SELECTED_TEXT = "com.click.browser.TRANSLATE_SELECTED_TEXT"

/** GeckoView provider for one regular browser tab. */
internal class GeckoBrowserTabSession(
    context: Context,
    selectionActivity: Activity,
    private val runtime: GeckoRuntime,
    private val tabId: String,
    private val isIncognito: Boolean,
    mode: BrowserMode,
    initialUrl: String,
    initialSessionState: String?,
    private val extensionRouter: NormalTabExtensionRouter?,
    private val onWebsiteMicrophoneRequest: (
        String,
        String,
        () -> Unit,
        () -> Unit
    ) -> Unit,
    initialGeckoSession: GeckoSession? = null,
    initiallySelected: Boolean,
    initiallyResumed: Boolean,
    /** True when this session re-displays a page the tab already had
     *  (snapshot restore without surviving state, or a recreated session
     *  for an existing tab): the initial-URL load is then marked as a
     *  restore load so a transient cold-start failure is retried silently
     *  instead of becoming the error card. See [geckoInitialUrlLoadIsRestore]. */
    private val initialLoadIsRestore: Boolean = false,
    private val navigationTarget: (String) -> String?,
    private val wideLayoutForUrl: (String) -> Boolean,
    private val onNavigationBlocked: (String) -> Unit,
    private val onExternalSchemeRequest: (String, Boolean) -> ExternalHandoffResult,
    private val onNewSession: (String, GeckoSession) -> GeckoResult<GeckoSession>?,
    private val onUrlChanged: (String) -> Unit,
    private val onConnectionSecurityChanged: (ConnectionSecurityInfo) -> Unit,
    private val onTrackersBlockedChanged: (Int) -> Unit = {},
    private val onSiteTrackingProtectionChanged:
        (GeckoSession.PermissionDelegate.ContentPermission) -> Unit = {},
    private val onTitleChanged: (String) -> Unit,
    private val onProgressChanged: (Int, Long) -> Unit,
    private val onNavigationStarted: (String, Long) -> Unit,
    private val onPageFirstContentfulPaint: (Long) -> Unit,
    private val onTabPreviewCaptured: (String, Bitmap) -> Unit,
    private val onNavigationStopped: (GeckoNavigationCompletion) -> Unit,
    private val onPageLoaded: (String) -> Unit,
    private val onSessionStateChanged: (String) -> Unit,
    private val onCanGoBackChanged: (Boolean) -> Unit,
    private val onCanGoForwardChanged: (Boolean) -> Unit,
    private val onFullscreenChanged: (Boolean) -> Unit,
    private val onRendererFailure: (GeckoRenderEvent, Throwable?) -> Unit,
    private val onRendererRecovery: (GeckoRenderEvent) -> Unit,
    private val onExternalResponse: (WebResponse) -> Unit,
    private val onSelectedText: (AiSelectedTextPolicy.PreparedSelection, String) -> Unit,
    private val onTranslateSelectedText: (AiSelectedTextPolicy.PreparedSelection, String) -> Unit,
    private val onLoginSavePrompt: (
        String,
        GeckoSession,
        GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
    ) -> GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
) : BrowserTabSession {
    private val contextId = geckoContextIdFor(mode)
    private val settings = GeckoSessionSettings.Builder()
        // Private tabs get a real Gecko private session (A-list #4): cookies
        // and site data stay separate from regular tabs and are discarded
        // when the private session ends, instead of the old shared WebView
        // profile storage that closing a tab never cleared.
        .usePrivateMode(isIncognito)
        // Tracking protection follows the user's Protection level: the
        // per-session switch stays on unless the level is Off. The switch
        // is only a gate — the actual blocking is driven by the runtime's
        // anti-tracking categories, which ProtectionRuntime updates live,
        // so changing the level (including to Off, which commits
        // AntiTracking.NONE + ETP NONE) takes effect in existing sessions
        // too, without recreating them.
        .useTrackingProtection(ProtectionRuntime.current.level != ProtectionPolicy.LEVEL_OFF)
        .contextId(contextId)
        .viewportMode(DesktopLayoutPolicy.geckoViewportMode(wideLayoutForUrl(initialUrl)))
        .build()
    val session = initialGeckoSession ?: GeckoSession(settings)
    private val geckoView = GeckoView(context)
    private var selected = initiallySelected
    private var hostResumed = initiallyResumed
    private var canBack = false
    private var canForward = false
    @Volatile private var previewGeneration = 0L
    @Volatile private var pendingPreviewGeneration: Long? = null
    @Volatile private var completedPreviewGeneration: Long? = null
    @Volatile private var destroyed = false
    private val devicePermissionDelegate = NormalTabDevicePermissionDelegate(
        tabId = tabId,
        onWebsiteMicrophoneRequest = onWebsiteMicrophoneRequest,
        isSessionActive = { !destroyed && session.isOpen }
    )
    private var extensionAttached = false
    private var userscriptDelegateAttached = false
    private var devToolsDelegateAttached = false
    @Volatile private var lastKnownPageUrl: String = initialUrl.ifBlank { "about:blank" }

    /** Set when [loadUrl] itself requests a blank page, so the resulting
     *  blank report is allowed to replace the known URL (see
     *  [geckoKnownPageUrlAfterReport]); consumed by the next blank report. */
    @Volatile private var explicitBlankLoad = false
    @Volatile private var latestConnectionSecurityInfo = ConnectionSecurityPolicy.unknown(initialUrl)

    /** Blocked-content count for the page currently loading/loaded in this
     *  session; reset at every main navigation so it is always this page's
     *  number (feeds the site-info panel's "Trackers blocked" chip). */
    @Volatile private var trackersBlockedCount = 0

    /** Page-translation state for this session, driven by the engine's
     *  translations delegate below; the UI collects it to show the
     *  translate offer bar for the active tab. */
    private val _pageTranslateState = MutableStateFlow(PageTranslateState())
    val pageTranslateState: StateFlow<PageTranslateState> = _pageTranslateState.asStateFlow()

    private val translationsDelegate =
        object : TranslationsController.SessionTranslation.Delegate {
            // NOTE (verified against the pinned GeckoView 153 AAR):
            // onOfferTranslate / onExpectedTranslate carry NO payload —
            // they take only the session. The detected languages arrive
            // through onTranslationStateChange, whose TranslationState
            // bundles detectedLanguages with the translation pair. The
            // offer bar therefore waits for the state change.
            override fun onOfferTranslate(session: GeckoSession) {
                // No payload: the engine follows with a state change
                // carrying the detected languages.
            }

            override fun onExpectedTranslate(session: GeckoSession) {
                // A translation is expected for this page (e.g. a saved
                // language preference); state follows.
            }

            // NOTE: the state parameter is @Nullable in the GV 153 AAR
            // (verified from the class file) — declaring it non-null
            // makes this override match nothing, which is what failed
            // the third CI build. A null state carries no information.
            override fun onTranslationStateChange(
                session: GeckoSession,
                state: TranslationsController.SessionTranslation.TranslationState?
            ) {
                if (state == null) return
                val pair = state.requestedTranslationPair
                _pageTranslateState.update { current ->
                    current.copy(
                        detectedLanguageTag = state.detectedLanguages?.docLangTag
                            ?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                            ?: current.detectedLanguageTag,
                        isTranslated = pair != null && state.error == null,
                        translatedFromTag = pair?.fromLanguage,
                        isBusy = if (pair != null || state.error != null) {
                            false
                        } else {
                            current.isBusy
                        },
                        error = state.error
                    )
                }
            }
        }
    @Volatile private var latestSessionState: String? = initialSessionState
    @Volatile private var rendererRecoveryRequired = false
    @Volatile private var rendererRecoveryInProgress = false
    /** Automatic recovery attempts since the last healthy composite. */
    @Volatile private var autoRecoveryAttempts = 0
    /** Monotonic count of paint/navigation signs of life (first composite,
     *  first contentful paint, page start, page stop). The foreground
     *  paint watchdog compares it across its grace period: unchanged
     *  means the surface painted nothing at all. */
    @Volatile private var paintSignalCount = 0
    /** Incremented per paint-watchdog arming; a stale watchdog must never
     *  fire for a newer foreground return. */
    @Volatile private var paintWatchdogToken = 0L
    /** True between onPageStart and onPageStop: a load in flight explains
     *  a quiet surface, so the paint watchdog stands down. */
    @Volatile private var pageLoadInFlight = false
    /** elapsedRealtime of the current load's onPageStart, and of the last
     *  host onPause. Together they let the paint watchdog tell a live
     *  in-flight load from one whose renderer died silently while the app
     *  was backgrounded (see geckoLoadInFlightBlocksPaintWatchdog). */
    @Volatile private var pageLoadStartedAtElapsedMs = 0L
    @Volatile private var lastBackgroundedAtElapsedMs = 0L
    /** Incremented per recovery dispatch; a stale watchdog must never clear
     *  the in-progress flag of a newer attempt. */
    @Volatile private var recoveryWatchdogToken = 0L
    @Volatile private var pendingSafeRetryUrl: String? = null
    private val navigationTracker = GeckoNavigationTracker()
    /** Generation whose suppressed restore/background failure has a silent
     *  reload scheduled; any newer navigation cancels it. */
    @Volatile private var pendingAutoRetryGeneration: Long? = null
    private val recoveryFailureLock = Any()
    private var recoveryFailureTimesMillis: List<Long> = emptyList()
    private val adoptedChildSession = initialGeckoSession != null

    private val selectionActionDelegate = object : BasicSelectionActionDelegate(selectionActivity) {
        override fun getAllActions(): Array<String> =
            super.getAllActions() + arrayOf(
                GECKO_ACTION_EXPLAIN_SELECTED_TEXT,
                GECKO_ACTION_TRANSLATE_SELECTED_TEXT
            )

        override fun isActionAvailable(id: String): Boolean {
            if (id != GECKO_ACTION_EXPLAIN_SELECTED_TEXT &&
                id != GECKO_ACTION_TRANSLATE_SELECTED_TEXT
            ) return super.isActionAvailable(id)
            val selection = getSelection() ?: return false
            val flags = selection.flags
            return AiSelectedTextPolicy.prepareSelection(
                rawText = selection.text,
                engine = BrowserTabEngine.GECKOVIEW,
                isPrivateTab = false,
                isCollapsed = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_COLLAPSED) != 0,
                isEditable = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_EDITABLE) != 0,
                isPassword = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_PASSWORD) != 0
            ) != null
        }

        override fun prepareAction(id: String, menuItem: MenuItem) {
            when (id) {
                GECKO_ACTION_EXPLAIN_SELECTED_TEXT -> {
                    menuItem.title = "Explain selection"
                    menuItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                }
                GECKO_ACTION_TRANSLATE_SELECTED_TEXT -> {
                    menuItem.title = "Translate selection"
                    menuItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                }
                else -> super.prepareAction(id, menuItem)
            }
        }

        override fun performAction(id: String, menuItem: MenuItem): Boolean {
            if (id != GECKO_ACTION_EXPLAIN_SELECTED_TEXT &&
                id != GECKO_ACTION_TRANSLATE_SELECTED_TEXT
            ) {
                return super.performAction(id, menuItem)
            }
            val selection = getSelection() ?: return false
            val flags = selection.flags
            val prepared = AiSelectedTextPolicy.prepareSelection(
                rawText = selection.text,
                engine = BrowserTabEngine.GECKOVIEW,
                isPrivateTab = false,
                isCollapsed = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_COLLAPSED) != 0,
                isEditable = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_EDITABLE) != 0,
                isPassword = (flags and GeckoSession.SelectionActionDelegate.FLAG_IS_PASSWORD) != 0
            ) ?: return false
            if (id == GECKO_ACTION_TRANSLATE_SELECTED_TEXT) {
                onTranslateSelectedText(prepared, lastKnownPageUrl)
            } else {
                onSelectedText(prepared, lastKnownPageUrl)
            }
            clearSelection()
            return true
        }
    }

    override val view: View get() = geckoView

    init {
        session.setSelectionActionDelegate(selectionActionDelegate)
        // Adopted child sessions keep their storage and UA identity, but receive
        // the same viewport preference as a newly-created regular tab.
        session.settings.setViewportMode(
            DesktopLayoutPolicy.geckoViewportMode(wideLayoutForUrl(initialUrl))
        )
        session.setPermissionDelegate(devicePermissionDelegate)
        // On-device page translation (GeckoView translations engine): the
        // delegate feeds pageTranslateState, which the UI turns into the
        // translate offer bar for this tab.
        session.setTranslationsSessionDelegate(translationsDelegate)
        session.setPromptDelegate(object : GeckoSession.PromptDelegate {
            override fun onLoginSave(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> =
                onLoginSavePrompt(tabId, session, request)
        })
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                // GeckoView delivers a PERMISSION_TRACKING content permission
                // with every page load; its value is the site's real
                // tracking-protection exception state (VALUE_ALLOW = this
                // site may track = protection off for this site). This is
                // the same object StorageController.setPermission flips, so
                // the site-info panel's toggle is backed by the engine's own
                // record — never by a UI-only flag.
                perms.firstOrNull {
                    it.permission == GeckoSession.PermissionDelegate.PERMISSION_TRACKING
                }?.let { trackingPermission ->
                    onSiteTrackingProtectionChanged(trackingPermission)
                }
                url?.let { reported ->
                    // A blank report must never un-know the tab's real
                    // page (see geckoKnownPageUrlAfterReport): when the
                    // report is ignored, none of the URL state moves.
                    val effective = geckoKnownPageUrlAfterReport(
                        lastKnownPageUrl, reported, explicitBlankLoad
                    )
                    if (effective == reported) {
                        if (lastKnownPageUrl != reported) {
                            previewGeneration += 1
                            pendingPreviewGeneration = null
                            completedPreviewGeneration = null
                            // A genuinely new page: translation state
                            // belonged to the old page — the engine
                            // re-detects and re-offers for the new one.
                            _pageTranslateState.value = PageTranslateState()
                        }
                        lastKnownPageUrl = reported
                        navigationTracker.updateCurrentUrl(reported)
                        onUrlChanged(reported)
                    }
                    if (reported.isBlank() || reported.equals("about:blank", ignoreCase = true)) {
                        explicitBlankLoad = false
                    }
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                canBack = canGoBack
                onCanGoBackChanged(canGoBack)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                canForward = canGoForward
                onCanGoForwardChanged(canGoForward)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                // External app handoff (1.8.6): a navigation whose
                // destination is not a web page at all — a custom app
                // scheme or an intent:// URI, e.g. TikTok's "continue in
                // app" sign-in step — is offered to the installed app
                // first. Before this, such navigations only met the
                // http(s) gate in navigationTarget and died there, so
                // app-based sign-ins could never complete. When no app
                // takes the destination (NotHandled) the navigation falls
                // through to the existing policy unchanged.
                if (ExternalSchemePolicy.kindOf(request.uri) ==
                    NavigationSchemeKind.EXTERNAL_APP
                ) {
                    when (val handoff =
                        onExternalSchemeRequest(request.uri, request.hasUserGesture)) {
                        ExternalHandoffResult.Handled ->
                            return GeckoResult.fromValue(AllowOrDeny.DENY)
                        is ExternalHandoffResult.LoadFallback -> {
                            session.loadUri(handoff.url)
                            return GeckoResult.fromValue(AllowOrDeny.DENY)
                        }
                        ExternalHandoffResult.NotHandled -> Unit
                    }
                }
                // Redirect pass-through (1.8.6): a hop the server itself
                // sent (LoadRequest.isRedirect, available since GeckoView
                // 72) is let through exactly as sent — navigationTarget's
                // rewrites (HTTPS upgrade, desktop host, download offers)
                // must never restart it. Restarting an http hop as a fresh
                // https navigation made Click's upgrade and the server's
                // redirect chase each other into ERROR_REDIRECT_LOOP on
                // real sign-in chains (Facebook, 2026-11-21). Click's
                // WebView path has always held this rule ("never manually
                // re-load a redirect"); this gives the Gecko path the same
                // exemption. Only ordinary web hops qualify — internal,
                // external and unclassifiable destinations keep the full
                // policy below even mid-chain.
                val target = if (request.isRedirect &&
                    ExternalSchemePolicy.shouldLetRedirectPassThrough(request.uri)
                ) {
                    request.uri
                } else {
                    navigationTarget(request.uri)
                }
                if (target == null) {
                    pendingSafeRetryUrl = null
                    navigationTracker.updateCurrentRetryUrl(null)
                    if (GoogleAuthPolicy.shouldShowBlockedNavigationNotice(request.uri)) {
                        onNavigationBlocked(request.uri)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val retryCandidate = if (request.isRedirect) {
                    navigationTracker.currentRetryUrl() ?: pendingSafeRetryUrl
                } else pendingSafeRetryUrl
                val nextRetryUrl = when {
                    request.isRedirect && retryCandidate != null -> geckoSafeRetryUrl("GET", target)
                    !request.isRedirect && retryCandidate != null && request.uri == retryCandidate ->
                        geckoSafeRetryUrl("GET", target)
                    else -> null
                }
                pendingSafeRetryUrl = nextRetryUrl
                if (request.isRedirect) {
                    navigationTracker.updateCurrentUrl(target)
                    navigationTracker.updateCurrentRetryUrl(nextRetryUrl)
                }
                setWideLayout(wideLayoutForUrl(target))
                if (target != request.uri) {
                    session.loadUri(target)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // App links that arrive as a new-window request get the
                // same handoff as a same-tab navigation, so a sign-in
                // that opens its app step with target=_blank / window.open
                // does not die either. GeckoView only surfaces new-window
                // requests for user-triggered opens (its own popup rules),
                // so the request is treated as gesture-backed.
                if (ExternalSchemePolicy.kindOf(uri) ==
                    NavigationSchemeKind.EXTERNAL_APP
                ) {
                    return when (val handoff = onExternalSchemeRequest(uri, true)) {
                        ExternalHandoffResult.Handled -> null
                        is ExternalHandoffResult.LoadFallback ->
                            onNewSession(handoff.url, GeckoSession(settings))
                        ExternalHandoffResult.NotHandled -> {
                            if (GoogleAuthPolicy.shouldShowBlockedNavigationNotice(uri)) {
                                onNavigationBlocked(uri)
                            }
                            null
                        }
                    }
                }
                if (!shouldAcceptGeckoNewWindowUri(uri, navigationTarget(uri))) {
                    if (GoogleAuthPolicy.shouldShowBlockedNavigationNotice(uri)) {
                        onNavigationBlocked(uri)
                    }
                    return null
                }
                return onNewSession(uri, GeckoSession(settings))
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: org.mozilla.geckoview.WebRequestError
            ): GeckoResult<String>? {
                navigationTracker.markLoadError(
                    uri,
                    geckoLoadErrorLabel(error.category, error.code),
                    errorCode = error.code
                )
                // Keep Gecko's default error handling; Click presents its own
                // safe, accessible recovery actions above the browser surface.
                return null
            }
        })
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onSessionStateChange(
                session: GeckoSession,
                state: GeckoSession.SessionState
            ) {
                state.toString().let { encoded ->
                    latestSessionState = encoded
                    onSessionStateChanged(encoded)
                }
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                pageLoadInFlight = true
                pageLoadStartedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
                paintSignalCount += 1
                // A newer navigation supersedes any scheduled silent reload
                // of a suppressed restore/background failure. (The retry
                // itself clears the flag before loading, so its own start
                // never cancels it.)
                pendingAutoRetryGeneration = null
                previewGeneration += 1
                pendingPreviewGeneration = null
                completedPreviewGeneration = null
                onRendererRecovery(GeckoRenderEvent.LOAD_STARTED)
                attachExtensionRouterIfOpen()
                updateActiveState()
                val retryUrl = pendingSafeRetryUrl?.takeIf { it == url }
                pendingSafeRetryUrl = null
                // A blank page start from a reopened/restored session must
                // not blank the tab either (see
                // geckoKnownPageUrlAfterReport): the start is treated as a
                // re-display of the page the tab is already known to be on.
                val effectiveUrl = geckoKnownPageUrlAfterReport(
                    lastKnownPageUrl, url, explicitBlankLoad
                )
                // A spurious blank start is NOT a navigation: beginning a
                // generation here would consume the restore/auto-retry mark
                // the real re-display load needs (so a transient failure of
                // that load would surface the "Page couldn't load" card
                // instead of being silently retried), and it would emit a
                // spurious navigation-started event for a page that is not
                // navigating. Only the real load's own onPageStart owns a
                // generation. Keep the known URL visible and nothing else.
                val spuriousBlankStart =
                    !explicitBlankLoad && isSpuriousBlankUrlReport(url, lastKnownPageUrl)
                if (url.isBlank() || url.equals("about:blank", ignoreCase = true)) {
                    explicitBlankLoad = false
                }
                if (spuriousBlankStart) {
                    lastKnownPageUrl = effectiveUrl
                    onUrlChanged(effectiveUrl)
                    return
                }
                val navigation = navigationTracker.begin(effectiveUrl, retryUrl)
                lastKnownPageUrl = effectiveUrl
                latestConnectionSecurityInfo = ConnectionSecurityPolicy.checking(effectiveUrl)
                onConnectionSecurityChanged(latestConnectionSecurityInfo)
                trackersBlockedCount = 0
                onTrackersBlockedChanged(0)
                onNavigationStarted(effectiveUrl, navigation.generation)
                onProgressChanged(0, navigation.generation)
                onUrlChanged(effectiveUrl)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                pageLoadInFlight = false
                paintSignalCount += 1
                val completion = navigationTracker.complete(success) ?: return
                if (completion.isCurrent &&
                    latestConnectionSecurityInfo.status == ConnectionSecurityStatus.CHECKING
                ) {
                    latestConnectionSecurityInfo = ConnectionSecurityPolicy.unknown(
                        completion.url,
                        "GeckoView did not provide connection-security details for this page."
                    )
                    onConnectionSecurityChanged(latestConnectionSecurityInfo)
                }
                onNavigationStopped(completion)
                if (completion.isCurrent && completion.outcome.commitsContent &&
                    (completion.url.startsWith("http://") || completion.url.startsWith("https://"))
                ) {
                    onPageLoaded(completion.url)
                }
                // The tracker suppressed a transient failure of a restore or
                // background-exposed load: no card was shown. Silently reload
                // the page once the network path has had a moment to return.
                val autoRetryUrl = completion.autoRetryUrl
                if (autoRetryUrl != null && completion.isCurrent) {
                    scheduleRestoreAutoRetry(autoRetryUrl, completion.generation)
                }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                val activePageUrl = lastKnownPageUrl
                if (!ConnectionSecurityPolicy.originMatchesPage(activePageUrl, securityInfo.origin)) return
                val certificate = securityInfo.certificate
                latestConnectionSecurityInfo = ConnectionSecurityPolicy.fromGeckoView(
                    url = activePageUrl,
                    isSecure = securityInfo.isSecure,
                    isException = securityInfo.isException,
                    mixedActiveContentLoaded = securityInfo.mixedModeActive ==
                        GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED,
                    mixedPassiveContentLoaded = securityInfo.mixedModePassive ==
                        GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED,
                    certificateSubject = runCatching {
                        certificate?.subjectX500Principal?.name
                    }.getOrNull(),
                    certificateIssuer = runCatching {
                        certificate?.issuerX500Principal?.name
                    }.getOrNull()
                )
                onConnectionSecurityChanged(latestConnectionSecurityInfo)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val generation = navigationTracker.progressGeneration() ?: return
                onProgressChanged(progress.coerceIn(0, 100), generation)
            }
        })
        session.setContentBlockingDelegate(object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                // Count only genuine tracker categories (ads, analytics,
                // social, content trackers). This delegate also reports
                // fingerprinting and cryptomining blocks — protection doing
                // its job, but not "trackers" — so they stay out of the
                // site-info panel's "Trackers blocked" number and the count
                // never overstates what its label claims (Kilo SUGGESTION,
                // PR #280).
                val trackerCategories = ContentBlocking.AntiTracking.AD or
                    ContentBlocking.AntiTracking.ANALYTIC or
                    ContentBlocking.AntiTracking.SOCIAL or
                    ContentBlocking.AntiTracking.CONTENT
                if (event.antiTrackingCategory and trackerCategories != 0) {
                    trackersBlockedCount += 1
                    onTrackersBlockedChanged(trackersBlockedCount)
                }
            }
        })
        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                onTitleChanged(title.orEmpty().ifBlank { "Page" })
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (selected) onFullscreenChanged(fullScreen)
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                onExternalResponse(response)
            }

            override fun onCrash(session: GeckoSession) {
                handleRendererProcessGone(GeckoRenderEvent.PROCESS_CRASHED)
            }

            override fun onKill(session: GeckoSession) {
                handleRendererProcessGone(GeckoRenderEvent.PROCESS_KILLED)
            }

            override fun onFirstComposite(session: GeckoSession) {
                paintSignalCount += 1
                clearRendererRecoveryFailures()
                autoRecoveryAttempts = 0
                recoveryWatchdogToken += 1
                rendererRecoveryRequired = false
                rendererRecoveryInProgress = false
                onRendererRecovery(GeckoRenderEvent.FIRST_COMPOSITE)
                captureTabPreviewAfterFirstComposite()
            }

            override fun onFirstContentfulPaint(session: GeckoSession) {
                paintSignalCount += 1
                // Paint is session-level and has no load ID. Associate the
                // visibility signal with the latest navigation; page-stop still
                // owns completion and progress for each individual generation.
                val generation = navigationTracker.contentPaintGeneration() ?: return
                onPageFirstContentfulPaint(generation)
            }
        })
        val restoredState = if (adoptedChildSession) null else initialSessionState?.let { encoded ->
            runCatching { GeckoSession.SessionState.fromString(encoded) }.getOrNull()
        }
        val startup = geckoSessionStartupPlan(
            adoptedChildSession = adoptedChildSession,
            hasRestorableState = restoredState != null,
            initialUrl = initialUrl
        )
        navigationTracker.setHostResumed(initiallyResumed)
        if (startup.openLocally) session.open(runtime)
        geckoView.setSession(session)
        attachExtensionRouterIfOpen()
        if (startup.restoreSavedState && restoredState != null) {
            // The restored page's load is a re-display of an already-open
            // page, not a user navigation: a transient failure at this
            // moment (network still coming back at cold start) must not
            // become the sticky "Page couldn't load" card.
            navigationTracker.markNextLoadAsRestore()
            session.restoreState(restoredState)
        } else if (startup.loadInitialUrl) {
            pendingSafeRetryUrl = geckoSafeRetryUrl("GET", initialUrl)
            if (geckoInitialUrlLoadIsRestore(startup, initialLoadIsRestore)) {
                navigationTracker.markNextLoadAsRestore()
            }
            try {
                session.loadUri(initialUrl)
            } catch (error: Exception) {
                // The marked load never started: drop the mark so it
                // cannot leak into an unrelated later navigation.
                navigationTracker.clearPendingLoadMarks()
                throw error
            }
        }
        updateActiveState()
    }

    private fun captureTabPreviewAfterFirstComposite() {
        val captureUrl = lastKnownPageUrl
        val captureGeneration = previewGeneration
        if (!shouldCaptureGeckoTabPreview(captureUrl, isIncognito) ||
            pendingPreviewGeneration == captureGeneration ||
            completedPreviewGeneration == captureGeneration
        ) return

        pendingPreviewGeneration = captureGeneration
        geckoView.post {
            if (!isCurrentPreviewCapture(captureUrl, captureGeneration)) {
                if (pendingPreviewGeneration == captureGeneration) pendingPreviewGeneration = null
                return@post
            }
            val capture = try {
                geckoView.capturePixels()
            } catch (_: Exception) {
                if (pendingPreviewGeneration == captureGeneration) pendingPreviewGeneration = null
                return@post
            }
            capture.accept(
                { bitmap ->
                    if (bitmap == null) {
                        if (pendingPreviewGeneration == captureGeneration) pendingPreviewGeneration = null
                    } else if (isCurrentPreviewCapture(captureUrl, captureGeneration)) {
                        pendingPreviewGeneration = null
                        completedPreviewGeneration = captureGeneration
                        onTabPreviewCaptured(captureUrl, bitmap)
                    } else {
                        if (pendingPreviewGeneration == captureGeneration) pendingPreviewGeneration = null
                        runCatching { bitmap.recycle() }
                    }
                },
                { _ ->
                    if (pendingPreviewGeneration == captureGeneration) pendingPreviewGeneration = null
                }
            )
        }
    }

    private fun isCurrentPreviewCapture(captureUrl: String, captureGeneration: Long): Boolean =
        !destroyed && session.isOpen &&
            shouldStoreGeckoTabPreview(
                capturedUrl = captureUrl,
                currentUrl = lastKnownPageUrl,
                capturedGeneration = captureGeneration,
                currentGeneration = previewGeneration,
                isIncognito = isIncognito
            )

    /**
     * Translate this tab's current page into [targetLanguage] with the
     * engine's on-device translations. The language model downloads on
     * first use (downloadModel = true); progress and the outcome arrive
     * through [pageTranslateState].
     */
    fun translateActivePage(targetLanguage: String) {
        val from = _pageTranslateState.value.detectedLanguageTag ?: return
        val target = targetLanguage.trim().lowercase()
        if (target.isBlank() || pageTranslateOfferTag(from, target) == null) return
        _pageTranslateState.update { it.copy(isBusy = true, error = null) }
        try {
            val options = TranslationsController.SessionTranslation.TranslationOptions
                .Builder()
                .downloadModel(true)
                .build()
            // Completion and failure both arrive through
            // onTranslationStateChange (requestedTranslationPair set, or
            // error set), which clears the busy flag. NOTE:
            // getSessionTranslation() is @Nullable in GeckoView — the
            // first CI build flagged the direct calls as unsafe.
            val translation = session.sessionTranslation
            if (translation == null) {
                _pageTranslateState.update {
                    it.copy(
                        isBusy = false,
                        error = "Translation is not available."
                    )
                }
                return
            }
            translation.translate(from, target, options)
        } catch (e: Exception) {
            _pageTranslateState.update {
                it.copy(
                    isBusy = false,
                    error = "Page translation isn't available for this page."
                )
            }
        }
    }

    /** Restore the page to its original, pre-translation state. */
    fun restoreOriginalPage() {
        try {
            session.sessionTranslation?.restoreOriginalPage()
            _pageTranslateState.update {
                it.copy(isTranslated = false, translatedFromTag = null, error = null)
            }
        } catch (e: Exception) {
            _pageTranslateState.update {
                it.copy(error = "Couldn't restore the original page.")
            }
        }
    }

    override fun canGoBack(): Boolean = canBack
    override fun goBack() {
        if (destroyed || !canBack) return
        try {
            if (!session.isOpen) {
                beginRendererRecovery()
                reopenAndRestore(lastKnownPageUrl)
            }
            session.goBack()
        } catch (error: Exception) {
            reportRecoveryFailure(error)
        }
    }
    override fun canGoForward(): Boolean = canForward
    override fun goForward() {
        if (destroyed || !canForward) return
        try {
            if (!session.isOpen) {
                beginRendererRecovery()
                reopenAndRestore(lastKnownPageUrl)
            }
            session.goForward()
        } catch (error: Exception) {
            reportRecoveryFailure(error)
        }
    }
    override fun loadUrl(url: String) {
        if (destroyed) return
        explicitBlankLoad = url.isBlank() || url.equals("about:blank", ignoreCase = true)
        pendingAutoRetryGeneration = null
        try {
            pendingSafeRetryUrl = geckoSafeRetryUrl("GET", url)
            setWideLayout(wideLayoutForUrl(url))
            if (!session.isOpen) {
                beginRendererRecovery()
                session.open(runtime)
                val restored = restoreLatestStateOrLoad(url)
                updateActiveState()
                if (!restored) return
            }
            session.loadUri(url)
        } catch (error: Exception) {
            reportRecoveryFailure(error)
        }
    }
    override fun setWideLayout(enabled: Boolean) {
        if (!destroyed) {
            session.settings.setViewportMode(DesktopLayoutPolicy.geckoViewportMode(enabled))
        }
    }
    override fun reload() {
        if (destroyed || rendererRecoveryInProgress) return
        pendingAutoRetryGeneration = null
        if (rendererRecoveryRequired && !rendererRecoveryRetryDecision().retryAllowed) {
            onRendererRecovery(GeckoRenderEvent.RECOVERY_RETRY_THROTTLED)
            return
        }
        val plan = currentRecoveryPlan()
        if (plan == GeckoRecoveryPlan.IN_PROGRESS) return
        if (rendererRecoveryRequired) {
            beginRendererRecovery(
                if (plan == GeckoRecoveryPlan.REBUILD_AND_RESTORE) {
                    GeckoRenderEvent.RECOVERY_STARTED
                } else {
                    GeckoRenderEvent.RECOVERY_RELOAD_STARTED
                }
            )
        }
        try {
            executeRecoveryPlan(plan)
            updateActiveState()
            if (rendererRecoveryRequired) armRecoveryWatchdog()
        } catch (error: Exception) {
            reportRecoveryFailure(error)
        }
    }

    private fun currentRecoveryPlan(): GeckoRecoveryPlan = geckoRecoveryPlan(
        sessionIsOpen = session.isOpen,
        recoveryRequired = rendererRecoveryRequired,
        recoveryInProgress = rendererRecoveryInProgress,
        hasSavedState = !latestSessionState.isNullOrBlank(),
        hasCurrentUrl = lastKnownPageUrl.isNotBlank() && lastKnownPageUrl != "about:blank"
    )

    /**
     * Executes one recovery attempt. The plan decides between a plain reload
     * (healthy session), a close + reopen + restore (session open but its
     * renderer died — reload() there is a silent no-op), and reopening a
     * closed session with its saved state so the page AND its history stack
     * come back. Other tabs are never touched.
     */
    private fun executeRecoveryPlan(plan: GeckoRecoveryPlan) {
        when (plan) {
            GeckoRecoveryPlan.IN_PROGRESS -> Unit
            GeckoRecoveryPlan.RELOAD_SESSION -> session.reload()
            GeckoRecoveryPlan.REBUILD_AND_RESTORE -> {
                runCatching { session.close() }
                session.open(runtime)
                restoreLatestStateOrLoad(lastKnownPageUrl)
            }
            GeckoRecoveryPlan.REOPEN_AND_RESTORE_STATE -> {
                session.open(runtime)
                restoreLatestStateOrLoad(lastKnownPageUrl)
            }
            GeckoRecoveryPlan.REOPEN_AND_LOAD_CURRENT_URL -> {
                navigationTracker.markNextLoadAsRestore()
                try {
                    session.open(runtime)
                    session.loadUri(lastKnownPageUrl)
                } catch (error: Exception) {
                    navigationTracker.clearPendingLoadMarks()
                    throw error
                }
            }
            GeckoRecoveryPlan.REOPEN_BLANK -> {
                session.open(runtime)
                session.loadUri("about:blank")
            }
        }
    }

    /**
     * Content process died (crash or system kill). Root cause of the old
     * dead-end: this used to surface the "This page stopped rendering" card
     * IMMEDIATELY and wait for a manual Reload — and if that reload hit a
     * still-open-but-dead session it silently did nothing while the
     * in-progress flag stayed set, so every later Reload was ignored too.
     * Now Click first tries automatic recovery (bounded); the failure event
     * (and therefore the card) fires only when attempts are exhausted.
     */
    private fun handleRendererProcessGone(event: GeckoRenderEvent) {
        // Only a death in front of the user counts toward the manual-
        // retry throttle: a background death attempts no recovery (it
        // defers), so recording it would let repeated background kills
        // fill the 3-in-60s window and throttle the user's own Reload
        // when they return (Kilo warning on PR #282, verified here).
        if (geckoRecoveryMayRunNow(selected, hostResumed)) {
            recordRendererRecoveryFailure()
        }
        rendererRecoveryRequired = true
        rendererRecoveryInProgress = false
        detachExtensionRouterAfterRendererFailure()
        if (!scheduleAutomaticRecovery()) {
            onRendererFailure(event, null)
        }
    }

    /** Returns false when no automatic attempt is allowed (cap reached,
     *  session destroyed, or an attempt is already running). A tab that is
     *  not in front defers instead: true is returned (no failure card) and
     *  [kickDeferredRecovery] runs the attempt on the next foreground
     *  return. */
    private fun scheduleAutomaticRecovery(): Boolean {
        if (!geckoRecoveryMayRunNow(selected, hostResumed)) {
            return true
        }
        if (!geckoAutoRecoveryAllowed(autoRecoveryAttempts, destroyed, rendererRecoveryInProgress)) {
            return false
        }
        autoRecoveryAttempts += 1
        geckoView.postDelayed({
            if (!destroyed && rendererRecoveryRequired) performAutomaticRecovery()
        }, GECKO_AUTO_RECOVERY_DELAY_MS)
        return true
    }

    private fun performAutomaticRecovery() {
        if (destroyed || !rendererRecoveryRequired || rendererRecoveryInProgress) return
        val plan = currentRecoveryPlan()
        if (plan == GeckoRecoveryPlan.IN_PROGRESS) return
        beginRendererRecovery(GeckoRenderEvent.AUTO_RECOVERY_STARTED)
        try {
            executeRecoveryPlan(plan)
            updateActiveState()
            armRecoveryWatchdog()
        } catch (error: Exception) {
            // Automatic attempts must not eat the user's manual-retry budget:
            // the throttle window counts crashes and manual failures, so a
            // working Reload stays available when the card finally shows.
            reportRecoveryFailure(error, recordForThrottle = false)
        }
    }

    /**
     * Safety net for a recovery dispatch that neither composites nor crashes
     * again (silent no-op): release the in-progress flag after a grace period
     * so the card's Reload button can never wedge permanently.
     */
    private fun armRecoveryWatchdog() {
        val token = ++recoveryWatchdogToken
        geckoView.postDelayed({
            if (!destroyed && rendererRecoveryInProgress && recoveryWatchdogToken == token) {
                rendererRecoveryInProgress = false
                // A recovery that produced neither a composite nor a new
                // crash inside the grace period was a silent no-op: show
                // the failure (whose Reload is now un-wedged) instead of
                // leaving the tab on a blank surface forever (Prince,
                // 2026-12-03). A late composite still clears the card via
                // onFirstComposite.
                if (rendererRecoveryRequired) {
                    onRendererFailure(GeckoRenderEvent.RECOVERY_FAILED, null)
                }
            }
        }, RECOVERY_WATCHDOG_MS)
    }
    override fun stopLoading() {
        if (destroyed) return
        pendingAutoRetryGeneration = null
        val cancelledGeneration = navigationTracker.cancelActive()
        try {
            session.stop()
        } catch (error: Exception) {
            navigationTracker.clearCancellation(cancelledGeneration)
            throw error
        }
    }

    override fun onPause() {
        hostResumed = false
        lastBackgroundedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
        // Loads in flight across this backgrounding are network-suspended by
        // the OS; the tracker must not treat their transient failures as
        // genuine page failures when their callbacks land around resume.
        navigationTracker.setHostResumed(false)
        updateActiveState()
    }

    override fun pauseTimers() {
        if (!destroyed) session.setActive(false)
    }

    override fun onResume() {
        hostResumed = true
        navigationTracker.setHostResumed(true)
        updateActiveState()
        kickDeferredRecovery()
        armForegroundPaintWatchdog()
    }

    override fun resumeTimers() {
        updateActiveState()
    }

    override fun setSelected(selected: Boolean) {
        this.selected = selected
        updateActiveState()
        if (selected) {
            kickDeferredRecovery()
            armForegroundPaintWatchdog()
        }
    }

    /**
     * Arms the silent-death watch for this foreground return. If the tab
     * paints nothing within [FOREGROUND_PAINT_WATCHDOG_MS] while a real
     * page should be showing, the death is fed into the SAME bounded
     * recovery a crash would have started (rebuild + restore, cap, then
     * the error card) — the page comes back by itself or the card offers
     * a Reload that actually works; never a silent blank again.
     */
    private fun armForegroundPaintWatchdog() {
        if (destroyed || !selected || !hostResumed) return
        if (!session.isOpen || rendererRecoveryRequired || rendererRecoveryInProgress) return
        val signalsAtArm = paintSignalCount
        val token = ++paintWatchdogToken
        geckoView.postDelayed({
            if (paintWatchdogToken != token) return@postDelayed
            val hasRealPage = lastKnownPageUrl.isNotBlank() &&
                lastKnownPageUrl != "about:blank"
            if (!foregroundPaintWatchdogShouldFire(
                    destroyed = destroyed,
                    selected = selected,
                    hostResumed = hostResumed,
                    sessionOpen = session.isOpen,
                    hasRealPage = hasRealPage,
                    loadInFlight = geckoLoadInFlightBlocksPaintWatchdog(
                        loadInFlight = pageLoadInFlight,
                        loadStartedAtElapsedMs = pageLoadStartedAtElapsedMs,
                        lastBackgroundedAtElapsedMs = lastBackgroundedAtElapsedMs,
                        nowElapsedMs = android.os.SystemClock.elapsedRealtime()
                    ),
                    recoveryRequired = rendererRecoveryRequired,
                    recoveryInProgress = rendererRecoveryInProgress,
                    signOfLifeSeen = paintSignalCount != signalsAtArm
                )
            ) return@postDelayed
            rendererRecoveryRequired = true
            detachExtensionRouterAfterRendererFailure()
            if (!scheduleAutomaticRecovery()) {
                onRendererFailure(GeckoRenderEvent.RECOVERY_FAILED, null)
            }
        }, FOREGROUND_PAINT_WATCHDOG_MS)
    }

    /**
     * Foreground return for a tab whose renderer died while it was not in
     * front: run the deferred recovery now, so the page comes back by
     * itself instead of waiting on the error card's Reload button. A
     * fresh return also earns a fresh bounded attempt set — deaths the
     * system dealt out while the app was away say nothing about the
     * page's health now. If recovery still cannot start, the failure
     * (and therefore the card) finally fires.
     */
    private fun kickDeferredRecovery() {
        if (destroyed || !rendererRecoveryRequired || rendererRecoveryInProgress) return
        if (!geckoRecoveryMayRunNow(selected, hostResumed)) return
        if (!geckoAutoRecoveryAllowed(autoRecoveryAttempts, destroyed, rendererRecoveryInProgress)) {
            autoRecoveryAttempts = 0
            // The fresh attempt set also earns a clean retry throttle:
            // the recorded failures belong to the background period
            // this return is recovering from, and must not throttle
            // the user's manual Reload if the card still appears
            // (Kilo warning on PR #282, verified here).
            clearRendererRecoveryFailures()
        }
        if (!scheduleAutomaticRecovery()) {
            onRendererFailure(GeckoRenderEvent.RECOVERY_FAILED, null)
        }
    }

    private fun updateActiveState() {
        if (destroyed || !session.isOpen) return
        attachExtensionRouterIfOpen()
        val active = selected && hostResumed
        session.setActive(active)
        extensionRouter?.setSelected(tabId, active)
    }

    private fun beginRendererRecovery(event: GeckoRenderEvent = GeckoRenderEvent.RECOVERY_STARTED) {
        if (rendererRecoveryInProgress) return
        rendererRecoveryRequired = true
        rendererRecoveryInProgress = true
        onRendererRecovery(event)
    }

    private fun rendererRecoveryRetryDecision(): GeckoRendererRetryDecision = synchronized(recoveryFailureLock) {
        geckoRendererRetryDecision(
            failureTimesMillis = recoveryFailureTimesMillis,
            nowMillis = android.os.SystemClock.elapsedRealtime()
        )
    }

    private fun recordRendererRecoveryFailure() {
        synchronized(recoveryFailureLock) {
            recoveryFailureTimesMillis = recordGeckoRendererFailure(
                failureTimesMillis = recoveryFailureTimesMillis,
                failedAtMillis = android.os.SystemClock.elapsedRealtime()
            )
        }
    }

    private fun clearRendererRecoveryFailures() {
        synchronized(recoveryFailureLock) {
            recoveryFailureTimesMillis = emptyList()
        }
    }

    /** Reopen the same session object, preserving its profile and saved history. */
    private fun reopenAndRestore(fallbackUrl: String): Boolean {
        session.open(runtime)
        val restored = restoreLatestStateOrLoad(fallbackUrl)
        updateActiveState()
        return restored
    }

    private fun restoreLatestStateOrLoad(fallbackUrl: String): Boolean {
        // Both branches re-display the tab's already-open page (saved state,
        // or its current URL when no state survived): mark the load as a
        // restore so a transient resume-time failure is retried silently
        // instead of surfacing the recovery card.
        navigationTracker.markNextLoadAsRestore()
        try {
            val restoredState = latestSessionState
                ?.takeIf { it.isNotBlank() }
                ?.let { encoded -> runCatching { GeckoSession.SessionState.fromString(encoded) }.getOrNull() }
            if (restoredState != null) {
                session.restoreState(restoredState)
                return true
            }
            session.loadUri(fallbackUrl.ifBlank { "about:blank" })
            return false
        } catch (error: Exception) {
            // The marked load never started: drop the mark so it cannot
            // leak into an unrelated later navigation, then let the
            // caller's existing failure handling run.
            navigationTracker.clearPendingLoadMarks()
            throw error
        }
    }

    /**
     * Silently reloads a page whose restore/background load failed with a
     * transient network error (the tracker suppressed the failure, so no
     * card is showing). Cancelled by any newer navigation (see onPageStart),
     * by explicit user actions, and on destroy; skipped while renderer
     * recovery owns the page, since its own restore reloads it.
     */
    private fun scheduleRestoreAutoRetry(url: String, failedGeneration: Long) {
        if (destroyed) return
        pendingAutoRetryGeneration = failedGeneration
        geckoView.postDelayed({
            if (destroyed || pendingAutoRetryGeneration != failedGeneration) return@postDelayed
            pendingAutoRetryGeneration = null
            if (rendererRecoveryRequired || rendererRecoveryInProgress) return@postDelayed
            navigationTracker.markNextLoadAsAutoRetry()
            try {
                session.loadUri(url)
            } catch (_: Exception) {
                // Session closed underneath us; the recovery path owns
                // restoring this tab and will load the page itself. Drop
                // the unconsumed auto-retry mark so it cannot leak into
                // that (or any other) later navigation.
                navigationTracker.clearPendingLoadMarks()
            }
        }, RESTORE_AUTO_RETRY_DELAY_MS)
    }

    private fun reportRecoveryFailure(error: Exception, recordForThrottle: Boolean = true) {
        if (recordForThrottle) recordRendererRecoveryFailure()
        rendererRecoveryRequired = true
        rendererRecoveryInProgress = false
        onRendererFailure(GeckoRenderEvent.RECOVERY_FAILED, error)
    }

    private fun attachExtensionRouterIfOpen() {
        if (!extensionAttached && session.isOpen && extensionRouter != null) {
            extensionRouter.attach(tabId, session)
            extensionAttached = true
        }
        attachUserscriptEngineIfOpen()
    }

    /**
     * Userscripts (B1): registers the userscript engine's native-message
     * delegate on this session. The delegate is what lets the built-in
     * engine extension's runner ask which scripts apply to a page; a
     * private session's delegate never hands out scripts.
     */
    private fun attachUserscriptEngineIfOpen() {
        if (!userscriptDelegateAttached && session.isOpen) {
            UserscriptEngine.attachSession(runtime, session, isIncognito)
            userscriptDelegateAttached = true
        }
        // DevTools bridge (B2): same registration shape; the bridge
        // extension itself stays disabled outside Developer mode, and
        // private sessions are excluded — DevTools never inspects them.
        if (!devToolsDelegateAttached && session.isOpen && !isIncognito) {
            DevToolsBridge.attachSession(runtime, session)
            devToolsDelegateAttached = true
        }
    }

    private fun detachExtensionRouterAfterRendererFailure() {
        // The userscript delegate registration is cheap to redo and the
        // recovered session may be a fresh one — always allow re-attach.
        userscriptDelegateAttached = false
        devToolsDelegateAttached = false
        if (!extensionAttached) return
        extensionRouter?.detachCrashedSession(tabId, session)
        extensionAttached = false
    }

    override fun detachFromParent() {
        (geckoView.parent as? ViewGroup)?.removeView(geckoView)
    }

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        pendingAutoRetryGeneration = null
        previewGeneration += 1
        pendingPreviewGeneration = null
        devicePermissionDelegate.rejectPendingAndroidPermission()
        extensionRouter?.detach(tabId, session)
        runCatching { geckoView.releaseSession() }
        runCatching { session.close() }
    }
}

/** Only an explicit, audio-only microphone request can reach Click's consent flow. */
private class NormalTabDevicePermissionDelegate(
    private val tabId: String,
    private val onWebsiteMicrophoneRequest: (
        String,
        String,
        () -> Unit,
        () -> Unit
    ) -> Unit,
    private val isSessionActive: () -> Boolean
) : GeckoSession.PermissionDelegate {
    private data class PendingAndroidAudioCallback(
        val callback: GeckoSession.PermissionDelegate.Callback,
        val requestedAtMillis: Long
    )

    // Gecko supplies no correlation ID here; pair callbacks FIFO with the
    // session's subsequent origin-aware media requests instead of replacing one.
    private val pendingAndroidAudioCallbacks = ArrayDeque<PendingAndroidAudioCallback>()

    companion object {
        // Bound per-session memory against a page flooding callbacks before Gecko's
        // paired media requests arrive; 32 permits a generous burst and overflow is logged.
        private const val MAX_PENDING_ANDROID_AUDIO_CALLBACKS = 32
        private const val PENDING_ANDROID_AUDIO_CALLBACK_TIMEOUT_MS = 30_000L
        private const val PERMISSION_LOG_TAG = "ClickMicPermissions"
    }

    fun rejectPendingAndroidPermission() {
        val callbacks = synchronized(pendingAndroidAudioCallbacks) {
            buildList {
                while (pendingAndroidAudioCallbacks.isNotEmpty()) {
                    add(pendingAndroidAudioCallbacks.removeFirst().callback)
                }
            }
        }
        callbacks.forEach { runCatching { it.reject() } }
    }

    override fun onAndroidPermissionsRequest(
        session: GeckoSession,
        permissions: Array<out String>?,
        callback: GeckoSession.PermissionDelegate.Callback
    ) {
        // This callback has no requesting origin. Hold a pure RECORD_AUDIO
        // callback until the media callback supplies the exact site. Never hold
        // camera or mixed Android permission requests.
        if (permissions?.toSet() != setOf(android.Manifest.permission.RECORD_AUDIO)) {
            callback.reject()
            return
        }
        val accepted = synchronized(pendingAndroidAudioCallbacks) {
            if (pendingAndroidAudioCallbacks.size >= MAX_PENDING_ANDROID_AUDIO_CALLBACKS) {
                false
            } else {
                pendingAndroidAudioCallbacks.addLast(
                    PendingAndroidAudioCallback(callback, android.os.SystemClock.elapsedRealtime())
                )
                true
            }
        }
        if (!accepted) {
            Log.w(PERMISSION_LOG_TAG, "Rejecting microphone request: pending callback queue is full")
            callback.reject()
        }
    }

    override fun onContentPermissionRequest(
        session: GeckoSession,
        perm: GeckoSession.PermissionDelegate.ContentPermission
    ): GeckoResult<Int> = GeckoResult.fromValue(
        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
    )

    override fun onMediaPermissionRequest(
        session: GeckoSession,
        uri: String,
        video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        callback: GeckoSession.PermissionDelegate.MediaCallback
    ) {
        val expiredAndroidCallbacks = mutableListOf<GeckoSession.PermissionDelegate.Callback>()
        val androidAudioCallback = synchronized(pendingAndroidAudioCallbacks) {
            val now = android.os.SystemClock.elapsedRealtime()
            while (true) {
                val firstPending = pendingAndroidAudioCallbacks.peekFirst() ?: break
                if (now - firstPending.requestedAtMillis <= PENDING_ANDROID_AUDIO_CALLBACK_TIMEOUT_MS) break
                expiredAndroidCallbacks += pendingAndroidAudioCallbacks.removeFirst().callback
            }
            if (pendingAndroidAudioCallbacks.isEmpty()) null
            else pendingAndroidAudioCallbacks.removeFirst().callback
        }
        expiredAndroidCallbacks.forEach { runCatching { it.reject() } }
        val microphone = audio?.firstOrNull {
            it.source == GeckoSession.PermissionDelegate.MediaSource.SOURCE_MICROPHONE
        }
        val origin = canonicalWebsiteMicrophoneOrigin(uri)
        val reject: () -> Unit = {
            androidAudioCallback?.let { runCatching { it.reject() } }
            runCatching { callback.reject() }
            Unit
        }
        if (origin == null || !isMicrophoneOnlyMediaRequest(
                origin = origin,
                hasVideoRequest = video != null,
                hasMicrophoneSource = microphone != null
            )
        ) {
            reject()
            return
        }
        onWebsiteMicrophoneRequest(
            tabId,
            origin,
            {
                if (isSessionActive()) {
                    val androidGrantSucceeded = androidAudioCallback
                        ?.let { runCatching { it.grant() }.isSuccess } ?: true
                    if (androidGrantSucceeded) {
                        runCatching { callback.grant(null, microphone) }
                            .onFailure { runCatching { callback.reject() } }
                    } else {
                        runCatching { callback.reject() }
                    }
                } else {
                    reject()
                }
            },
            reject
        )
    }
}
