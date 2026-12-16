package com.click.browser

import kotlin.math.roundToInt
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.webkit.WebChromeClient
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebSettingsCompat
import androidx.annotation.RequiresApi
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.click.browser.data.Bookmark
import com.click.browser.data.BrowserRepository
import com.click.browser.data.HistoryItem
import com.click.browser.data.DownloadItem
import com.click.browser.engine.*
import com.click.browser.extensions.ExtensionBrowserActivity
import com.click.browser.extensions.ExtensionBrowserRuntime
import com.click.browser.extensions.ExtensionInstallPolicy
import com.click.browser.extensions.InstalledAddonPanelAction
import com.click.browser.extensions.InstalledAddonPanelItem
import com.click.browser.extensions.InstalledAddonsPanel
import com.click.browser.extensions.safeBuildInstalledAddonPanelItems
import com.click.browser.extensions.NormalTabExtensionAction
import com.click.browser.extensions.NormalTabActionDispatchResult
import com.click.browser.extensions.NormalTabExtensionPopup
import com.click.browser.extensions.NormalTabExtensionRouter
import com.click.browser.extensions.PreinstalledExtensions
import com.click.browser.extensions.canExposeExtensionActions
import com.click.browser.extensions.effectivePolicyBlockers
import com.click.browser.ui.screens.*
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The profile this process is serving. A Click process serves exactly one
 * mode at a time (a mode switch hands over to a new process), so tab
 * creation reads the mode from here; it starts at the process's boot mode
 * and is kept in sync with the active mode by the browser content.
 */
@Volatile
internal var currentProcessMode: BrowserMode = V9Engine.bootMode

class TabItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    url: String = "about:blank",
    title: String = "New Tab",
    isIncognito: Boolean = false,
    initialWebView: WebView? = null,
    initialEngine: BrowserTabEngine = defaultBrowserTabEngine(currentProcessMode, isIncognito),
    initialGeckoSessionState: String? = null,
    initialGeckoSession: org.mozilla.geckoview.GeckoSession? = null,
    initialOpenerTabId: String? = null,
    initialFirstLoadIsRestore: Boolean = false
) {
    /**
     * True when this tab's page was already open before its current session
     * existed — restored from the saved snapshot, or a session recreated
     * after the LRU unload destroyed the previous one. The Gecko session
     * factory passes this to the session so a URL-only re-display load is
     * marked as a restore load (transient cold-start failures retry
     * silently instead of becoming the error card). Set at restore time
     * and whenever the LRU path unloads this tab's session.
     */
    internal var firstLoadIsRestore: Boolean = initialFirstLoadIsRestore
    /**
     * The tab that opened this one via window.open / target=_blank, if any.
     * A popup tab's own history holds only the popup page, so Back uses
     * this to return to the opener's page instead of falling through to
     * Home (Prince's stuck-junk-page report, 14 Nov 2026).
     *
     * Only GeckoView popup tabs record an opener: window.open is a
     * Gecko-only path here, and WebView tabs never set this —
     * their Back fallback stays the plain go-Home behaviour.
     */
    val openerTabId: String? = initialOpenerTabId
    /** Simple regular tabs run on WebView; Developer/Hack/Advance regular
     *  tabs and ALL private tabs run on GeckoView (see defaultBrowserTabEngine). */
    var engine by mutableStateOf(initialEngine)

    internal var browserSession: BrowserTabSession? by mutableStateOf(
        initialWebView?.let(::WebViewBrowserTabSession)
    )
        private set

    internal fun attachBrowserSession(session: BrowserTabSession?) {
        browserSession = session
    }

    internal var pendingGeckoSession: org.mozilla.geckoview.GeckoSession? = initialGeckoSession
        private set

    internal fun takePendingGeckoSession(): org.mozilla.geckoview.GeckoSession? =
        pendingGeckoSession.also { pendingGeckoSession = null }

    /** Compatibility access for existing WebView-only UI/features. */
    var webView: WebView?
        get() = (browserSession as? WebViewBrowserTabSession)?.webView
        set(value) {
            browserSession = value?.let(::WebViewBrowserTabSession)
        }

    var url by mutableStateOf(url)
    var connectionSecurity by mutableStateOf(ConnectionSecurityPolicy.unknown(url))
    /** Trackers/content blocked on this tab's current page (Gecko tabs; reset per navigation). */
    var trackersBlocked by mutableStateOf(0)
    /** The PERMISSION_TRACKING permission Gecko last reported for this tab's page. */
    var siteTrackingPermission: org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission? = null
    /** True when this tab's site has a tracking-protection exception (protection off for the site). */
    var trackingProtectionException by mutableStateOf(false)
    var title by mutableStateOf(title)
    var isIncognito by mutableStateOf(isIncognito)
    /** Private-tab website microphone choices are memory-only and disappear with this tab. */
    internal val privateWebsiteMicrophonePermissions = mutableStateMapOf<String, Boolean>()
    /** Private-tab website camera choices are memory-only and disappear with this tab. */
    internal val privateWebsiteCameraPermissions = mutableStateMapOf<String, Boolean>()
    /** Private-tab website location choices are memory-only and disappear with this tab. */
    internal val privateWebsiteLocationPermissions = mutableStateMapOf<String, Boolean>()
    /** Gecko's serialized history/scroll/form snapshot; never written for private tabs. */
    var geckoSessionState by mutableStateOf(initialGeckoSessionState)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    /** 0..100 page-load progress (drives the thin progress bar under the top bar). */
    var loadProgress by mutableStateOf(0)
    var isPageLoading by mutableStateOf(false)
    var hasCommittedContent by mutableStateOf(false)
    /** Set on foreground return (app resume / tab selection); cleared by the
     *  session's first composite. While set, the browsing surface shows this
     *  tab's last captured preview instead of an unpainted black/white void. */
    var awaitingForegroundPaint by mutableStateOf(false)
    internal val passwordAutofillPromptGuard =
        com.click.browser.engine.PasswordAccessPolicy.AutofillPromptGuard()
    var rendererRecoveryRequired by mutableStateOf(false)
    internal var geckoNavigationFailure by mutableStateOf<GeckoNavigationFailure?>(null)
    internal var webViewNavigationStopRecovery by mutableStateOf(false)
    var geckoNavigationGeneration by mutableStateOf(-1L)
}

/** Keeps the same logical tab selected after a close, without indexing past the list. */
internal fun activeTabIndexAfterClose(activeIndex: Int, closedIndex: Int, remainingCount: Int): Int {
    if (remainingCount <= 0) return 0
    return when {
        closedIndex < activeIndex -> (activeIndex - 1).coerceIn(0, remainingCount - 1)
        closedIndex == activeIndex -> activeIndex.coerceAtMost(remainingCount - 1)
        else -> activeIndex.coerceIn(0, remainingCount - 1)
    }
}

private data class ClosedTabUndo(
    val title: String,
    val url: String,
    val index: Int,
    val engine: BrowserTabEngine,
    val mode: BrowserMode
)

private data class PendingPasswordSaveOffer(
    val tabId: String,
    val sourceOrigin: String,
    val credential: SavedPassword
)

private data class PendingGeckoPasswordSaveOffer(
    val tabId: String,
    val session: org.mozilla.geckoview.GeckoSession,
    val request: org.mozilla.geckoview.GeckoSession.PromptDelegate.AutocompleteRequest<org.mozilla.geckoview.Autocomplete.LoginSaveOption>,
    val option: org.mozilla.geckoview.Autocomplete.LoginSaveOption,
    val completion: org.mozilla.geckoview.GeckoResult<org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse>,
    val credential: SavedPassword
)

private data class PendingAiSelectedTextOffer(
    val selectionId: String,
    val tabId: String,
    val pageUrl: String,
    val selection: AiSelectedTextPolicy.PreparedSelection
)

private data class PendingSelectedTextTranslation(
    val selectionId: String,
    val tabId: String,
    val pageUrl: String,
    val selection: AiSelectedTextPolicy.PreparedSelection
)

/**
 * A pending "open this link in its app?" confirmation (1.8.6 external app
 * handoff): a page navigated to an app destination without a user
 * gesture, so the user decides before Click switches apps.
 */
private class PendingExternalAppPrompt(
    val appLabel: String,
    val intent: Intent
)


/**
 * Page transition wrapper — subtle fade + slide on every navigation start.
 * Extracted to a top-level composable because [androidx.compose.animation.AnimatedVisibility]
 * can't be called by implicit receiver inside a ColumnScope (ambiguous with
 * ColumnScope.AnimatedVisibility). Purely visual: the WebView keeps loading
 * underneath, navigation is never blocked. Durations collapse to 0 when
 * [animationsEnabled] is false.
 */
@Composable
private fun PageTransitionWrapper(
    tick: Int,
    animationsEnabled: Boolean,
    content: @Composable () -> Unit
) {
    val pageAnimMs = if (animationsEnabled) 220 else 0
    val pageTransitionState = remember(tick) {
        MutableTransitionState(false).apply { targetState = true }
    }
    AnimatedVisibility(
        visibleState = pageTransitionState,
        enter = fadeIn(tween(pageAnimMs)) +
                slideInHorizontally(tween(pageAnimMs)) { it / 14 },
        modifier = Modifier.fillMaxSize()
    ) {
        content()
    }
}

// FragmentActivity (extends ComponentActivity) — keeps the page-transition
// animations from main AND the Fragment support BiometricPrompt needs.
class MainActivity : FragmentActivity() {

    // App language (English / اردو / Roman Urdu) applies before anything inflates.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.click.browser.engine.AppLanguage.wrapContext(newBase))
    }

    private lateinit var modeManager: ModeManager
    private lateinit var repository: BrowserRepository
    private lateinit var playlistManager: PlaylistManager

    // Cached copy of the "background audio" setting for onPause/onResume,
    // which run outside composition. Synced from the composable state.
    @Volatile private var backgroundAudioEnabledCached: Boolean = false

    // Cached copy of the Privacy & Safety "clear data on exit" setting for
    // onDestroy, which runs outside composition. Synced from composable state.
    @Volatile private var clearOnExitCached: Boolean = false

    // Cached copy of the active profile's custom search engines for
    // formatUrl(), which runs outside composition. Synced from state.
    @Volatile private var customSearchEnginesCached: List<com.click.browser.engine.CustomSearchEngine> = emptyList()

    // Guards the deferred pre-installed-extensions pass: it runs once, after
    // the first successful page load, instead of racing the first page's
    // first composite at startup (1.8.5 ANR fix).
    private val preinstalledExtensionsKicked =
        java.util.concurrent.atomic.AtomicBoolean(false)

    // Deep-link URL from a news notification tap (NewsNotifications.EXTRA_OPEN_URL).
    // Set from onCreate (cold start) or onNewIntent (warm, singleTask); consumed
    // once by the composable, which opens it in a new tab.
    private val notificationOpenUrl = mutableStateOf<String?>(null)

    // Live copies of composable state for use inside WebViewClient callbacks,
    // which are created once and would otherwise capture stale values.
    private var liveMode: BrowserMode = BrowserMode.SIMPLE
    private var liveNightMode = false
    private var liveDataSaver = false
    // Advance Mode intro animation toggle (Settings; default ON).
    private var liveAdvanceIntroEnabled = true
    // Brave-inspired privacy quick wins (live copies for WebViewClient callbacks).
    private var liveStripTrackingParams = true
    private var liveForgetfulBrowsing = false
    private var liveForgetfulExceptions: Set<String> = emptySet()
    // Accessibility: force zoom / reader mode / reduced motion.
    private var liveForceZoom = false
    private var liveReaderMode = false
    private var liveReducedMotion = false
    // Sharp View: full-density WebView rendering. Default ON.
    private var liveSharpViewEnabled = true
    // On-device site data (DOM storage) master switch. Default ON.
    private var liveOnDeviceSiteDataEnabled = true
    // Global "Desktop site" default from Site settings (AppSettings). The
    // click://flags desktopDefault keeps working; either source enables it.
    private var liveDesktopSiteDefault = false
    private val effectiveDesktopDefault: Boolean
        get() = liveFlags.desktopDefault || liveDesktopSiteDefault
    // HTTPS mode: "off" | "standard" | "strict" + per-site Strict exceptions.
    private var liveHttpsMode = "standard"
    private var liveHttpsStrictExceptions: Set<String> = emptySet()
    // DNT + GPC privacy signals (opt-in, default off).
    private var liveDntEnabled = false
    private var liveGpcEnabled = false
    private var liveWebRtcBlocked = false
    // Live copy of explicit per-site wide-layout preferences. Updating this
    // immediately after a DataStore write prevents reloads from seeing stale state.
    private var liveDesktopOverrides: Map<String, Boolean> = emptyMap()
    private var liveForceDesktopMode = false
    // Live copy of supported per-site content settings, persisted per host
    // and engine mode via BrowserRepository.
    private var liveSiteSettings: Map<String, com.click.browser.engine.SiteSettings> = emptyMap()
    // Live copy of the global ad-block toggle for WebViewClient callbacks.
    private var liveAdBlockerEnabled: Boolean = true
    // Live copies of the Protection settings (Settings → Protection /
    // Privacy & Safety) for WebViewClient callbacks and WebView settings
    // application. The Gecko side is driven through ProtectionRuntime.
    private var liveProtectionLevel: String = "standard"
    private var liveBlockThirdPartyCookies: Boolean = false
    private var liveSafeBrowsingEnabled: Boolean = true
    // Live copy of experimental flags (click://flags) for WebViewClient callbacks.
    private var liveFlags = ExperimentalFlags()
    // Biometric private-tab lock: live copies for onPause(), which runs
    // outside compose scope.
    private var liveBiometricLockEnabled = false
    private var liveHasIncognitoTabs = false
    private val privateLockedFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    // Whole-app lock (1.8.9 C2): same pattern as the private-tab lock.
    private var liveAppLockEnabled = false
    private val appLockedFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    // LockRelockPolicy stamps: when the app last backgrounded while the
    // corresponding lock was DISENGAGED (0 = no stamp → the lock stays).
    private var appLockBackgroundedAtMillis = 0L
    private var privateLockBackgroundedAtMillis = 0L
    private val passwordManagerAuthenticatedFlow = MutableStateFlow(false)
    private var passwordAuthenticationInFlight = false
    // Default-browser flow: pending external link from an ACTION_VIEW intent
    // (drained into a new tab by the composable) + the current
    // default-browser status shown in Settings and used for the one-time
    // first-launch prompt.
    private val pendingExternalUrl = MutableStateFlow<String?>(null)
    private val pendingOpenDownloads = MutableStateFlow(false)
    /** Completed engine download to open-with when Downloads opens (from the
     *  completion notification's tap). */
    private val pendingOpenDownloadRecord = MutableStateFlow<String?>(null)
    /** Set by the update-available notification tap; drained in onResume. */
    private val pendingAppUpdate = MutableStateFlow(false)
    private var downloadNotifPermissionRequestedThisSession = false
    private val downloadNotificationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val activityResumeCount = MutableStateFlow(0L)
    private val isDefaultBrowserState = MutableStateFlow(false)
    private val defaultBrowserLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // The system role dialog closed (granted, denied or dismissed):
            // re-check the truth rather than trusting the result code.
            isDefaultBrowserState.value =
                DefaultBrowserHelper.isDefaultBrowser(this)
        }
    // Text scaling live copies for WebViewClient callbacks (per-host map).
    private var liveGlobalTextScale = com.click.browser.engine.TextScaleStore.DEFAULT
    private var liveHostTextScales: Map<String, Int> = emptyMap()
    // DevTools captures only while the Developer-mode panel is open on the
    // matching WebView. Network and Console data are collected only on their
    // selected tabs; the target is volatile because request callbacks may run off UI.
    private val devToolsLogs = androidx.compose.runtime.mutableStateListOf<com.click.browser.engine.LogEntry>()
    private val devToolsNetwork = androidx.compose.runtime.mutableStateListOf<com.click.browser.engine.NetworkRequest>()
    private val devToolsSources = androidx.compose.runtime.mutableStateListOf<String>()
    @Volatile private var devToolsCaptureEnabled: Boolean = false
    @Volatile private var devToolsConsoleCaptureEnabled: Boolean = false
    @Volatile private var devToolsTargetWebView: WebView? = null
    /** Gecko counterpart of [devToolsTargetWebView] (B2): the bridge
     *  session whose console stream the open panel is showing. */
    @Volatile private var devToolsTargetGeckoSession: org.mozilla.geckoview.GeckoSession? = null
    @Volatile private var devToolsSessionGeneration: Long = 0L
    @Volatile private var devToolsConsoleCaptureGeneration: Long = 0L

    /** Call on the main thread when a panel, page, tab, or engine session changes. */
    private fun invalidateDevToolsSession(): Long {
        devToolsSessionGeneration += 1
        devToolsConsoleCaptureGeneration += 1
        return devToolsSessionGeneration
    }

    /** Thread-safe log append, rejected if its page/tab session ended while queued. */
    private fun addDevToolsLog(
        entry: com.click.browser.engine.LogEntry,
        expectedTarget: WebView,
        captureGeneration: Long
    ) {
        val apply = {
            if (com.click.browser.engine.DevToolsInspectionPolicy.acceptsSessionResult(
                    capturedGeneration = captureGeneration,
                    currentGeneration = devToolsConsoleCaptureGeneration,
                    targetMatches = devToolsTargetWebView === expectedTarget,
                    sessionActive = devToolsConsoleCaptureEnabled
                )
            ) {
                devToolsLogs.add(entry)
                if (devToolsLogs.size > 500) devToolsLogs.removeAt(0)
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) apply()
        else runOnUiThread { apply() }
    }

    /** Gecko console append (B2): same acceptance discipline as
     *  [addDevToolsLog], keyed on the bridge session instead of a WebView. */
    private fun addDevToolsGeckoLog(
        entry: com.click.browser.engine.LogEntry,
        expectedSession: org.mozilla.geckoview.GeckoSession,
        captureGeneration: Long
    ) {
        val apply = {
            if (com.click.browser.engine.DevToolsInspectionPolicy.acceptsSessionResult(
                    capturedGeneration = captureGeneration,
                    currentGeneration = devToolsConsoleCaptureGeneration,
                    targetMatches = devToolsTargetGeckoSession === expectedSession,
                    sessionActive = devToolsConsoleCaptureEnabled
                )
            ) {
                devToolsLogs.add(entry)
                if (devToolsLogs.size > 500) devToolsLogs.removeAt(0)
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) apply()
        else runOnUiThread { apply() }
    }

    /** Apply a network-log update only if its original WebView session is still active. */
    private fun updateDevToolsNetwork(
        expectedTarget: WebView,
        sessionGeneration: Long,
        update: (List<com.click.browser.engine.NetworkRequest>) -> List<com.click.browser.engine.NetworkRequest>
    ) {
        val apply = {
            if (com.click.browser.engine.DevToolsInspectionPolicy.acceptsSessionResult(
                    capturedGeneration = sessionGeneration,
                    currentGeneration = devToolsSessionGeneration,
                    targetMatches = devToolsTargetWebView === expectedTarget,
                    sessionActive = devToolsCaptureEnabled
                )
            ) {
                val updated = update(devToolsNetwork.toList())
                devToolsNetwork.clear()
                devToolsNetwork.addAll(updated)
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) apply()
        else runOnUiThread { apply() }
    }

    private fun recordDevToolsRequest(
        view: WebView?,
        request: WebResourceRequest?,
        blockedByClick: Boolean = false
    ) {
        val sessionGeneration = devToolsSessionGeneration
        if (!devToolsCaptureEnabled || view == null || view !== devToolsTargetWebView || request == null) return
        val url = request.url.toString()
        val scheme = request.url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        val method = request.method.orEmpty().ifBlank { "GET" }
        val isMainFrame = request.isForMainFrame
        val webViewKey = System.identityHashCode(view)
        updateDevToolsNetwork(view, sessionGeneration) { entries ->
            if (blockedByClick) {
                com.click.browser.engine.DevToolsNetworkLog.blocked(
                    entries, method, url, isMainFrame, webViewKey
                )
            } else {
                com.click.browser.engine.DevToolsNetworkLog.observed(
                    entries, method, url, isMainFrame, webViewKey
                )
            }
        }
    }

    private fun recordDevToolsHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        response: WebResourceResponse?
    ) {
        val sessionGeneration = devToolsSessionGeneration
        if (!devToolsCaptureEnabled || view == null || view !== devToolsTargetWebView || request == null || response == null) return
        val url = request.url.toString()
        val scheme = request.url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        val method = request.method.orEmpty().ifBlank { "GET" }
        val isMainFrame = request.isForMainFrame
        val webViewKey = System.identityHashCode(view)
        updateDevToolsNetwork(view, sessionGeneration) { entries ->
            com.click.browser.engine.DevToolsNetworkLog.httpError(
                entries, method, url, isMainFrame, webViewKey,
                response.statusCode, reason = null
            )
        }
    }

    private fun recordDevToolsLoadError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        val sessionGeneration = devToolsSessionGeneration
        if (!devToolsCaptureEnabled || view == null || view !== devToolsTargetWebView || request == null) return
        val url = request.url.toString()
        val scheme = request.url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        val method = request.method.orEmpty().ifBlank { "GET" }
        val isMainFrame = request.isForMainFrame
        val webViewKey = System.identityHashCode(view)
        // Keep the stable error code only; WebView descriptions can contain a
        // raw URL or server-provided text that may expose page-specific data.
        val description = error?.errorCode?.let { "WebView error $it" } ?: "WebView load error"
        updateDevToolsNetwork(view, sessionGeneration) { entries ->
            com.click.browser.engine.DevToolsNetworkLog.loadError(
                entries, method, url, isMainFrame, webViewKey, description
            )
        }
    }
    // Crash-restore: latest restorable-tab snapshot for this boot mode, kept
    // outside composable scope so onDestroy() and v9SwitchMode() can persist
    // it and mark clean exits without touching UI state. The mirror is updated
    // after composition; only the DataStore write is debounced.
    private var liveRestoreTabs: List<SavedTab> = emptyList()
    private var liveRestoreActiveIndex: Int = 0
    @Volatile private var modeSwitchInProgress: Boolean = false

    // Registry of live WebViews for flag-driven cleanup (clear-on-exit).
    private val liveWebViews = mutableListOf<android.webkit.WebView>()
    // Engine-neutral lifecycle registry for regular Gecko tabs. Private tabs
    // remain on WebView until Gecko's private-profile cleanup is verified.
    private val liveBrowserSessions = mutableListOf<BrowserTabSession>()
    // Main-thread set of exact Gecko storage contexts used during this Activity.
    private val geckoContextIdsUsedInActivity = linkedSetOf<String>()
    private val geckoTabActionsState = androidx.compose.runtime.mutableStateOf(
        emptyMap<String, List<NormalTabExtensionAction>>()
    )
    private val geckoTabPopupState = androidx.compose.runtime.mutableStateOf<NormalTabExtensionPopup?>(null)
    private var normalTabExtensionRouter: NormalTabExtensionRouter? = null

    private fun normalTabExtensionRouter(): NormalTabExtensionRouter =
        normalTabExtensionRouter ?: synchronized(this) {
            normalTabExtensionRouter ?: NormalTabExtensionRouter(
                runtime = ExtensionBrowserRuntime.get(applicationContext),
                onActionsChanged = { tabId, actions ->
                    val update = {
                        geckoTabActionsState.value = geckoTabActionsState.value.toMutableMap().apply {
                            if (actions.isEmpty()) remove(tabId) else put(tabId, actions)
                        }
                    }
                    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                    else runOnUiThread { update() }
                },
                onPopupChanged = { popup ->
                    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                        geckoTabPopupState.value = popup
                    } else {
                        runOnUiThread { geckoTabPopupState.value = popup }
                    }
                },
                onPopupFailed = { popup ->
                    // Feed the Developer dashboard's Recent Errors card: the
                    // popup router reports each FAILED transition exactly once.
                    recordGeckoRendererDiagnostic(
                        tabId = popup.ownerTabId,
                        url = null,
                        code = com.click.browser.engine.ClickCatLogCode.EXTENSION_POPUP_FAILED,
                        eventDetails = "Extension popup failed to render (${popup.failureEvent?.name ?: "unknown event"}): ${popup.title}"
                    )
                }
            ).also { normalTabExtensionRouter = it }
        }

    private fun destroyLiveGeckoSessions() {
        val geckoSessions = liveBrowserSessions.filterIsInstance<GeckoBrowserTabSession>()
        geckoSessions.forEach { session -> runCatching { session.destroy() } }
        liveBrowserSessions.removeAll(geckoSessions.toSet())
        geckoTabActionsState.value = emptyMap()
    }

    private fun recordGeckoRendererDiagnostic(
        tabId: String,
        url: String?,
        code: com.click.browser.engine.ClickCatLogCode,
        eventDetails: String,
        error: Throwable? = null
    ) {
        val memoryInfo = runCatching {
            getSystemService(android.app.ActivityManager::class.java)?.let { manager ->
                android.app.ActivityManager.MemoryInfo().also { info ->
                    manager.getMemoryInfo(info)
                }
            }
        }.getOrNull()
        val availableMemoryMb = memoryInfo?.availMem?.div(1024L * 1024L)
        val memoryThresholdMb = memoryInfo?.threshold?.div(1024L * 1024L)
        com.click.browser.engine.ClickDiagnosticsLog.record(
            context = this,
            code = code,
            toMode = liveMode,
            rendererDetails = com.click.browser.engine.ClickRendererDiagnosticDetails(
                tabId = tabId,
                url = url,
                geckoViewVersion = BuildConfig.GECKOVIEW_VERSION,
                androidVersion = "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
                availableMemoryMb = availableMemoryMb,
                eventDetails = eventDetails,
                exceptionType = error?.javaClass?.name,
                deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim(),
                systemLowMemory = memoryInfo?.lowMemory,
                memoryThresholdMb = memoryThresholdMb,
                exceptionDetails = com.click.browser.engine.safeRendererExceptionDetails(error)
            )
        )
    }

    private fun requestGeckoModeDataClear(mode: BrowserMode) {
        requestGeckoContextDataClear(geckoContextIdFor(mode))
    }

    private fun requestGeckoContextDataClear(contextId: String) {
        runCatching {
            ExtensionBrowserRuntime.get(applicationContext).storageController
                .clearDataForSessionContext(contextId)
        }
    }

    private var ttsEngine: TextToSpeech? = null

    /**
     * Fullscreen video exit hook. Set by the active WebChromeClient when a
     * page enters fullscreen video (onShowCustomView); cleared on exit.
     * The BackHandler invokes this first so back exits fullscreen video
     * instead of navigating back.
     */
    var exitFullscreenVideo: (() -> Unit)? by androidx.compose.runtime.mutableStateOf(null)

    override fun onPause() {
        super.onPause()
        passwordManagerAuthenticatedFlow.value = false
        normalTabExtensionRouter?.deactivateActiveSession()
        // Standard browser behavior: pause live tab sessions when the app is
        // backgrounded, so page audio/video stops — UNLESS the user
        // explicitly enabled "Background audio" in Settings (a generic
        // media setting, never tied to any specific site or service).
        if (!backgroundAudioEnabledCached) {
            liveBrowserSessions.forEach { session ->
                try { session.onPause() } catch (_: Exception) { }
                try { session.pauseTimers() } catch (_: Exception) { }
            }
        }
        // LockRelockPolicy: remember when we backgrounded from an
        // unlocked state, per lock, so a quick return can skip the
        // prompt. Backgrounding while already locked leaves no stamp —
        // the lock then always stays (fail closed).
        val backgroundedAt = android.os.SystemClock.elapsedRealtime()
        if (!privateLockedFlow.value) privateLockBackgroundedAtMillis = backgroundedAt
        if (!appLockedFlow.value) appLockBackgroundedAtMillis = backgroundedAt
        // Biometric private-tab lock: whenever the app goes to background
        // while the lock is enabled and at least one incognito tab exists,
        // the private tabs re-lock. The overlay + BiometricPrompt handle
        // the unlock on return.
        if (liveBiometricLockEnabled && liveHasIncognitoTabs) {
            privateLockedFlow.value = true
        }
        // App lock (1.8.9 C2): the whole app re-locks on backgrounding —
        // but only when the device can still authenticate. If the user
        // removed every biometric/PIN after enabling the lock, re-locking
        // would strand them on a lock screen they can never open.
        if (liveAppLockEnabled && com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
            appLockedFlow.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        activityResumeCount.value += 1L
        // LockRelockPolicy: a return within the grace window silently
        // releases locks that engaged on backgrounding — the app reopens
        // smoothly instead of demanding a biometric for a one-second
        // interruption. This runs before composition reads the flows,
        // so the lock overlay and its automatic prompt never appear.
        val resumedAt = android.os.SystemClock.elapsedRealtime()
        if (appLockedFlow.value &&
            !com.click.browser.engine.LockRelockPolicy.shouldKeepLock(appLockBackgroundedAtMillis, resumedAt)
        ) {
            appLockedFlow.value = false
        }
        if (privateLockedFlow.value &&
            !com.click.browser.engine.LockRelockPolicy.shouldKeepLock(privateLockBackgroundedAtMillis, resumedAt)
        ) {
            privateLockedFlow.value = false
        }
        appLockBackgroundedAtMillis = 0L
        privateLockBackgroundedAtMillis = 0L
        // Update-available notification tap: offer Play's flexible update flow.
        if (pendingAppUpdate.value) {
            pendingAppUpdate.value = false
            com.click.browser.engine.AppUpdateChecker.startFlexibleFlow(this)
        }
        // The fallback default-apps page (pre-Android 10) does not return an
        // ActivityResult, so always refresh the role state when we come back.
        isDefaultBrowserState.value = DefaultBrowserHelper.isDefaultBrowser(this)
        liveBrowserSessions.forEach { session ->
            try { session.onResume() } catch (_: Exception) { }
            try { session.resumeTimers() } catch (_: Exception) { }
        }
        normalTabExtensionRouter?.refreshAll()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val switchConfirmed = ClickDiagnosticsLog.confirmModeSwitchWindowFocus(
                context = this,
                focusedMode = V9Engine.bootMode,
                bootBlocked = V9Engine.isBootBlocked
            )
            if (switchConfirmed) {
                sendBroadcast(
                    android.content.Intent(ModeSwitchActivity.ACTION_TARGET_PROFILE_FOCUSED)
                        .setPackage(packageName)
                )
            }
        }
    }

    /**
     * Warm-path deep links: singleTask delivers intents here instead of
     * creating a second MainActivity.
     * - News notification tap: EXTRA_OPEN_URL → open article in a new tab.
     * - External ACTION_VIEW link: open in a new foreground tab.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenDownloadsIntent(intent)
        consumeNotificationUrl(intent)
        // Link delivered to the already-running instance: open it in a new
        // foreground tab via the pending-URL flow.
        externalViewUrl(intent)?.let { pendingExternalUrl.value = it }
    }

    private fun consumeOpenDownloadsIntent(intent: Intent) {
        if (intent.getBooleanExtra(com.click.browser.engine.CustomDownloadNotifications.EXTRA_OPEN_DOWNLOADS, false)) {
            intent.removeExtra(com.click.browser.engine.CustomDownloadNotifications.EXTRA_OPEN_DOWNLOADS)
            pendingOpenDownloads.value = true
            intent.getStringExtra(com.click.browser.engine.ClickDownloadNotifications.EXTRA_OPEN_WITH_RECORD)
                ?.takeIf { it.isNotBlank() }
                ?.let { recordId ->
                    intent.removeExtra(com.click.browser.engine.ClickDownloadNotifications.EXTRA_OPEN_WITH_RECORD)
                    pendingOpenDownloadRecord.value = recordId
                }
        }
        if (intent.getBooleanExtra(com.click.browser.engine.AppUpdateChecker.EXTRA_OPEN_UPDATE, false)) {
            intent.removeExtra(com.click.browser.engine.AppUpdateChecker.EXTRA_OPEN_UPDATE)
            pendingAppUpdate.value = true
        }
    }

    /**
     * Pulls [NewsNotifications.EXTRA_OPEN_URL] out of [intent] (once) into
     * [notificationOpenUrl]. Only http(s) URLs are accepted — the extra
     * comes from our own notification, but intents are an exposed surface.
     */
    private fun consumeNotificationUrl(intent: Intent) {
        val url = intent.getStringExtra(NewsNotifications.EXTRA_OPEN_URL)
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: return
        intent.removeExtra(NewsNotifications.EXTRA_OPEN_URL)
        notificationOpenUrl.value = url
    }

    override fun onDestroy() {
        if (V9Engine.isBootBlocked) {
            super.onDestroy()
            return
        }
        try { ttsEngine?.shutdown() } catch (_: Exception) { }
        normalTabExtensionRouter?.closePopup()
        destroyLiveGeckoSessions()
        // Experimental flags: clear data / history on exit. The user-facing
        // Privacy & Safety "Clear data on exit" setting joins the same path,
        // but only on a real finish (not a configuration teardown).
        val userClearOnExit = clearOnExitCached && isFinishing
        if (liveFlags.clearOnExit || userClearOnExit) {
            // GeckoView requires sessions for a context to be closed before its
            // persistent context data can be fully removed.
            geckoContextIdsToClearOnExit(V9Engine.bootMode, geckoContextIdsUsedInActivity)
                .forEach(::requestGeckoContextDataClear)
            try {
                liveWebViews.forEach { it.clearCache(true) }
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
            } catch (_: Exception) { }
        }
        if (liveFlags.clearHistoryOnExit || userClearOnExit) {
            val modeToClear = V9Engine.bootMode
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    repository.clearHistoryFor(modeToClear)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        RecentlyClosedTabs.clearForHistoryScope(modeToClear)
                    }
                } catch (_: Exception) { }
            }
        }
        super.onDestroy()
    }

    /** True for direct PDF links — intercepted for the in-app viewer offer. */
    private fun isPdfUrl(url: String): Boolean =
        com.click.browser.engine.DirectDownloadPolicy.isPdfFileUrl(url)

    /**
     * Long-press menu helpers (links + images). All actions are real —
     * no dead menu items.
     */
    private fun copyLongPressText(text: String, toastMsg: String) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Click Browser", text))
            Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Copy failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareLongPressText(text: String, chooserTitle: String) {
        try {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            startActivity(Intent.createChooser(share, chooserTitle))
        } catch (e: Exception) {
            Toast.makeText(this, "Share failed.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Saves a long-pressed image to Downloads/ClickBrowser via DownloadManager
     * (same established pattern as other browser downloads — no storage permission
     * needed on API 29+). blob:/data: URLs can't be fetched by DownloadManager,
     * so those get an honest toast instead of a dead button.
     */
    private fun saveLongPressImage(url: String) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, "This image can't be saved directly.", Toast.LENGTH_LONG).show()
            return
        }
        var fileName = url.substringAfterLast("/").substringBefore("?").take(64)
        if (fileName.isBlank() || !fileName.contains(".")) {
            val ext = when {
                url.contains(".png", ignoreCase = true) -> "png"
                url.contains(".webp", ignoreCase = true) -> "webp"
                url.contains(".gif", ignoreCase = true) -> "gif"
                else -> "jpg"
            }
            fileName = "click_image_${System.currentTimeMillis()}.$ext"
        }
        // Honors the user's download-location setting (phone / app-private / custom).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            enqueueAndRecordDownload(url, fileName)
        }
    }

    /**
     * Records every started download in Click's own records with its exact
     * destination path, so the Downloads screen always shows the file and
     * where it went; DownloadManager/custom-transfer state is layered on top
     * (and de-duplicated against these records) by the Downloads screen.
     */
    private suspend fun enqueueAndRecordDownload(
        url: String,
        fileName: String,
        locationOverride: String? = null,
        userAgent: String? = null,
        mode: BrowserMode = liveMode,
        mimeType: String? = null
    ) {
        // Per-site "Automatic downloads" gate (Site settings): when the
        // user blocked downloads for this host, refuse here — this funnel
        // covers the WebView download listener and in-app download actions.
        val downloadHost = try {
            android.net.Uri.parse(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (downloadHost.isNotEmpty() &&
            liveSiteSettings.forHost(downloadHost)?.autoDownloads == false
        ) {
            Toast.makeText(
                this,
                "Downloads are blocked for $downloadHost in Site settings",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        // Download notifications are ON by default in Click; Android 13+
        // still requires the runtime grant. Ask once per session, in the
        // context of the user's first download — downloads proceed either way.
        if (!downloadNotifPermissionRequestedThisSession &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !com.click.browser.engine.ClickDownloadNotifications.hasRuntimePermission(this)
        ) {
            downloadNotifPermissionRequestedThisSession = true
            runCatching {
                downloadNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val saved = DownloadHelper.enqueue(
            context = this,
            url = url,
            fileName = fileName,
            locationOverride = locationOverride,
            userAgent = userAgent,
            mode = mode,
            mimeType = mimeType
        ) ?: return
        repository.addDownloadItemFor(
            mode,
            DownloadItem(
                fileName = saved.fileName,
                url = url,
                path = saved.location,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    /**
     * Downloads a PDF to the app cache dir for the in-app viewer.
     * Returns the file, or null on failure. Call off the main thread.
     */
    private fun downloadPdfToCache(url: String): java.io.File? {
        return try {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val req = okhttp3.Request.Builder().url(url).get()
                .header("User-Agent", android.webkit.WebSettings.getDefaultUserAgent(applicationContext))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                // Sanity cap: 50 MB.
                val file = java.io.File(cacheDir, "click_pdf_${System.currentTimeMillis()}.pdf")
                file.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val n = body.byteStream().read(buf)
                        if (n < 0) break
                        total += n
                        if (total > 50L * 1024 * 1024) {
                            file.delete()
                            return null
                        }
                        out.write(buf, 0, n)
                    }
                }
                // Verify it looks like a PDF.
                val header = ByteArray(5)
                java.io.FileInputStream(file).use { it.read(header) }
                if (String(header) != "%PDF-") {
                    file.delete()
                    return null
                }
                file
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * "Open in app" menu action: hands the current web page to another
     * installed app — the site's own app when it claims the link, or
     * another browser. Click itself is excluded from the chooser so the
     * page can never bounce straight back into Click.
     */
    private fun openPageInExternalApp(url: String) {
        if (!ExternalSchemePolicy.isAppOpenablePage(url)) {
            Toast.makeText(this, "Open a web page first to open it in an app.", Toast.LENGTH_SHORT).show()
            return
        }
        val parsedUri = runCatching { android.net.Uri.parse(url) }.getOrNull()
        if (parsedUri == null) {
            Toast.makeText(this, "This page can't be opened in an app.", Toast.LENGTH_SHORT).show()
            return
        }
        val viewIntent = Intent(Intent.ACTION_VIEW, parsedUri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                packageManager.queryIntentActivities(
                    viewIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(viewIntent, PackageManager.MATCH_ALL)
            }
        }.getOrDefault(emptyList())
        val externalHandlers = handlers.filter { it.activityInfo.packageName != packageName }
        if (externalHandlers.isEmpty()) {
            Toast.makeText(this, "No other app can open this page.", Toast.LENGTH_SHORT).show()
            return
        }
        val ownComponents = handlers
            .filter { it.activityInfo.packageName == packageName }
            .map { android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
            .toTypedArray()
        val chooser = Intent.createChooser(viewIntent, "Open in app").apply {
            if (ownComponents.isNotEmpty()) {
                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ownComponents)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(chooser) }.onFailure {
            Toast.makeText(this, "Couldn't open another app for this page.", Toast.LENGTH_SHORT).show()
        }
    }

    /** Applies the privacy toggles to a WebView's settings. Idempotent. */    private fun applyPrivacyToggles(
        webView: WebView,
        httpsMode: String = liveHttpsMode,
        nightMode: Boolean = liveNightMode,
        dataSaver: Boolean = liveDataSaver
    ) {
        val s = webView.settings
        // Standard + Strict both forbid mixed content; Off allows compat mode.
        s.mixedContentMode = if (httpsMode == "off") {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        } else {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        s.blockNetworkImage = dataSaver
        s.loadsImagesAutomatically = !dataSaver
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, nightMode)
        }
        // Safe Browsing: harmful-site protection for WebView tabs, honoring
        // the Privacy & Safety setting AND the click://flags experiment
        // (either one can turn it off). Hits surface via the framework
        // onSafeBrowsingHit (API 27+).
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(
                s,
                com.click.browser.engine.ProtectionPolicy.effectiveSafeBrowsing(
                    liveSafeBrowsingEnabled, liveFlags.safeBrowsing
                )
            )
        }
    }

    /**
     * Query-param stripping (Brave-style): removes tracking params from a
     * navigation URL when the toggle is on. Returns the original URL when
     * stripping is off or nothing was stripped.
     */
    private fun cleanTrackingUrl(url: String): String {
        if (!liveStripTrackingParams) return url
        return QueryParamStripper.strip(url) ?: url
    }


    /**
     * Applies the experimental flags (click://flags) to a WebView's settings.
     * Idempotent — safe to call on every recomposition.
     */
    private fun applyExperimentalFlags(webView: WebView) {
        val s = webView.settings
        val f = liveFlags
        // OR with dataSaver: the flag adds blocking, never removes it.
        s.blockNetworkImage = s.blockNetworkImage || f.blockImages
        s.javaScriptCanOpenWindowsAutomatically = !f.blockPopups
        s.mediaPlaybackRequiresUserGesture = f.autoplayBlock
        if (f.forceZoom) {
            s.setSupportZoom(true)
            s.builtInZoomControls = true
            s.displayZoomControls = false
            s.loadWithOverviewMode = true
            s.useWideViewPort = true
        }
        s.textZoom = if (f.textZoomLarge) 125 else 100
        // Only overrides when the flag explicitly allows mixed content.
        if (f.mixedContentAllow) {
            s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        val cm = android.webkit.CookieManager.getInstance()
        cm.setAcceptCookie(f.cookieAccept)
        try {
            // The Protection screen's "Block third-party cookies" toggle ORs
            // with the click://flags experiment.
            cm.setAcceptThirdPartyCookies(
                webView,
                !com.click.browser.engine.ProtectionPolicy.effectiveBlockThirdPartyCookies(
                    liveBlockThirdPartyCookies, f.blockThirdPartyCookies
                )
            )
        } catch (_: Exception) { }
        webView.overScrollMode = if (f.overscrollGlow) {
            android.view.View.OVER_SCROLL_ALWAYS
        } else {
            android.view.View.OVER_SCROLL_NEVER
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(
                s,
                com.click.browser.engine.ProtectionPolicy.effectiveSafeBrowsing(
                    liveSafeBrowsingEnabled, f.safeBrowsing
                )
            )
        }
        // Strong protection uses the aggressive WebView filter list even
        // when the click://flags experiment is off.
        AdBlocker.aggressive = com.click.browser.engine.ProtectionPolicy.shouldUseAggressiveFilterList(
            liveProtectionLevel, f.aggressiveAdblock
        )
        // Per-site overrides win over the global values set above. This
        // pass runs on every recomposition (AndroidView update block), so
        // without this re-apply it would silently undo the current site's
        // own cookie / sound / pop-up / third-party-cookie choices moments
        // after they were applied (Kilo CRITICAL/WARNING, PR #215).
        // applyPerSiteSettings no-ops when the current host has no
        // overrides, and it never calls back into this function.
        try {
            applyPerSiteSettings(webView, webView.url)
        } catch (_: Exception) { }
    }

    /** Applies FLAG_SECURE from the block-screenshots flag. */
    private fun applyScreenshotFlag() {
        if (liveFlags.blockScreenshots) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    /** Applies the resolved per-site layout, preserving profile and global defaults. */
    private fun applyPerSiteDesktop(webView: WebView, url: String?) {
        val host = try {
            android.net.Uri.parse(url ?: "").host?.lowercase().orEmpty()
        } catch (e: Exception) {
            ""
        }
        val desktop = DesktopLayoutPolicy.enabledForHost(
            host = host,
            overrides = liveDesktopOverrides,
            mode = liveMode,
            forceDesktopMode = liveForceDesktopMode,
            desktopDefault = effectiveDesktopDefault
        )
        modeManager.applyDesktopOverride(webView, liveMode, desktop)
    }

    /** Resolve the persisted viewport preference for a URL on either browser engine. */
    private fun wideLayoutEnabledForUrl(url: String): Boolean {
        val host = try {
            android.net.Uri.parse(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        return DesktopLayoutPolicy.enabledForHost(
            host = host,
            overrides = liveDesktopOverrides,
            mode = liveMode,
            forceDesktopMode = liveForceDesktopMode,
            desktopDefault = effectiveDesktopDefault
        )
    }

    private fun applyWideLayoutToTab(tab: TabItem, enabled: Boolean, reload: Boolean = true) {
        tab.browserSession?.setWideLayout(enabled)
        if (reload) tab.browserSession?.reload()
    }

    /** Persist and publish the choice before a caller reloads the current page. */
    private suspend fun persistDesktopOverride(host: String, desktop: Boolean) {
        val normalizedHost = host.trim().trimEnd('.').lowercase()
        repository.setDesktopOverride(normalizedHost, desktop)
        liveDesktopOverrides = liveDesktopOverrides + (normalizedHost to desktop)
    }

    /**
     * Applies the per-site settings overrides for the given URL on top of the
     * mode settings. Called at WebView creation and before every navigation
     * (same call sites as applyPerSiteDesktop).
     *
     * Honest scope per toggle:
     * - JavaScript: real WebSettings toggle per WebView.
     * - Text zoom: real WebSettings.textZoom per WebView.
     * - Third-party cookies: real per-WebView CookieManager toggle.
     * - Images: loadsImagesAutomatically per WebView.
     * - Pop-ups: javaScriptCanOpenWindowsAutomatically per WebView.
     * - Ad-block is stored here for shouldInterceptRequest. Website camera,
     *   microphone, and location permissions are granted through the
     *   WebChromeClient consent flows, not here; website notifications are
     *   never granted by this build.
     * Wide layout stays in the existing per-site preference path.
     */
    private fun applyPerSiteSettings(
        webView: WebView,
        url: String?,
        override: com.click.browser.engine.SiteSettings? = null
    ) {
        val host = try {
            android.net.Uri.parse(url ?: "").host?.lowercase().orEmpty()
        } catch (e: Exception) {
            ""
        }
        if (host.isEmpty()) return
        // `override` carries the just-saved settings so the sheet's Apply
        // doesn't race the DataStore flow emission.
        val site = override ?: liveSiteSettings.forHost(host) ?: return
        val s = webView.settings
        site.javaScript?.let { s.javaScriptEnabled = it }
        site.textZoom?.let { s.textZoom = it }
        site.thirdPartyCookies?.let { allow ->
            try {
                android.webkit.CookieManager.getInstance()
                    .setAcceptThirdPartyCookies(webView, allow)
            } catch (_: Exception) {
            }
        }
        // Chrome-style v2: per-site images + pop-ups.
        site.images?.let {
            s.loadsImagesAutomatically = it
            s.blockNetworkImage = !it
        }
        site.popups?.let { allowPopups ->
            s.javaScriptCanOpenWindowsAutomatically = allowPopups
            try {
                s.setSupportMultipleWindows(allowPopups)
            } catch (_: Exception) {
            }
        }
        // First-party cookies. NOTE: CookieManager is a process-global
        // singleton on Android — setAcceptCookie is not per-WebView, so the
        // value follows the most recently applied site (the same limitation
        // as Click's global cookie flag in applyExperimentalFlags).
        site.cookies?.let { allow ->
            try {
                android.webkit.CookieManager.getInstance().setAcceptCookie(allow)
            } catch (_: Exception) {
            }
        }
        // Sound / autoplay: allowing sound means media may play without a
        // user gesture on this site; blocking it requires a gesture first.
        site.sound?.let { allowSound ->
            s.mediaPlaybackRequiresUserGesture = !allowSound
        }
    }

    /**
     * Per-site ad-block decision for a page host: site override wins,
     * otherwise the global adBlockerEnabled applies.
     */
    private fun isAdBlockEnabledForHost(host: String?): Boolean {
        if (host.isNullOrEmpty()) return adBlockerEnabledGlobal()
        val site = liveSiteSettings.forHost(host.lowercase())
        return site?.adBlock ?: adBlockerEnabledGlobal()
    }

    /**
     * Reads the global ad-block state without touching composable state:
     * the Settings toggle AND the Protection level (level Off disables
     * WebView filter-list blocking globally; per-site overrides still win
     * for their host in [isAdBlockEnabledForHost]).
     */
    private fun adBlockerEnabledGlobal(): Boolean =
        liveAdBlockerEnabled &&
            liveProtectionLevel != com.click.browser.engine.ProtectionPolicy.LEVEL_OFF

    /** Shared pretty error page used by both onReceivedError variants. */
    /** Extracts the lowercase host from a URL ("" on failure). */
    private fun hostOfUrl(url: String): String = try {
        android.net.Uri.parse(url).host?.lowercase().orEmpty()
    } catch (_: Exception) {
        ""
    }

    // Website sign-in/OAuth flows intentionally stay inside Click's tabs
    // (see GoogleAuthPolicy): there is no Custom Tab / external-browser
    // handoff for them anymore.

    /**
     * Returns true if [host] is an IPv4 address (e.g. 182.180.50.52).
     * IP-address hosts must NEVER be upgraded to HTTPS — most IP servers
     * have no TLS certificate, so the upgrade breaks them. HTTP is loaded
     * directly with a warning (not blocked).
     */
    private fun isIpAddress(host: String): Boolean {
        if (host.isBlank()) return false
        val parts = host.split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.all { it.isDigit() } &&
                try { part.toInt() in 0..255 } catch (_: Exception) { false }
        }
    }

    /**
     * HTTPS-Strict block page: shown instead of loading a plain-http URL
     * when HTTPS mode is Strict and the host has no exception. Offers a
     * one-tap HTTPS retry and points at the per-site exception list in
     * Settings → Privacy & Security.
     */
    private fun showHttpsBlockedPage(view: WebView?, blockedUrl: String, host: String) {
        val safeUrl = blockedUrl.take(300).replace("<", "&lt;").replace(">", "&gt;")
        val safeHost = host.take(120).replace("<", "&lt;").replace(">", "&gt;")
        val httpsTry = ("https://" + blockedUrl.removePrefix("http://")).replace("'", "%27")
        val customHtml = """
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                    body { background-color: #0f172a; color: #f8fafc; font-family: sans-serif; text-align: center; padding: 50px 24px; }
                    h1 { color: #f59e0b; font-size: 22px; }
                    p { color: #94a3b8; font-size: 15px; line-height: 1.5; }
                    code { color: #f8fafc; font-size: 13px; word-break: break-all; }
                    .btn { background-color: #3b82f6; border: none; color: white; padding: 12px 24px; border-radius: 8px; font-weight: bold; cursor: pointer; margin-top: 16px; font-size: 15px; }
                    .note { margin-top: 24px; font-size: 13px; color: #64748b; }
                </style>
            </head>
            <body>
                <h1>🔒 Blocked: insecure connection</h1>
                <p>HTTPS Strict mode blocked this page because it uses plain <b>http</b> (not encrypted).</p>
                <p><code>$safeUrl</code></p>
                <button class="btn" onclick="location.href='$httpsTry'">Try HTTPS anyway</button>
                <p class="note">Trust this site over http? Add <b>$safeHost</b> to the HTTPS-Strict exception list in Settings → Privacy &amp; Security.</p>
            </body>
            </html>
        """.trimIndent()
        view?.loadDataWithBaseURL(null, customHtml, "text/html", "UTF-8", null)
    }

    private fun showBrowserErrorPage(view: WebView?, description: String?, retryUrl: String?) {
        view?.loadDataWithBaseURL(null, browserErrorPageHtml(description, retryUrl), "text/html", "UTF-8", null)
    }

    /** Reads text aloud with the system TTS engine. */
    private fun speakOutLoud(text: String) {
        try {
            val engine = ttsEngine
            if (engine == null) {
                ttsEngine = TextToSpeech(this) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsEngine?.language = Locale.getDefault()
                        ttsEngine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "click_tts")
                    } else {
                        Toast.makeText(this, "TTS engine failed to start", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "click_tts")
            }
            Toast.makeText(this, "Reading page aloud…", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "TTS not available: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Starts a device-credential/strong-biometric gate for a sensitive password action. */
    private fun promptPasswordAction(
        title: String,
        subtitle: String,
        onCancelled: () -> Unit = {},
        onAuthenticated: () -> Unit
    ): Boolean {
        if (!com.click.browser.engine.PrivateTabLock.canLock(this) || passwordAuthenticationInFlight) {
            return false
        }
        passwordAuthenticationInFlight = true
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    passwordAuthenticationInFlight = false
                    onAuthenticated()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    passwordAuthenticationInFlight = false
                    onCancelled()
                }
            }
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            infoBuilder.setAllowedAuthenticators(com.click.browser.engine.PrivateTabLock.AUTHENTICATORS)
        } else {
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }
        return try {
            prompt.authenticate(infoBuilder.build())
            true
        } catch (_: Exception) {
            passwordAuthenticationInFlight = false
            false
        }
    }

    /** Shows the AndroidX BiometricPrompt to unlock private tabs. */
    fun promptUnlockPrivateTabs() {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    privateLockedFlow.value = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    // Stay locked — the user can tap Unlock to retry. No-op
                    // on user-cancel so we don't nag.
                }
            }
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock private tabs")
            .setSubtitle("Authenticate to view your private tabs")
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            infoBuilder.setAllowedAuthenticators(com.click.browser.engine.PrivateTabLock.AUTHENTICATORS)
        } else {
            // API 29 and below: combined authenticators aren't supported —
            // fall back to the device-credential-allowed prompt.
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }
        val info = infoBuilder.build()
        try {
            prompt.authenticate(info)
        } catch (_: Exception) {
            // Biometric stack hiccup — stay locked; retry via the button.
        }
    }

    /** App-lock prompt (1.8.9 C2): same construction as the private-tab prompt. */
    fun promptUnlockApp() {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    appLockedFlow.value = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    // Stay locked — the user can tap Unlock to retry.
                }
            }
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Click")
            .setSubtitle("Authenticate to open Click")
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            infoBuilder.setAllowedAuthenticators(com.click.browser.engine.PrivateTabLock.AUTHENTICATORS)
        } else {
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }
        try {
            prompt.authenticate(infoBuilder.build())
        } catch (_: Exception) {
            // Biometric stack hiccup — stay locked; tell the user to retry
            // via the button instead of failing silently.
            Toast.makeText(this, "Couldn't start authentication — tap Unlock to retry", Toast.LENGTH_SHORT).show()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // API 35+ enforces edge-to-edge for targetSdk 35+ — opt in and handle
        // WindowInsets in Compose so no chrome is hidden behind system bars.
        enableEdgeToEdge()

        // App lock (1.8.9 C2): cold-start locked when enabled and the device
        // can actually authenticate. One-time read — the overlay + prompt
        // handle unlocking; the live flag keeps onPause() re-locking.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            try {
                val enabled = dataStore.data.first()[AppSettings.APP_LOCK_ENABLED] == true
                liveAppLockEnabled = enabled
                if (enabled && com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
                    appLockedFlow.value = true
                }
            } catch (e: Exception) {
                // DataStore read failed — fail CLOSED (lock the app) rather
                // than silently opening it unlocked, but only when the
                // device can actually authenticate, so we never strand the
                // user on an unopenable lock screen.
                android.util.Log.w("ClickAppLock", "App-lock setting read failed", e)
                if (com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
                    appLockedFlow.value = true
                }
            }
        }

        if (V9Engine.isBootBlocked) {
            val recoveryModeManager = ModeManager(this)
            setContent {
                val scope = rememberCoroutineScope()
                var simpleModeSaved by rememberSaveable { mutableStateOf(false) }
                var isSaving by remember { mutableStateOf(false) }
                var recoveryMessage by remember { mutableStateOf<String?>(null) }

                MaterialTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Browser startup paused",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Click couldn't initialize the selected browser profile. Browsing is paused to avoid opening data from a different mode.",
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (simpleModeSaved) {
                                    "Simple mode is saved. Close and reopen Click to continue in a fresh process."
                                } else {
                                    "You can choose Simple mode below. Click will save that choice, then you can reopen the app."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            recoveryMessage?.let { message ->
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(24.dp))
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    if (simpleModeSaved) {
                                        finishAffinity()
                                    } else {
                                        isSaving = true
                                        recoveryMessage = null
                                        scope.launch {
                                            try {
                                                recoveryModeManager.setMode(BrowserMode.SIMPLE)
                                                simpleModeSaved = true
                                            } catch (_: Exception) {
                                                recoveryMessage = "Click couldn't save Simple mode. Please try again."
                                            } finally {
                                                isSaving = false
                                            }
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    when {
                                        isSaving -> "Saving Simple mode…"
                                        simpleModeSaved -> "Close Click"
                                        else -> "Switch to Simple mode"
                                    }
                                )
                            }
                            if (!simpleModeSaved) {
                                TextButton(onClick = { finishAffinity() }) {
                                    Text("Exit")
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        consumeOpenDownloadsIntent(intent)

        // Play in-app update availability check (throttled to once a day;
        // posts the update-available notification Prince asked for).
        com.click.browser.engine.AppUpdateChecker.checkOnStart(this)

        // News notification deep link (cold start): consume the article URL
        // once so the composable below opens it in a new tab. Skipped on
        // recreation (rotation / process death) — the URL was already
        // consumed or is preserved by the tab-restore path.
        if (savedInstanceState == null) {
            consumeNotificationUrl(intent)
        }

        modeManager = ModeManager(this)
        repository = BrowserRepository(this)
        playlistManager = PlaylistManager(this)
        // Launched from another app's link (Click is / was picked as default
        // browser): use the link as the first tab's URL so the user lands on
        // it instead of the homepage.
        val startViewUrl = externalViewUrl(intent)
        // Bundled ad/tracker filter lists (assets) + weekly remote updates.
        com.click.browser.engine.FilterListManager.init(this)
        // Translate language list (asset-overridable, built-in fallback).
        com.click.browser.engine.MlKitTranslator.loadLanguages(this)

        setContent {
            // First-run feature cards replace the repeated full-screen intro.
            var onboardingReady by rememberSaveable { mutableStateOf(false) }
            var showOnboarding by rememberSaveable { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            fun finishFirstRunOnboarding() {
                showOnboarding = false
                scope.launch {
                    dataStore.edit {
                        it[AppSettings.ONBOARDING_COMPLETED] = true
                        // The tour already explains Advance, so do not stack its old
                        // first-entry specification sheet immediately afterward.
                        it[AppSettings.ADVANCE_SPECS_SEEN] = true
                    }
                }
            }
            BackHandler(enabled = onboardingReady && showOnboarding) {
                finishFirstRunOnboarding()
            }
            val activeMode by modeManager.modeFlow.collectAsState(initial = V9Engine.bootMode)
            val appResumeCount by activityResumeCount.collectAsState()
            // Palette selection is shared across profiles; each mode keeps its own label and behavior.
            var lightThemeVariant by rememberSaveable { mutableStateOf(LightThemeVariant.CREAM) }
            var autoRotateThemes by rememberSaveable { mutableStateOf(false) }
            // Real theme choice (Light / Dark / Follow system), loaded from
            // prefs below and changed from Settings → Appearance.
            var themeMode by rememberSaveable { mutableStateOf(ThemeController.MODE_AUTO) }
            val systemDark = isSystemInDarkTheme()
            val darkActive = ThemeController.resolveDark(themeMode, systemDark)
            var wallpaperUri by remember { mutableStateOf<String?>(null) }
            // Local user profile (1.9.3): name + photo for the homepage
            // profile icon in all four modes. On-device only, no account.
            var userProfileName by remember { mutableStateOf("") }
            var userProfilePhotoUri by remember { mutableStateOf<String?>(null) }
            var showProfileEditor by remember { mutableStateOf(false) }
            // Current profile's history, feeding address-bar suggestions.
            var historyItems by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
            LaunchedEffect(Unit) {
                repository.historyFlow.collect { historyItems = it }
            }
            // Same for bookmarks: bookmark matches rank above history in
            // address-bar suggestions (see SearchSuggestions.localMatches).
            var bookmarkItems by remember { mutableStateOf<List<com.click.browser.data.Bookmark>>(emptyList()) }
            LaunchedEffect(Unit) {
                repository.bookmarksFlow.collect { bookmarkItems = it }
            }
            val theme = remember(activeMode, lightThemeVariant, darkActive) {
                ModeThemes.forMode(activeMode, dark = darkActive, lightVariant = lightThemeVariant)
            }

            val themeColors = if (theme.dark) {
                darkColorScheme(
                    primary = theme.primary,
                    surface = theme.surface,
                    background = theme.background,
                    secondary = theme.secondary,
                    onBackground = theme.onBackground,
                    onSurface = theme.onSurface
                )
            } else {
                lightColorScheme(
                    primary = theme.primary,
                    surface = theme.surface,
                    background = theme.background,
                    secondary = theme.secondary,
                    onBackground = theme.onBackground,
                    onSurface = theme.onSurface
                )
            }

            // Browser Premium Feature States
            // Cold start with an external link: it becomes the first tab.
            val tabs = remember { mutableStateListOf<TabItem>(TabItem(url = startViewUrl ?: homeUrl(), title = "New Tab")) }
            var activeTabIndex by remember { mutableStateOf(0) }
            val currentTab = tabs.getOrNull(activeTabIndex) ?: TabItem(url = "about:blank")
            // Foreground-return paint gate (Prince, 2026-12-03): selecting a
            // tab or returning to the app marks the current tab as awaiting
            // its first composite, so the surface shows the tab's last
            // preview instead of a black/white void until Gecko paints.
            LaunchedEffect(activeTabIndex) {
                tabs.getOrNull(activeTabIndex)?.let { tab ->
                    if (tab.engine == BrowserTabEngine.GECKOVIEW && tab.hasCommittedContent) {
                        tab.awaitingForegroundPaint = true
                    }
                }
            }
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        tabs.getOrNull(activeTabIndex)?.let { tab ->
                            if (tab.engine == BrowserTabEngine.GECKOVIEW && tab.hasCommittedContent) {
                                tab.awaitingForegroundPaint = true
                            }
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(activeTabIndex, currentTab.id, tabs.size) {
                tabs.forEachIndexed { index, tab ->
                    tab.browserSession?.setSelected(index == activeTabIndex)
                }
            }
            // Only address/search submissions request keyboard dismissal after page load;
            // do not hide keyboards opened by page forms or unrelated tab navigation.
            var pendingKeyboardDismissTabId by remember { mutableStateOf<String?>(null) }
            SideEffect {
                val (snapshot, active) = buildRestorableSnapshot(
                    tabs.map {
                        RestorableTabState(
                            it.url, it.title, it.isIncognito, it.engine, it.geckoSessionState
                        )
                    },
                    activeTabIndex
                )
                liveRestoreTabs = snapshot
                liveRestoreActiveIndex = active
            }

            var showTabsManager by remember { mutableStateOf(false) }
            // Tab groups for the switcher's filter chips/badges; refreshed
            // each time the switcher opens.
            var switcherGroups by remember { mutableStateOf<List<com.click.browser.engine.TabGroup>>(emptyList()) }
            LaunchedEffect(showTabsManager) {
                if (showTabsManager) {
                    switcherGroups = runCatching {
                        com.click.browser.engine.TabGroupStore.list(this@MainActivity)
                    }.getOrDefault(emptyList())
                }
            }
            // Chrome/Mises-style browser menu (bottom sheet) + recent tabs +
            // delete-browsing-data confirmation.
            var showBrowserMenu by remember { mutableStateOf(false) }
            // Customizable menu: user-defined order + hidden items.
            var menuOrder by remember {
                mutableStateOf(MenuCustomization.DEFAULT_ORDER)
            }
            var menuHidden by remember {
                mutableStateOf(setOf<MenuCustomization.MenuItemId>())
            }
            var showMenuCustomize by remember { mutableStateOf(false) }
            // Premium UI v2: bottom-left FAB feature menu (always visible).
            var showFeatureMenu by remember { mutableStateOf(false) }
            // Tab-close snackbar with UNDO (Premium UI v2).
            val snackbarHostState = remember { SnackbarHostState() }
            var lastClosedTab by remember { mutableStateOf<ClosedTabUndo?>(null) }
            var tabUndoSnackbarJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            var showRecentTabs by remember { mutableStateOf(false) }
            var showDeleteBrowsingConfirm by remember { mutableStateOf(false) }
            // Bumps every time a tab thumbnail is captured → recomposes the
            // visual tab switcher if it happens to be open.
            var thumbnailVersion by remember { mutableStateOf(0) }
            val approvedExtensionOptionsBasesByTab = remember {
                androidx.compose.runtime.mutableStateMapOf<String, String>()
            }

            fun cancelPendingTabUndoSnackbar() {
                tabUndoSnackbarJob?.cancel()
                tabUndoSnackbarJob = null
                val currentSnackbar = snackbarHostState.currentSnackbarData
                if (currentSnackbar != null &&
                    currentSnackbar.visuals.message == "Tab closed" &&
                    currentSnackbar.visuals.actionLabel == "UNDO"
                ) {
                    currentSnackbar.dismiss()
                }
            }

            fun reopenClosedTab(closedTab: ClosedTab) {
                if (closedTab.mode != activeMode) return
                val pendingUndo = lastClosedTab
                if (pendingUndo?.url == closedTab.url && pendingUndo.mode == closedTab.mode) {
                    lastClosedTab = null
                    cancelPendingTabUndoSnackbar()
                }
                tabs.add(
                    TabItem(
                        url = closedTab.url,
                        title = closedTab.title,
                        // One engine only: a reopened tab always comes back
                        // in GeckoView, even if it was closed as a legacy
                        // WebView tab — no more GeckoTab/WebTab split.
                        initialEngine = migrateRestoredRegularTabEngine(closedTab.engine, activeMode)
                    )
                )
                activeTabIndex = tabs.size - 1
                RecentlyClosedTabs.remove(closedTab)
            }

            /**
             * Close every tab at once (tab-switcher overflow menu). Mirrors
             * closeTabAt's cleanup — Recently Closed push, thumbnail drop,
             * session destroy — minus the per-tab UNDO snackbar, and ends on
             * one fresh tab. Forgetful Browsing is honoured too: with every
             * tab gone, each closed non-incognito site was the last one
             * showing its host, so those hosts are forgotten immediately
             * (bulk close has no UNDO window to defer to). Closing only
             * private tabs lands on a fresh private tab, so the user never
             * silently drops out of the private context.
             */
            fun closeAllTabs() {
                cancelPendingTabUndoSnackbar()
                lastClosedTab = null
                val closedTabs = tabs.toList()
                closedTabs.forEach { closed ->
                    approvedExtensionOptionsBasesByTab.remove(closed.id)
                    RecentlyClosedTabs.push(
                        title = closed.title,
                        url = closed.url,
                        isIncognito = closed.isIncognito,
                        mode = activeMode,
                        engine = closed.engine
                    )
                    TabThumbnailStore.remove(closed.id)
                    closed.browserSession?.let { session ->
                        liveBrowserSessions.remove(session)
                        try { session.detachFromParent() } catch (_: Exception) { }
                        try { session.destroy() } catch (_: Exception) { }
                    }
                    closed.takePendingGeckoSession()?.let { pending ->
                        runCatching { pending.close() }
                    }
                    closed.webView?.let { liveWebViews.remove(it) }
                }
                tabs.clear()
                if (closedTabs.isNotEmpty() && closedTabs.all { it.isIncognito }) {
                    tabs.add(TabItem(url = "about:blank", title = "Private Tab", isIncognito = true))
                } else {
                    tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                }
                activeTabIndex = 0
                showTabsManager = false
                // Forgetful Browsing (see the doc above): forget the
                // distinct hosts no remaining tab shows.
                val remainingHosts = tabs.map { ForgetfulBrowsing.hostOf(it.url) }
                val hostsToForget = closedTabs
                    .filter { !it.isIncognito }
                    .mapNotNull { ForgetfulBrowsing.hostOf(it.url) }
                    .distinct()
                    .filter { host ->
                        ForgetfulBrowsing.shouldForget(
                            liveForgetfulBrowsing,
                            liveForgetfulExceptions,
                            host,
                            remainingHosts
                        )
                    }
                if (hostsToForget.isNotEmpty()) {
                    scope.launch {
                        hostsToForget.forEach { ForgetfulBrowsing.forgetHost(it) }
                    }
                }
            }

            /**
             * Home action (bottom nav + browser menu): switch TO the home
             * tab instead of overwriting the current one. Before this fix
             * both Home handlers set `currentTab.url = "about:blank"` and
             * loaded a blank page into the current tab's session, which
             * destroyed the page the user was on — its title and thumbnail
             * survived, so the tab switcher showed the old page over an
             * "about:blank" URL and selecting it could only show the
             * dashboard (Prince's device report, 29 Nov 2026). Chrome
             * parity: Home never destroys the current page; the home tab
             * is selected if one exists, otherwise created at the front.
             * Private tabs also use "about:blank" but are never the home
             * tab, so they are skipped.
             */
            fun selectOrCreateHomeTab() {
                val homeIndex = tabs.indexOfFirst { !it.isIncognito && it.url == "about:blank" }
                if (homeIndex >= 0) {
                    activeTabIndex = homeIndex
                } else {
                    tabs.add(0, TabItem(url = "about:blank", title = "Home"))
                    activeTabIndex = 0
                }
            }

            fun discardPendingTabUndoForMode(mode: BrowserMode) {
                val pendingUndoMode = lastClosedTab?.mode ?: return
                if (pendingUndoMode !in RecentlyClosedTabs.historyScopeModesFor(mode)) return
                lastClosedTab = null
                cancelPendingTabUndoSnackbar()
            }

            /**
             * Single close-tab path used by the top tab strip AND the visual
             * switcher: remembers the tab for "Recent tabs" (never private
             * ones), drops its thumbnail, and keeps one blank tab minimum.
             * Premium UI v2: also offers UNDO via a bottom snackbar.
             */
            fun closeTabAt(idx: Int) {
                if (idx !in tabs.indices) return
                val closed = tabs[idx]
                approvedExtensionOptionsBasesByTab.remove(closed.id)
                RecentlyClosedTabs.push(
                    title = closed.title,
                    url = closed.url,
                    isIncognito = closed.isIncognito,
                    mode = activeMode,
                    engine = closed.engine
                )
                TabThumbnailStore.remove(closed.id)
                // Drop the closed tab from live registries so cleanup doesn't
                // iterate stale, detached views or sessions.
                closed.browserSession?.let { session ->
                    liveBrowserSessions.remove(session)
                    try { session.detachFromParent() } catch (_: Exception) { }
                    try { session.destroy() } catch (_: Exception) { }
                }
                closed.takePendingGeckoSession()?.let { pending ->
                    runCatching { pending.close() }
                }
                closed.webView?.let { liveWebViews.remove(it) }
                // Remember for UNDO (not for private tabs — privacy first).
                val undoInfo: ClosedTabUndo? =
                    if (closed.isIncognito) null
                    else ClosedTabUndo(
                        closed.title, closed.url, idx.coerceAtMost(tabs.size - 1), closed.engine, activeMode
                    )
                if (tabs.size > 1) {
                    tabs.removeAt(idx)
                    activeTabIndex = activeTabIndexAfterClose(activeTabIndex, idx, tabs.size)
                } else {
                    tabs[0] = TabItem(url = homeUrl(), title = "New Tab")
                    activeTabIndex = 0
                }
                // Forgetful Browsing: if the closed tab was the last one
                // showing its site (non-incognito), the site's cookies and
                // web storage are wiped — unless the user undoes the close.
                val closedHost = ForgetfulBrowsing.hostOf(closed.url)
                val forgetCandidate = !closed.isIncognito &&
                    ForgetfulBrowsing.shouldForget(
                        liveForgetfulBrowsing,
                        liveForgetfulExceptions,
                        closedHost,
                        tabs.map { ForgetfulBrowsing.hostOf(it.url) }
                    )
                // Premium UI v2: "Tab closed" snackbar with UNDO (4s).
                if (undoInfo != null) {
                    cancelPendingTabUndoSnackbar()
                    lastClosedTab = undoInfo
                    tabUndoSnackbarJob = scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = "Tab closed",
                            actionLabel = "UNDO",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            lastClosedTab?.let { closedTab ->
                                val restored = TabItem(
                                    url = closedTab.url,
                                    title = closedTab.title.ifBlank { "New Tab" },
                                    // Same one-engine rule as the Recent
                                    // tabs reopen: UNDO never resurrects a
                                    // WebView tab.
                                    initialEngine = migrateRestoredRegularTabEngine(closedTab.engine, activeMode)
                                )
                                val insertAt = closedTab.index.coerceIn(0, tabs.size)
                                tabs.add(insertAt, restored)
                                activeTabIndex = insertAt
                                RecentlyClosedTabs.removeForMode(closedTab.url, closedTab.mode)
                            }
                            lastClosedTab = null
                        } else if (
                            lastClosedTab == undoInfo &&
                            activeMode == undoInfo.mode &&
                            forgetCandidate &&
                            closedHost != null
                        ) {
                            // Snackbar dismissed / timed out without UNDO:
                            // the site is truly gone — forget it now.
                            lastClosedTab = null
                            ForgetfulBrowsing.forgetHost(closedHost)
                        }
                    }
                }
            }

            var isIncognitoMode by remember { mutableStateOf(false) }
            // Persistent session restore state; startup waits until the saved tabs are applied.
            var sessionStartupReady by remember { mutableStateOf(false) }
            // Gated by the flags-loading effect below: the session saver and
            // the restore check must not read liveFlags.clearOnExit before
            // DataStore has delivered the real value (LaunchedEffect order
            // is not a reliable signal).
            var flagsLoaded by remember { mutableStateOf(false) }

            // LRU tab unloading (memory): with more than 10 tabs open,
            // destroy the oldest background (non-active, non-incognito)
            // browser sessions. Tab entries retain URL/title/engine and reload
            // through their selected provider. Incognito tabs are never unloaded.
            LaunchedEffect(tabs.size, activeTabIndex) {
                if (tabs.size > 10) {
                    val excess = tabs.size - 10
                    tabs.indices
                        .filter {
                            it != activeTabIndex && !tabs[it].isIncognito &&
                                tabs[it].browserSession != null
                        }
                        .take(excess)
                        .forEach { idx ->
                            val tab = tabs.getOrNull(idx) ?: return@forEach
                            val session = tab.browserSession ?: return@forEach
                            try {
                                session.detachFromParent()
                                tab.webView?.let { liveWebViews.remove(it) }
                                liveBrowserSessions.remove(session)
                                session.destroy()
                            } catch (_: Exception) { }
                            tab.attachBrowserSession(null)
                            // The tab's page was already open; when its
                            // session is recreated on selection, that first
                            // load is a re-display, not a fresh navigation.
                            tab.firstLoadIsRestore = true
                        }
                }
            }

            // Restore the current profile's saved tabs quietly on each launch.
            // An explicit external URL is opened as a new active tab, so it does
            // not discard the tabs the user left open.
            // The session saver waits for this decision so it cannot overwrite
            // a snapshot with the initial New Tab before it is restored.
            LaunchedEffect(Unit) {
                snapshotFlow { flagsLoaded }.first { it }
                val bootMode = V9Engine.bootMode
                SessionRestore.consumeModeSwitchRestore(this@MainActivity, bootMode)
                val (saved, savedActive) = SessionRestore.loadSession(this@MainActivity, bootMode)
                // Read the restore preference straight from the store here:
                // this effect must not race the settings-state snapshot load.
                val restoreEnabled = try {
                    dataStore.data.first()[AppSettings.RESTORE_TABS_ON_STARTUP] != false
                } catch (_: Exception) {
                    true
                }
                when (
                    sessionRestoreStartupAction(
                        savedTabCount = saved.size,
                        clearOnExit = liveFlags.clearOnExit,
                        restoreEnabled = restoreEnabled
                    )
                ) {
                    SessionRestoreStartupAction.AUTOMATIC_RESTORE -> {
                        tabs.clear()
                        tabs.addAll(saved.map {
                            TabItem(
                                url = it.url,
                                title = it.title,
                                initialEngine = it.engine,
                                initialGeckoSessionState = it.geckoSessionState,
                                initialFirstLoadIsRestore = true
                            )
                        })
                        // Default landing is the previously active restored
                        // tab; the two explicit cases below override it.
                        activeTabIndex = savedActive.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                        if (shouldPrependHomeTab(startViewUrl)) {
                            // Prepend this mode's home tab so the dashboard
                            // is always present as the first tab, but keep
                            // the previously active restored tab selected:
                            // a returning user lands back on the page they
                            // left, like Chrome (Prince's device report,
                            // 29 Nov 2026 — selecting the home tab at every
                            // launch read as "my page is gone" after a
                            // minimise/relaunch). A home tab can never be
                            // part of a saved snapshot (SessionRestore only
                            // persists http/https URLs), so without this
                            // prepend the restored list would have no home
                            // tab at all. See SessionRestoreStartupPolicy.
                            // The home tab is "about:blank" on purpose (the
                            // same target the bottom-nav Home button uses):
                            // homeUrl() can be a custom http(s) page, which
                            // would render as a web page instead of the
                            // dashboard and would be persisted into the
                            // next session snapshot.
                            tabs.add(0, TabItem(url = "about:blank", title = "Home"))
                            activeTabIndex = (savedActive + 1).coerceIn(0, tabs.lastIndex)
                        } else {
                            // The policy returns false only for an explicit
                            // external VIEW link, so startViewUrl is
                            // non-null here: the link lands in front, with
                            // the restored tabs behind it.
                            val linkUrl = requireNotNull(startViewUrl)
                            val startTitle = hostOfUrl(linkUrl).ifBlank { "Opening link" }
                            tabs.add(TabItem(url = linkUrl, title = startTitle))
                            activeTabIndex = tabs.lastIndex
                        }
                        sessionStartupReady = true
                    }
                    SessionRestoreStartupAction.NONE -> sessionStartupReady = true
                }
            }

            // Keeps the session snapshot fresh: debounced write of the
            // open restorable tabs (non-incognito, http/https only) into this
            // boot mode's profile store. With "clear data on exit" on, no
            // snapshot is kept at all (privacy first).
            // The in-memory mirror (liveRestoreTabs) is updated synchronously
            // on every tab change — only the DataStore write is debounced —
            // so v9SwitchMode() always persists a fresh snapshot.
            LaunchedEffect(Unit) {
                // Wait for experimental flags: reading liveFlags.clearOnExit
                // before DataStore loads would use the default (false).
                snapshotFlow { flagsLoaded }.first { it }
                snapshotFlow { sessionStartupReady }.first { it }
                snapshotFlow {
                    tabs.map {
                        RestorableTabState(
                            it.url, it.title, it.isIncognito, it.engine, it.geckoSessionState
                        )
                    } to activeTabIndex
                }
                    .collect { (tabStates, activeIdx) ->
                        val (snapshot, active) = buildRestorableSnapshot(tabStates, activeIdx)
                        // Biometric lock bookkeeping: does an incognito tab exist right now?
                        liveHasIncognitoTabs = tabStates.any { it.isIncognito }
                        delay(1000) // trailing-edge debounce: rapid edits collapse into one write
                        if (modeSwitchInProgress) return@collect
                        val bootMode = V9Engine.bootMode
                        if (liveFlags.clearOnExit) {
                            SessionRestore.clearSession(this@MainActivity, bootMode)
                            liveRestoreTabs = emptyList()
                            liveRestoreActiveIndex = 0
                        } else {
                            SessionRestore.saveSession(this@MainActivity, bootMode, snapshot, active)
                        }
                    }
            }
            // Privacy totals (Advanced Safety, 1.9.3): declared BEFORE
            // the persister below — the LaunchedEffect reads them, and
            // Kotlin does not allow a use above its declaration in the
            // same scope.
            var trackersBlockedTotal by remember { mutableStateOf(0L) }
            var trackersBlockedToday by remember { mutableStateOf(0L) }
            var trackersBlockedDay by remember { mutableStateOf("") }
            // Persists the privacy totals (debounced, same pattern as the
            // session saver above).
            LaunchedEffect(Unit) {
                snapshotFlow {
                    Triple(trackersBlockedTotal, trackersBlockedToday, trackersBlockedDay)
                }.collect { (total, today, day) ->
                    delay(1000)
                    if (day.isNotBlank()) {
                        dataStore.edit { prefs ->
                            prefs[AppSettings.TRACKERS_BLOCKED_TOTAL] = total
                            prefs[AppSettings.TRACKERS_BLOCKED_TODAY] = today
                            prefs[AppSettings.TRACKERS_BLOCKED_DAY] = day
                        }
                    }
                }
            }
            var adBlockerEnabled by remember { mutableStateOf(true) }
            // Protection settings (Settings → Protection / Privacy & Safety).
            // Persisted via AppSettings; applied to the Gecko runtime through
            // ProtectionRuntime and to WebView tabs via the live mirrors.
            var protectionLevel by remember { mutableStateOf("standard") }
            var fingerprintingProtection by remember { mutableStateOf(true) }
            var blockThirdPartyCookies by remember { mutableStateOf(false) }
            var safeBrowsingEnabled by remember { mutableStateOf(true) }
            var clearOnExitEnabled by remember { mutableStateOf(false) }
            // Settings → Links: open links in other apps (ask/open/never).
            var openLinksMode by remember {
                mutableStateOf(com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode.ASK)
            }
            // Live: changing Settings → Links applies without a restart.
            LaunchedEffect(Unit) {
                dataStore.data.collect { prefs ->
                    openLinksMode = com.click.browser.engine.BrowserSettingsPolicy
                        .normalizeOpenLinksMode(prefs[AppSettings.OPEN_LINKS_MODE])
                }
            }
            // Advanced Safety (1.9.3): Secure DNS choice (applied to the
            // Gecko engine through SecureDnsRuntime) and the persisted
            // privacy totals shown on the Advanced Security screen.
            var secureDnsProvider by remember {
                mutableStateOf(com.click.browser.engine.SecureDnsProviders.OFF)
            }
            var secureDnsCustomUri by remember { mutableStateOf("") }
            // Page transition animation: bumped on every main-frame navigation
            // start; drives a subtle fade+slide over the WebView (never blocks
            // loading, purely visual). Disabled via the Settings toggle.
            var pageTransitionTick by remember { mutableStateOf(0) }
            val filterListReadiness by com.click.browser.engine.FilterListManager.readinessFlow.collectAsState()
            // V9 Shield DNS-only service running state (for the home shield card).
            val shieldActive by com.click.browser.engine.V9VpnController.isRunning.collectAsState()
            var forceNightModeWebsites by remember { mutableStateOf(false) }
            // HTTPS mode: "off" | "standard" | "strict" (Brave-hardening).
            var httpsMode by remember { mutableStateOf("standard") }
            var httpsStrictExceptions by remember { mutableStateOf(emptyList<String>()) }
            var javaScriptEnabledGlobal by remember { mutableStateOf(true) }
            var dataSaverEnabled by remember { mutableStateOf(false) }
            // Advance Mode 5s intro animation on engine boot (default ON).
            var advanceIntroEnabled by remember { mutableStateOf(true) }
            // Sharp View: full-density WebView rendering (default ON).
            var sharpViewEnabled by remember { mutableStateOf(true) }
            // Chrome-parity Site settings globals (AppSettings-persisted below).
            // Global "Desktop site" default (Site settings → Desktop site).
            var desktopSiteDefaultEnabled by remember { mutableStateOf(false) }
            // On-device site data (DOM storage) master switch; default ON.
            var onDeviceSiteDataEnabled by remember { mutableStateOf(true) }
            // Automatically remove saved site permissions (30 days); default OFF.
            var autoRemovePermissionsEnabled by remember { mutableStateOf(false) }
            // Brave-inspired privacy quick wins (DataStore-persisted below).
            var stripTrackingParams by remember { mutableStateOf(true) }
            var forgetfulBrowsing by remember { mutableStateOf(false) }
            var forgetfulExceptions by remember { mutableStateOf(setOf<String>()) }
            // Accessibility settings (Settings → Browser → Accessibility).
            var forceZoomEnabled by remember { mutableStateOf(false) }
            var readerModeEnabled by remember { mutableStateOf(false) }
            var reducedMotionEnabled by remember { mutableStateOf(false) }

            // Website location explainer sheet (per-site permission; see Site settings → Location).
            var showLocationSettings by remember { mutableStateOf(false) }

            // Common overlays
            var showBookmarks by remember { mutableStateOf(false) }
            var showHistory by remember { mutableStateOf(false) }
            var showDownloads by remember { mutableStateOf(false) }
            var showQrScanner by remember { mutableStateOf(false) }
            // Address-bar search-engine picker (Prince, 13 Nov): tapping
            // the current engine's badge opens the full engine list.
            var showSearchEnginePicker by remember { mutableStateOf(false) }
            var showAddCustomEngine by remember { mutableStateOf(false) }
            var customEngineNameInput by remember { mutableStateOf("") }
            var customEngineTemplateInput by remember { mutableStateOf("") }
            var customEngineError by remember { mutableStateOf<String?>(null) }
            val openDownloadsRequested by pendingOpenDownloads.collectAsState()
            LaunchedEffect(openDownloadsRequested) {
                if (openDownloadsRequested) {
                    showDownloads = true
                    pendingOpenDownloads.value = false
                }
            }
            val openDownloadRecordRequested by pendingOpenDownloadRecord.collectAsState()
            var downloadsOpenWithRecordId by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(openDownloadRecordRequested) {
                if (openDownloadRecordRequested != null) {
                    downloadsOpenWithRecordId = openDownloadRecordRequested
                    pendingOpenDownloadRecord.value = null
                }
            }
            var showPlaylist by remember { mutableStateOf(false) }
            var showStreamPlayer by remember { mutableStateOf(false) }
            // One-shot URL from the long-press menu ("Add to Playlist").
            var playlistSeedUrl by remember { mutableStateOf<String?>(null) }
            // Generic "background audio for web pages" setting (default off).
            var backgroundAudioEnabled by remember { mutableStateOf(false) }
            // In-app Home feed (default ON since the UC-style homepage,
            // 2026-11-28) is separate from background news alerts.
            // Initial value must match HomeNewsFeedPolicy (Kilo SUGGESTION
            // on PR #269): until prefs load, the feed is shown, not hidden.
            var homeNewsFeedEnabled by remember { mutableStateOf(true) }
            // Tabs settings (Settings → Tabs): switcher layout + startup restore.
            var tabSwitcherLayout by remember { mutableStateOf("grid") }
            var restoreTabsOnStartup by remember { mutableStateOf(true) }
            fun setHomeNewsFeedEnabled(enabled: Boolean) {
                homeNewsFeedEnabled = enabled
                scope.launch {
                    dataStore.edit { prefs ->
                        prefs[AppSettings.HOME_NEWS_FEED_ENABLED] = enabled
                    }
                }
            }
            fun setTabSwitcherLayout(layout: String) {
                tabSwitcherLayout = layout
                scope.launch {
                    dataStore.edit { prefs ->
                        prefs[AppSettings.TAB_SWITCHER_LAYOUT] = layout
                    }
                }
            }
            fun setRestoreTabsOnStartup(enabled: Boolean) {
                restoreTabsOnStartup = enabled
                scope.launch {
                    dataStore.edit { prefs ->
                        prefs[AppSettings.RESTORE_TABS_ON_STARTUP] = enabled
                    }
                }
            }
            // Background news notifications: opt-in (default OFF). When the
            // user enables them we schedule the battery-friendly WorkManager
            // check; disabling cancels it.
            var newsNotificationsEnabled by remember { mutableStateOf(false) }
            var newsTopics by remember { mutableStateOf(NewsNotifications.DEFAULT_TOPICS) }
            /**
             * Persists the opt-in and schedules the periodic news check.
             * Shared by the permission-grant callback and the pre-granted path.
             */
            fun enableNewsNotifications() {
                newsNotificationsEnabled = true
                scope.launch {
                    dataStore.edit { prefs ->
                        prefs[AppSettings.NEWS_NOTIFICATIONS_ENABLED] = true
                    }
                    NewsNotificationScheduler.schedule(this@MainActivity)
                }
                Toast.makeText(
                    this@MainActivity,
                    "News alerts on — you'll be notified about fresh stories",
                    Toast.LENGTH_SHORT
                ).show()
            }
            // Android 13+ runtime grant for POST_NOTIFICATIONS, requested only
            // when the user opts in to news alerts (never at startup).
            // QR scanner camera permission (1.8.9 C6).
            val cameraPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    showQrScanner = true
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "QR scanning needs camera permission — allow it in App info → Permissions.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            val newsPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    enableNewsNotifications()
                } else {
                    // Honest: without the grant there are no alerts — the
                    // toggle stays off and nothing is scheduled.
                    Toast.makeText(
                        this@MainActivity,
                        "Notifications need permission — allow them in App info → Notifications to get news alerts.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            fun syncV9ShieldFlag(expectedOn: Boolean) {
                scope.launch {
                    val confirmedRunning =
                        com.click.browser.engine.V9VpnController.awaitRunningState(expectedOn)
                    if (confirmedRunning == null) {
                        Toast.makeText(
                            this@MainActivity,
                            "DNS protection status not confirmed yet. Check V9 Shield again shortly.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    dataStore.edit {
                        it[com.click.browser.engine.AppSettings.V9_VPN_ENABLED] = confirmedRunning
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (expectedOn) "V9 Shield on · DNS-only protection"
                        else "V9 Shield off · DNS-only protection",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            // VPN permission launcher: VpnService.prepare() returns an intent
            // when permission is not yet granted. On RESULT_OK, start VPN.
            // Kilo fix: verify the service actually started before setting the
            // V9_VPN_ENABLED flag — start() is async (Intent to service), so
            // the flag must reflect the true running state, not the request.
            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == android.app.Activity.RESULT_OK) {
                    val started = com.click.browser.engine.V9VpnController.start(this@MainActivity)
                    if (!started) {
                        Toast.makeText(
                            this@MainActivity,
                            "Click VPN is active. Disconnect it before enabling V9 Shield.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        syncV9ShieldFlag(expectedOn = true)
                    }
                } else {
                    Toast.makeText(this@MainActivity, "DNS protection permission denied", Toast.LENGTH_SHORT).show()
                }
            }
            // Toggles the V9 Shield DNS-only service from the home card.
            // Kilo fix: verify actual service state before updating the flag.
            fun toggleDnsShield() {
                val isOn = com.click.browser.engine.V9VpnController.isRunning.value
                if (isOn) {
                    com.click.browser.engine.V9VpnController.stop(this@MainActivity)
                    syncV9ShieldFlag(expectedOn = false)
                } else {
                    if (com.click.browser.engine.V9VpnController.isBlockedByClickVpn()) {
                        Toast.makeText(
                            this@MainActivity,
                            "Click VPN is active. Disconnect it before enabling V9 Shield.",
                            Toast.LENGTH_LONG
                        ).show()
                        return
                    }
                    val intent = com.click.browser.engine.V9VpnController.prepareIntent(this@MainActivity)
                    if (intent == null) {
                        if (!com.click.browser.engine.V9VpnController.start(this@MainActivity)) {
                            Toast.makeText(
                                this@MainActivity,
                                "Click VPN is active. Disconnect it before enabling V9 Shield.",
                                Toast.LENGTH_LONG
                            ).show()
                            return
                        }
                        syncV9ShieldFlag(expectedOn = true)
                    } else {
                        vpnPermissionLauncher.launch(intent)
                    }
                }
            }
            /**
             * Settings toggle handler: enabling on Android 13+ goes through
             * the runtime permission first (the toggle only flips once the
             * grant lands); disabling cancels the scheduled work.
             */
            fun setNewsNotificationsEnabled(wantOn: Boolean) {
                if (wantOn == newsNotificationsEnabled) return
                if (!wantOn) {
                    newsNotificationsEnabled = false
                    scope.launch {
                        dataStore.edit { prefs ->
                            prefs[AppSettings.NEWS_NOTIFICATIONS_ENABLED] = false
                        }
                        NewsNotificationScheduler.cancel(this@MainActivity)
                    }
                    return
                }
                val needsGrant = android.os.Build.VERSION.SDK_INT >=
                    android.os.Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                if (needsGrant) {
                    newsPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    enableNewsNotifications()
                }
            }
            // News notification deep link: open the tapped article's URL in a
            // new tab (cold start via onCreate, warm via onNewIntent).
            val pendingNewsUrl = notificationOpenUrl.value
            LaunchedEffect(pendingNewsUrl) {
                if (pendingNewsUrl != null) {
                    notificationOpenUrl.value = null
                    tabs.add(TabItem(url = pendingNewsUrl, title = "New Tab"))
                    activeTabIndex = tabs.size - 1
                }
            }
            var showSettings by remember { mutableStateOf(false) }
            var showClickDiagnostics by remember { mutableStateOf(false) }
            var showFindInPageDialog by remember { mutableStateOf(false) }
            var findQuery by remember { mutableStateOf("") }
            // Active-match position for the find dialog ("3 of 12"): fed by
            // GeckoView FinderResult or WebView's find listener.
            var findMatchCurrent by remember { mutableStateOf(0) }
            var findMatchTotal by remember { mutableStateOf(0) }
            // True while a find for the current query is still in flight;
            // the dialog shows a pending label instead of stale/zero counts.
            var findSearchPending by remember { mutableStateOf(false) }
            // Bumped on every query change and on dismiss, so a late engine
            // callback belonging to an older search is dropped instead of
            // resurrecting counts for matches that no longer exist.
            var findGeneration by remember { mutableStateOf(0) }

            // Tool modal sheets
            var showMusicDetails by remember { mutableStateOf(false) }
            var showVideoDetails by remember { mutableStateOf(false) }
            var showPdfDetails by remember { mutableStateOf(false) }
            var showImageDetails by remember { mutableStateOf(false) }
            var showQuickTogglesDialog by remember { mutableStateOf(false) }
            var showPostInstallGeckoSwitchConfirmation by remember { mutableStateOf(false) }
            var pendingGeckoSwitchTabId by remember { mutableStateOf<String?>(null) }
            var pendingInstalledExtensionName by remember { mutableStateOf<String?>(null) }
            var showInstalledAddonsPanel by remember { mutableStateOf(false) }
            var showSiteInfoPanel by remember { mutableStateOf(false) }
            var installedAddonPanelItems by remember { mutableStateOf<List<InstalledAddonPanelItem>>(emptyList()) }
            var installedAddonPanelLoading by remember { mutableStateOf(false) }
            var installedAddonPanelLoaded by remember { mutableStateOf(false) }
            var installedAddonPanelError by remember { mutableStateOf<String?>(null) }
            var installedAddonPanelWarning by remember { mutableStateOf<String?>(null) }
            var installedAddonPanelPreinstalledRetries by remember { mutableStateOf(0) }
            var installedAddonPanelRequestId by remember { mutableIntStateOf(0) }
            LaunchedEffect(geckoTabPopupState.value) {
                if (geckoTabPopupState.value != null) showInstalledAddonsPanel = false
            }
            fun loadInstalledAddonPanelItems() {
                val requestId = ++installedAddonPanelRequestId
                installedAddonPanelLoading = true
                installedAddonPanelError = null
                try {
                    ExtensionBrowserRuntime.get(applicationContext).webExtensionController.list().accept(
                        { extensions ->
                            val itemResult = safeBuildInstalledAddonPanelItems {
                                extensions.orEmpty()
                                    .filter { extension -> canExposeExtensionActions(extension) }
                                    .map { extension ->
                                        val metadata = extension.metaData
                                        val safeOptionsUrl = ExtensionInstallPolicy.safeExtensionOptionsPageUrl(
                                            metadata.baseUrl,
                                            metadata.optionsPageUrl
                                        )
                                        InstalledAddonPanelItem(
                                            id = extension.id,
                                            name = metadata.name?.takeIf(String::isNotBlank)
                                                ?: PreinstalledExtensions.entry(extension.id)?.displayName
                                                ?: "Unnamed add-on",
                                            version = metadata.version.takeIf(String::isNotBlank) ?: "Unknown",
                                            enabled = metadata.enabled,
                                            policyBlockers = effectivePolicyBlockers(extension),
                                            description = metadata.description?.takeIf(String::isNotBlank),
                                            optionsPageUrl = safeOptionsUrl,
                                            optionsPageBaseUrl = metadata.baseUrl.takeIf { safeOptionsUrl != null },
                                            hasDeclaredOptionsPage = !metadata.optionsPageUrl.isNullOrBlank(),
                                            builtIn = extension.isBuiltIn,
                                            iconAssetPath = PreinstalledExtensions.entry(extension.id)?.iconAssetPath
                                        )
                                    }
                                    .sortedWith(
                                        compareBy<InstalledAddonPanelItem> { !it.builtIn }
                                            .thenBy { it.name.lowercase(Locale.ROOT) }
                                    )
                            }
                            itemResult.fold(
                                onSuccess = { items ->
                                    // Click's bundled add-ons must always be in
                                    // this list. If one is missing, its built-in
                                    // install failed silently on this device —
                                    // retry the install once and reload instead
                                    // of presenting an incomplete grid as the
                                    // truth; if it is still missing, the panel
                                    // says so (warning) instead of hiding it.
                                    val missingPreinstalled = PreinstalledExtensions.entries
                                        .filter { entry -> items.none { it.id == entry.id } }
                                    if (missingPreinstalled.isNotEmpty() &&
                                        installedAddonPanelPreinstalledRetries < 2
                                    ) {
                                        // This callback runs on a GeckoView
                                        // background thread — write Compose
                                        // state on the UI thread like every
                                        // other branch of this function (Kilo
                                        // suggestion on PR #276). Capture the
                                        // retry number synchronously here: the
                                        // ensureInstalled callback below reads
                                        // it, and a runOnUiThread increment
                                        // posted first could still be queued
                                        // when that callback fires, so the
                                        // callback would read a stale count
                                        // (Kilo warning on PR #280).
                                        val retryNumber = installedAddonPanelPreinstalledRetries + 1
                                        runOnUiThread {
                                            installedAddonPanelPreinstalledRetries = retryNumber
                                        }
                                        PreinstalledExtensions.ensureInstalled(applicationContext) {
                                            if (requestId == installedAddonPanelRequestId) {
                                                // On a fresh profile Gecko can
                                                // lag registering a just-installed
                                                // built-in, so the last retry
                                                // gives it a beat before the
                                                // re-list (Prince's device
                                                // report, 30 Nov 2026: all three
                                                // built-ins missing after the
                                                // old single instant retry).
                                                if (retryNumber >= 2) {
                                                    android.os.Handler(android.os.Looper.getMainLooper())
                                                        .postDelayed({
                                                            if (requestId == installedAddonPanelRequestId) {
                                                                loadInstalledAddonPanelItems()
                                                            }
                                                        }, 1500)
                                                } else {
                                                    loadInstalledAddonPanelItems()
                                                }
                                            }
                                        }
                                    } else {
                                        runOnUiThread {
                                            if (requestId == installedAddonPanelRequestId) {
                                                installedAddonPanelItems = items
                                                installedAddonPanelLoaded = true
                                                installedAddonPanelLoading = false
                                                installedAddonPanelError = null
                                                installedAddonPanelWarning =
                                                    if (missingPreinstalled.isEmpty()) null
                                                    else buildString {
                                                        append("Click's built-in add-ons (${missingPreinstalled.joinToString { it.displayName }}) couldn't be loaded. Tap refresh to try again.")
                                                        // GeckoView's actual failure, so a
                                                        // device screenshot carries the real
                                                        // cause instead of a generic warning.
                                                        missingPreinstalled.firstNotNullOfOrNull { entry ->
                                                            PreinstalledExtensions.lastInstallError(entry.id)
                                                                ?.let { entry to it }
                                                        }?.let { (entry, error) ->
                                                            append("\n${entry.displayName}: $error")
                                                        }
                                                    }
                                            }
                                        }
                                    }
                                },
                                onFailure = {
                                    runOnUiThread {
                                        if (requestId == installedAddonPanelRequestId) {
                                            installedAddonPanelLoading = false
                                            installedAddonPanelError = "Couldn't load installed add-ons. Please try again."
                                        }
                                    }
                                }
                            )
                        },
                        { error ->
                            runOnUiThread {
                                if (requestId == installedAddonPanelRequestId) {
                                    installedAddonPanelLoading = false
                                    installedAddonPanelError = "Couldn't load installed add-ons: ${error?.message ?: "GeckoView error"}"
                                }
                            }
                        }
                    )
                } catch (error: Exception) {
                    installedAddonPanelLoading = false
                    installedAddonPanelError = "Couldn't load installed add-ons: ${error.message ?: "GeckoView error"}"
                }
            }
            fun refreshInstalledAddonPanel() {
                installedAddonPanelLoading = true
                installedAddonPanelError = null
                installedAddonPanelWarning = null
                installedAddonPanelPreinstalledRetries = 0
                // The pre-installed extensions must be in the runtime before
                // the list is read, or a first-ever panel open could miss them.
                PreinstalledExtensions.ensureInstalled(applicationContext) {
                    loadInstalledAddonPanelItems()
                }
            }
            val extensionStoreLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == android.app.Activity.RESULT_OK) {
                    val data = result.data ?: return@rememberLauncherForActivityResult
                    val originTabId = data.getStringExtra(ExtensionBrowserActivity.EXTRA_RETURN_TAB_ID)
                    val installedIds = data.getStringArrayListExtra(
                        ExtensionBrowserActivity.EXTRA_INSTALLED_EXTENSION_IDS
                    ).orEmpty()
                    val selectedTab = tabs.getOrNull(activeTabIndex) ?: return@rememberLauncherForActivityResult
                    val currentUrl = (selectedTab.browserSession as? WebViewBrowserTabSession)?.webView?.url
                        ?.takeIf { it.isNotBlank() } ?: selectedTab.url
                    val shouldOfferSwitch = shouldOfferPostInstallGeckoSwitch(
                            originTabIsStillSelected = originTabId != null && selectedTab.id == originTabId,
                            hasEnabledInstalledExtension = installedIds.isNotEmpty(),
                            engine = selectedTab.engine,
                            isPrivate = selectedTab.isIncognito,
                            url = currentUrl
                        )
                    if (shouldOfferSwitch) {
                        pendingGeckoSwitchTabId = selectedTab.id
                        pendingInstalledExtensionName = data.getStringExtra(
                            ExtensionBrowserActivity.EXTRA_INSTALLED_EXTENSION_NAME
                        )
                        showPostInstallGeckoSwitchConfirmation = true
                    } else if (installedIds.isNotEmpty() && originTabId == selectedTab.id && !selectedTab.isIncognito) {
                        refreshInstalledAddonPanel()
                        showInstalledAddonsPanel = true
                    }
                }
            }
            var showPrivacyPolicy by remember { mutableStateOf(false) }
            var showAboutApp by remember { mutableStateOf(false) }
            var showLicenses by remember { mutableStateOf(false) }

            // AI chat + privacy guards
            var showAiChat by remember { mutableStateOf(false) }
            var pendingAiSelectedText by remember { mutableStateOf<PendingAiSelectedTextOffer?>(null) }
            var pendingSelectedTextTranslation by remember {
                mutableStateOf<PendingSelectedTextTranslation?>(null)
            }
            var showPrivacyGuards by remember { mutableStateOf(false) }
            // click:// internal pages (chrome://-style). Holds the page key or null.
            var showClickPage by remember { mutableStateOf<String?>(null) }
            // Games: full-screen player for a bundled offline mini-game (game id or null).
            var showGamePlayer by remember { mutableStateOf<String?>(null) }
            // Experimental flags (click://flags) — UI mirror of liveFlags.
            var flagsUi by remember { mutableStateOf(ExperimentalFlags()) }
            // Confirm-exit dialog (flag).
            var showExitConfirm by remember { mutableStateOf(false) }
            // V9 Shield and Power Mode intro animation states.
            var showV9Shield by remember { mutableStateOf(false) }
            // Click VPN screen (full IP tunnel via sing-box).
            var showVpn by remember { mutableStateOf(false) }
            // Help & Feedback screen.
            var showHelp by remember { mutableStateOf(false) }
            // Plain remember + consuming the extra: an Activity recreation
            // (rotation, process death) must not replay the intro, and
            // rememberSaveable would persist the initial true across it.
            var showHackIntro by remember {
                mutableStateOf(
                    intent.getBooleanExtra(V9Engine.EXTRA_HACK_INTRO, false)
                        .also { intent.removeExtra(V9Engine.EXTRA_HACK_INTRO) }
                )
            }
            // Advance Mode signature moment: full-screen 5s teal intro
            // after an Advance engine boot. Tap to skip.
            var showAdvanceIntro by remember {
                mutableStateOf(
                    intent.getBooleanExtra(V9Engine.EXTRA_ADVANCE_INTRO, false)
                        .also { intent.removeExtra(V9Engine.EXTRA_ADVANCE_INTRO) }
                )
            }
            // "About Advance Mode" specifications sheet.
            var showAdvanceSpecs by remember { mutableStateOf(false) }
            // First entry into Advance mode: show the specs sheet once
            // (after the intro overlay closes, if it is showing), so the
            // user learns what is special about Advance mode. The intro
            // overlay is full-screen, so the sheet waits for it.
            LaunchedEffect(activeMode, showAdvanceIntro, onboardingReady, showOnboarding) {
                if (onboardingReady && !showOnboarding && activeMode == BrowserMode.ADVANCED && !showAdvanceIntro) {
                    val seen = try {
                        dataStore.data.first()[AppSettings.ADVANCE_SPECS_SEEN] == true
                    } catch (_: Exception) { true }
                    if (!seen) {
                        try {
                            dataStore.edit { prefs ->
                                prefs[AppSettings.ADVANCE_SPECS_SEEN] = true
                            }
                        } catch (_: Exception) { }
                        showAdvanceSpecs = true
                    }
                }
            }
            // Password manager: save-offer dialog state.
            var showPasswordSaveDialog by remember { mutableStateOf(false) }
            var pendingPasswordSave by remember {
                mutableStateOf<PendingPasswordSaveOffer?>(null)
            }
            var pendingGeckoPasswordSave by remember {
                mutableStateOf<PendingGeckoPasswordSaveOffer?>(null)
            }
            // Password manager: saved-logins management screen.
            var showPasswordManager by remember { mutableStateOf(false) }
            val passwordManagerAuthenticated by passwordManagerAuthenticatedFlow.collectAsState(initial = false)
            fun requestPasswordManagerAccess(onAuthenticated: () -> Unit = {}) {
                val authAvailable = com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)
                if (!authAvailable) {
                    val reason = com.click.browser.engine.PrivateTabLock.unavailableReason(this@MainActivity)
                    Toast.makeText(
                        this@MainActivity,
                        "Set up a device lock to access saved passwords. $reason",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                val started = promptPasswordAction(
                    title = "Unlock saved passwords",
                    subtitle = "Authenticate to view or use logins stored in Click"
                ) {
                    val canOpen = com.click.browser.engine.PasswordAccessPolicy.canOpenVault(
                        deviceAuthenticationAvailable =
                            com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity),
                        deviceAuthenticated = true
                    )
                    if (canOpen) {
                        passwordManagerAuthenticatedFlow.value = true
                        showPasswordManager = true
                        onAuthenticated()
                    } else {
                        passwordManagerAuthenticatedFlow.value = false
                    }
                }
                if (!started) {
                    Toast.makeText(
                        this@MainActivity,
                        "Authentication could not be started. Try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            // Cookie manager: per-site cookie viewer.
            var showCookieManager by remember { mutableStateOf(false) }
            // Userscripts manager (B1): install / toggle / delete .user.js scripts.
            var showUserscripts by remember { mutableStateOf(false) }
            // All-sites settings list (Settings -> Site settings).
            var showSiteSettingsList by remember { mutableStateOf(false) }
            var siteSettingsReturnToAdvancedSecurity by remember { mutableStateOf(false) }
            // Settings suite: tab groups, accessibility, language, downloads, reports.
            var showTabGroups by remember { mutableStateOf(false) }
            var showAccessibility by remember { mutableStateOf(false) }
            var showLanguage by remember { mutableStateOf(false) }
            var showDownloadSettings by remember { mutableStateOf(false) }
            var showReports by remember { mutableStateOf(false) }
            // Privacy & Security suite (Google Sign-In, passwords, Safety Check, autofill, cards).
            var showPrivacySecurity by remember { mutableStateOf(false) }
            var showAdvancedSecurity by remember { mutableStateOf(false) }
            // Brave-style Settings sections (Nov 2026): Protection and
            // Privacy & Safety are dedicated screens opened from Settings.
            var showProtectionSettings by remember { mutableStateOf(false) }
            var showPrivacySafety by remember { mutableStateOf(false) }
            var showPaymentMethods by remember { mutableStateOf(false) }
            var showAddresses by remember { mutableStateOf(false) }
            // Per-site settings sheet (opened from the lock icon in the address bar).
            var showSiteSettings by remember { mutableStateOf(false) }
            val pendingWebViewMicrophoneRequestIds = remember {
                java.util.WeakHashMap<android.webkit.PermissionRequest, String>()
            }
            val pendingWebViewCameraRequestIds = remember {
                java.util.WeakHashMap<android.webkit.PermissionRequest, String>()
            }
            val pendingWebViewMediaRequestIds = remember {
                java.util.WeakHashMap<android.webkit.PermissionRequest, String>()
            }
            var showClearSiteDataConfirm by remember { mutableStateOf(false) }
            var clearSiteDataInProgress by remember { mutableStateOf(false) }
            var browserSessionGeneration by remember { mutableStateOf(0) }
            // Mode-switch confirmation: pending target mode, null = no dialog.
            // Mode changes require a process restart (WebView data dir is pinned
            // at boot), so the user must confirm before switching.
            var pendingModeSwitch by remember { mutableStateOf<BrowserMode?>(null) }
            // Built-in engines (Safe Browsing / Translate / PDF)
            var showTranslateSheet by remember { mutableStateOf(false) }
            var pdfOfferUrl by remember { mutableStateOf<String?>(null) }
            // Direct media file offer (Gecko tabs): a tapped .mp3/.mp4 link
            // used to land on Gecko's inline player with no way to save the
            // file the site offered. The navigation is held and this sheet
            // offers Download / Open instead.
            var directMediaOffer by remember {
                mutableStateOf<com.click.browser.engine.DirectMediaOffer?>(null)
            }
            // The one media URL the user chose "Open" for — loads normally
            // this once instead of offering again.
            var directMediaBypassUrl by remember { mutableStateOf<String?>(null) }
            // .onion navigation held for the Tor-route sheet (1.8.9 B10).
            var onionOfferUrl by remember { mutableStateOf<String?>(null) }
            // External app handoff prompt (1.8.6): non-null while the
            // "Open in <app>?" confirmation is on screen.
            var externalAppPrompt by remember {
                mutableStateOf<PendingExternalAppPrompt?>(null)
            }

            /**
             * External app handoff (1.8.6, see [ExternalSchemePolicy]): a
             * page navigated to a destination that is not a web page — a
             * custom app scheme or an intent:// URI, e.g. TikTok's
             * "continue in app" sign-in step. Builds the Android intent,
             * checks an installed app can take it, and either launches it
             * (user tapped the link), asks first (the page navigated on
             * its own, and only when [allowPrompt] — never a surprise
             * dialog over another tab), or reports the web fallback the
             * link itself named. A website can never hand Click's own
             * screens to itself this way: a destination that resolves
             * into Click's own package is refused.
             */
            fun handleExternalAppHandoff(
                rawUrl: String,
                hasUserGesture: Boolean,
                allowPrompt: Boolean
            ): ExternalHandoffResult {
                val intent = runCatching {
                    if (ExternalSchemePolicy.isIntentUri(rawUrl)) {
                        Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(rawUrl))
                    }
                }.getOrNull() ?: return ExternalHandoffResult.NotHandled
                val resolved = runCatching {
                    packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrNull()
                // Package visibility (targetSdk 36): resolveActivity returns
                // null for an installed app that is not visible to Click
                // (the manifest <queries> declares almost nothing), so a
                // null resolve must NOT by itself kill the handoff — the
                // launch below is attempted anyway and an
                // ActivityNotFoundException there falls back exactly as
                // before. The own-package refusal is preserved for both a
                // resolved target and an explicitly addressed one.
                val explicitTargetPackage = intent.component?.packageName ?: intent.getPackage()
                if (resolved?.activityInfo?.packageName == packageName ||
                    explicitTargetPackage == packageName
                ) {
                    val fallback = ExternalSchemePolicy.fallbackUrlOf(rawUrl)
                    return if (fallback != null) {
                        ExternalHandoffResult.LoadFallback(fallback)
                    } else {
                        ExternalHandoffResult.NotHandled
                    }
                }
                val targetPackage = resolved?.activityInfo?.packageName ?: explicitTargetPackage
                val appLabel = targetPackage?.let { pkg ->
                    runCatching {
                        packageManager.getApplicationLabel(
                            packageManager.getApplicationInfo(pkg, 0)
                        ).toString()
                    }.getOrDefault(pkg)
                } ?: "another app"
                // Settings → Links mode overrides the gesture default:
                // NEVER blocks the handoff (web fallback still loads),
                // OPEN launches at once, ASK keeps the gesture rule.
                val linkLaunch = com.click.browser.engine.BrowserSettingsPolicy
                    .linkLaunch(openLinksMode, hasUserGesture)
                if (linkLaunch ==
                    com.click.browser.engine.BrowserSettingsPolicy.LinkLaunch.BLOCK
                ) {
                    return ExternalSchemePolicy.fallbackUrlOf(rawUrl)
                        ?.let { ExternalHandoffResult.LoadFallback(it) }
                        ?: ExternalHandoffResult.NotHandled
                }
                return when (
                    if (linkLaunch ==
                        com.click.browser.engine.BrowserSettingsPolicy.LinkLaunch.LAUNCH_NOW
                    ) {
                        ExternalLaunchDecision.LAUNCH_NOW
                    } else {
                        ExternalLaunchDecision.ASK_FIRST
                    }
                ) {
                    ExternalLaunchDecision.LAUNCH_NOW -> {
                        val launched = runCatching { startActivity(intent) }.isSuccess
                        if (launched) {
                            ExternalHandoffResult.Handled
                        } else {
                            ExternalSchemePolicy.fallbackUrlOf(rawUrl)
                                ?.let { ExternalHandoffResult.LoadFallback(it) }
                                ?: ExternalHandoffResult.NotHandled
                        }
                    }
                    ExternalLaunchDecision.ASK_FIRST -> {
                        if (!allowPrompt) return ExternalHandoffResult.NotHandled
                        externalAppPrompt = PendingExternalAppPrompt(appLabel, intent)
                        ExternalHandoffResult.Handled
                    }
                }
            }
            var viewingPdfFile by remember { mutableStateOf<java.io.File?>(null) }
            var pdfDownloading by remember { mutableStateOf(false) }
            val safeBrowsingHit by com.click.browser.engine.SafeBrowsingManager.pendingHit
                .collectAsState(initial = null)
            // Tamper detection (decompile guard): release builds verify the
            // signing certificate on start; mismatch disables AI chat.
            var tamperBlocked by remember { mutableStateOf(false) }
            var showTamperDialog by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                tamperBlocked = !TamperCheck.isReleaseSignatureValid(this@MainActivity)
                if (tamperBlocked) showTamperDialog = true
            }
            fun selectedTextPageUrl(tab: TabItem): String = when (tab.engine) {
                BrowserTabEngine.WEBVIEW -> tab.webView?.url?.takeIf { it.isNotBlank() } ?: tab.url
                BrowserTabEngine.GECKOVIEW -> tab.url
            }
            fun activeSelectedTextSource(
                sourceTabId: String,
                sourceEngine: BrowserTabEngine,
                sourcePageUrl: String
            ): TabItem? {
                val activeTab = tabs.getOrNull(activeTabIndex) ?: return null
                if (activeTab.id != sourceTabId || activeTab.engine != sourceEngine || activeTab.isIncognito ||
                    selectedTextPageUrl(activeTab) != sourcePageUrl ||
                    !(sourcePageUrl.startsWith("http://", ignoreCase = true) ||
                        sourcePageUrl.startsWith("https://", ignoreCase = true))
                ) return null
                return activeTab
            }
            fun openSelectedTextForAi(
                selection: AiSelectedTextPolicy.PreparedSelection,
                sourceTabId: String,
                sourcePageUrl: String
            ) {
                if (tamperBlocked) {
                    showTamperDialog = true
                    return
                }
                val sourceTab = activeSelectedTextSource(
                    sourceTabId = sourceTabId,
                    sourceEngine = selection.sourceEngine,
                    sourcePageUrl = sourcePageUrl
                ) ?: return
                val verifiedSelection = AiSelectedTextPolicy.prepareSelection(
                    rawText = selection.text,
                    engine = sourceTab.engine,
                    isPrivateTab = sourceTab.isIncognito
                ) ?: return
                pendingAiSelectedText = PendingAiSelectedTextOffer(
                    selectionId = java.util.UUID.randomUUID().toString(),
                    tabId = sourceTabId,
                    pageUrl = sourcePageUrl,
                    selection = verifiedSelection.copy(
                        wasTruncated = selection.wasTruncated || verifiedSelection.wasTruncated
                    )
                )
                showAiChat = true
            }
            fun openSelectedTextForTranslation(
                selection: AiSelectedTextPolicy.PreparedSelection,
                sourceTabId: String,
                sourcePageUrl: String
            ) {
                val sourceTab = activeSelectedTextSource(
                    sourceTabId = sourceTabId,
                    sourceEngine = selection.sourceEngine,
                    sourcePageUrl = sourcePageUrl
                ) ?: return
                if (!AiSelectedTextPolicy.canOfferSelection(
                        engine = sourceTab.engine,
                        isPrivateTab = sourceTab.isIncognito
                    )
                ) return
                val verifiedSelection = AiSelectedTextPolicy.prepareSelection(
                    rawText = selection.text,
                    engine = sourceTab.engine,
                    isPrivateTab = sourceTab.isIncognito
                ) ?: return
                pendingSelectedTextTranslation = PendingSelectedTextTranslation(
                    selectionId = java.util.UUID.randomUUID().toString(),
                    tabId = sourceTabId,
                    pageUrl = sourcePageUrl,
                    selection = verifiedSelection.copy(
                        wasTruncated = selection.wasTruncated || verifiedSelection.wasTruncated
                    )
                )
                showTranslateSheet = true
            }
            LaunchedEffect(
                pendingAiSelectedText?.selectionId,
                currentTab.id,
                currentTab.url,
                currentTab.engine,
                currentTab.isIncognito
            ) {
                val pending = pendingAiSelectedText ?: return@LaunchedEffect
                val stillEligible = AiSelectedTextPolicy.canOfferSelection(
                    engine = currentTab.engine,
                    isPrivateTab = currentTab.isIncognito
                )
                if (pending.tabId != currentTab.id || pending.selection.sourceEngine != currentTab.engine ||
                    pending.pageUrl != selectedTextPageUrl(currentTab) || !stillEligible
                ) {
                    pendingAiSelectedText = null
                    showAiChat = false
                }
            }
            LaunchedEffect(
                pendingSelectedTextTranslation?.selectionId,
                currentTab.id,
                selectedTextPageUrl(currentTab),
                currentTab.engine,
                currentTab.isIncognito
            ) {
                val pending = pendingSelectedTextTranslation ?: return@LaunchedEffect
                val stillEligible = activeSelectedTextSource(
                    sourceTabId = pending.tabId,
                    sourceEngine = pending.selection.sourceEngine,
                    sourcePageUrl = pending.pageUrl
                ) != null && AiSelectedTextPolicy.canOfferSelection(
                    engine = currentTab.engine,
                    isPrivateTab = currentTab.isIncognito
                )
                if (!stillEligible) {
                    pendingSelectedTextTranslation = null
                    showTranslateSheet = false
                }
            }
            var aiApiKey by remember { mutableStateOf("") }
            var aiProvider by remember { mutableStateOf("groq") }
            var aiModel by remember { mutableStateOf("") }
            // DNT + GPC privacy signals (opt-in, default off).
            var dntEnabled by remember { mutableStateOf(false) }
            var gpcEnabled by remember { mutableStateOf(false) }
            // History recording + remote search suggestions (Privacy & Safety, default ON).
            var historyRecordingEnabled by remember { mutableStateOf(true) }
            var remoteSuggestionsEnabled by remember { mutableStateOf(true) }
            // Block WebRTC (opt-in, default off — see AppSettings.WEBRTC_BLOCKED).
            var webrtcBlocked by remember { mutableStateOf(false) }
            var secureDnsEnabled by remember { mutableStateOf(false) }
            // Biometric private-tab lock + text scaling (accessibility).
            var biometricLockEnabled by remember { mutableStateOf(false) }
            var appLockEnabled by remember { mutableStateOf(false) }
            var hasStrongBiometric by remember { mutableStateOf(false) }
            var globalTextScale by remember { mutableStateOf(com.click.browser.engine.TextScaleStore.DEFAULT) }
            var hostTextScales by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
            var showTextScaleSheet by remember { mutableStateOf(false) }
            var sheetScale by remember { mutableStateOf(com.click.browser.engine.TextScaleStore.DEFAULT) }
            val privateLocked by privateLockedFlow.collectAsState()
            val appLocked by appLockedFlow.collectAsState()
            var webrtcTestRunning by remember { mutableStateOf(false) }
            var webrtcResult by remember { mutableStateOf<WebRtcTestResult?>(null) }
            var webrtcRunId by remember { mutableStateOf<String?>(null) }


            // Dev tools states
            var deviceEmulatorMode by remember { mutableStateOf("Mobile") } // Mobile, Tablet, Desktop
            var pageLoadTime by remember { mutableStateOf(0L) }
            var lastPageStart by remember { mutableStateOf(0L) }
            var showDebugOverlay by remember { mutableStateOf(true) }
            // DevTools log state lives at Activity level (devToolsLogs etc.)
            // so WebView callbacks and this UI can never diverge. Local
            // aliases keep the existing code below unchanged.
            val logs = devToolsLogs
            val networkRequests = devToolsNetwork
            var devToolsDomSnapshot by remember { mutableStateOf<DevToolsDomSnapshot?>(null) }
            var devToolsSelectedNodePath by remember { mutableStateOf<List<Int>?>(null) }
            var devToolsSelectedStyles by remember { mutableStateOf<DevToolsComputedStyles?>(null) }
            var devToolsRenderedDomMarkup by remember { mutableStateOf<String?>(null) }
            var devToolsRenderedDomLoading by remember { mutableStateOf(false) }
            val sourcesList = devToolsSources

            // Power-mode desktop layout controls. The system WebView User-Agent
            // is used in every profile; desktop layout does not impersonate a device.
            var forceDesktopMode by remember { mutableStateOf(false) }
            // Long-press context menu (links + images on web pages).
            // Set from the WebView's OnLongClickListener via requestFocusNodeHref.
            var longPressLinkUrl by remember { mutableStateOf<String?>(null) }
            var longPressImageUrl by remember { mutableStateOf<String?>(null) }
            var showLongPressMenu by remember { mutableStateOf(false) }

            // DevTools panel tab (0=Elements, 1=Console, 2=Network, 3=Sources, 4=Device)
            var devToolsTab by remember { mutableStateOf(0) }
            var devToolsOpenRequestedTabId by remember { mutableStateOf<String?>(null) }
            var devToolsConsoleMessagesConsent by remember { mutableStateOf(false) }
            // True while the open DevTools panel targets a Gecko tab and
            // is served by the bridge extension (B2) instead of a WebView.
            var devToolsTargetIsGecko by remember { mutableStateOf(false) }
            // DevTools bottom sheet visibility — the panel is a dismissible sheet
            // so the website stays visible (never a fixed top overlay).
            var showDevToolsSheet by remember { mutableStateOf(false) }
            // Live viewport/device facts for the DevTools Device tab.
            var devToolsDeviceInfo by remember { mutableStateOf<DeviceInfo?>(null) }

            LaunchedEffect(
                showDevToolsSheet,
                activeMode,
                activeTabIndex,
                currentTab.id,
                currentTab.engine,
                currentTab.browserSession,
                currentTab.webView,
                currentTab.url,
                currentTab.hasCommittedContent,
                devToolsTab
            ) {
                devToolsRenderedDomMarkup = null
                devToolsRenderedDomLoading = false
            }

            // Full-view / immersive browsing: MANUAL fullscreen toggle only.
            // (Prince: no auto-hide on scroll — user control via the drawer toggle.)
            var immersiveMode by remember { mutableStateOf(false) }
            var videoFullscreenActive by remember { mutableStateOf(false) }
            LaunchedEffect(currentTab.id) {
                if (videoFullscreenActive) runCatching { exitFullscreenVideo?.invoke() }
                videoFullscreenActive = false
                exitFullscreenVideo = null
            }

            // These page tools are backed by android.webkit.WebView. Quick Toggles
            // remains open on GeckoView and disables only the WebView-only actions.
            LaunchedEffect(
                currentTab.engine,
                showCookieManager,
                showTextScaleSheet,
                showDevToolsSheet,
                activeMode,
                currentTab.url
            ) {
                if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                    val unavailable = when {
                        showCookieManager -> { showCookieManager = false; "Cookie manager" }
                        showTextScaleSheet -> { showTextScaleSheet = false; "Page text zoom" }
                        else -> null
                    }
                    unavailable?.let {
                        Toast.makeText(
                            this@MainActivity,
                            "$it is not yet connected to GeckoView; WebView data/settings were not used.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            // Keep pull-to-refresh progress scoped to the tab that initiated it.
            var refreshingTabIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            // Per-site layout preference (true or false override, persisted per host).
            val desktopOverrides by repository.desktopOverridesFlow.collectAsState(initial = emptyMap())
            // Per-site settings overrides (persisted per host, per engine mode).
            val siteSettings by repository.siteSettingsFlow.collectAsState(initial = emptyMap())
            val websiteMicrophonePermissions by repository.websiteMicrophonePermissionsFlow
                .collectAsState(initial = emptyMap())
            val latestWebsiteMicrophonePermissions = rememberUpdatedState(websiteMicrophonePermissions)
            val websiteCameraPermissions by repository.websiteCameraPermissionsFlow
                .collectAsState(initial = emptyMap())
            val latestWebsiteCameraPermissions = rememberUpdatedState(websiteCameraPermissions)
            val websiteLocationPermissions by repository.websiteLocationPermissionsFlow
                .collectAsState(initial = emptyMap())
            val latestWebsiteLocationPermissions = rememberUpdatedState(websiteLocationPermissions)
            val websiteCameraDefault by repository.websiteCameraDefaultFlow
                .collectAsState(initial = WebsitePermissionGlobalDefault.ASK)
            val latestWebsiteCameraDefault = rememberUpdatedState(websiteCameraDefault)
            val websiteMicrophoneDefault by repository.websiteMicrophoneDefaultFlow
                .collectAsState(initial = WebsitePermissionGlobalDefault.ASK)
            val latestWebsiteMicrophoneDefault = rememberUpdatedState(websiteMicrophoneDefault)
            val websiteLocationDefault by repository.websiteLocationDefaultFlow
                .collectAsState(initial = WebsitePermissionGlobalDefault.ASK)
            val latestWebsiteLocationDefault = rememberUpdatedState(websiteLocationDefault)

            // Website device permissions (microphone / camera / combined
            // media / location) live in WebsiteDevicePermissionHandler: the
            // flows used to be local functions here, and the generated
            // method for this lambda passed the JVM 64 KB limit.
            val permissionHandler = remember {
                WebsiteDevicePermissionHandler(
                    repository = repository,
                    scope = scope,
                    tabs = tabs,
                    isPermissionGranted = { permission ->
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            permission
                        ) == PackageManager.PERMISSION_GRANTED
                    },
                    openAppSettings = {
                        runCatching {
                            this@MainActivity.startActivity(
                                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = android.net.Uri.fromParts("package", packageName, null)
                                }
                            )
                        }.onFailure {
                            Toast.makeText(
                                this@MainActivity,
                                "Open Click's app settings in Android to enable microphone access.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    isAutoRemoveEnabled = {
                        dataStore.data.first()[AppSettings.AUTO_REMOVE_PERMISSIONS] == true
                    },
                    latestMicrophonePermissions = latestWebsiteMicrophonePermissions,
                    latestCameraPermissions = latestWebsiteCameraPermissions,
                    latestLocationPermissions = latestWebsiteLocationPermissions,
                    latestMicrophoneDefault = latestWebsiteMicrophoneDefault,
                    latestCameraDefault = latestWebsiteCameraDefault,
                    latestLocationDefault = latestWebsiteLocationDefault
                )
            }
            val websiteMicrophoneAndroidPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> permissionHandler.onMicrophonePermissionResult(granted) }
            val websiteCameraAndroidPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> permissionHandler.onCameraPermissionResult(granted) }
            val websiteMediaAndroidPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results -> permissionHandler.onMediaPermissionResult(results) }
            val websiteLocationAndroidPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> permissionHandler.onLocationPermissionResult(granted) }
            permissionHandler.launchMicrophonePermission = {
                websiteMicrophoneAndroidPermissionLauncher.launch(
                    android.Manifest.permission.RECORD_AUDIO
                )
            }
            permissionHandler.launchCameraPermission = {
                websiteCameraAndroidPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            }
            permissionHandler.launchMediaPermissions = {
                websiteMediaAndroidPermissionLauncher.launch(
                    arrayOf(
                        android.Manifest.permission.CAMERA,
                        android.Manifest.permission.RECORD_AUDIO
                    )
                )
            }
            permissionHandler.launchLocationPermission = {
                websiteLocationAndroidPermissionLauncher.launch(
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                )
            }

            LaunchedEffect(
                tabs.map { it.id },
                permissionHandler.microphoneConsent?.requestId,
                permissionHandler.pendingMicrophoneAndroidResult?.requestId,
                permissionHandler.microphoneRecovery?.tabId,
                permissionHandler.cameraConsent?.requestId,
                permissionHandler.pendingCameraAndroidResult?.requestId,
                permissionHandler.cameraRecovery?.tabId,
                permissionHandler.mediaConsent?.requestId,
                permissionHandler.pendingMediaAndroidResult?.requestId,
                permissionHandler.locationConsent?.requestId,
                permissionHandler.pendingLocationAndroidResult?.requestId,
                permissionHandler.locationRecovery?.tabId
            ) {
                permissionHandler.clearStaleRequests(tabs)
            }

            // "Automatically remove permissions" sweep lives in the
            // device-permission handler (see WebsiteDevicePermissionHandler).
            LaunchedEffect(Unit) {
                permissionHandler.runAutoRemoveSweep()
            }

            val adBlockStatus = com.click.browser.engine.AdBlockStatusPolicy.forPage(
                engine = currentTab.engine,
                globalEnabled = adBlockerEnabled,
                siteOverride = siteSettings.forHost(hostOfUrl(currentTab.url))?.adBlock,
                readiness = filterListReadiness
            )

            /**
             * Premium UI v2: wires the 32 bottom-left FAB menu features to the
             * existing screens/actions. Reuses current handlers — no feature is
             * reimplemented. Closes the FAB panel first.
             */
            /** Loaded-page state is engine-agnostic; actual DevTools capture stays WebView-only. */
            fun currentTabHasLoadedWebPage(): Boolean =
                DevToolsAvailabilityPolicy.hasLoadedInspectablePage(
                    hasCommittedContent = currentTab.hasCommittedContent,
                    isPageLoading = currentTab.isPageLoading,
                    pageUrl = currentTab.url
                )

            fun currentTabCanRequestDevTools(): Boolean =
                currentTabHasLoadedWebPage()

            // ---- DevTools on Gecko tabs (B2, bridge-served) ----------------

            fun currentGeckoDevToolsSession(): org.mozilla.geckoview.GeckoSession? =
                (currentTab.browserSession as? GeckoBrowserTabSession)?.session

            /** Gecko counterpart of canInspectDevToolsPage: same discipline
             *  (panel open, Developer mode, right panel tab, loaded
             *  inspectable page), keyed on the tab instead of a WebView. */
            fun canInspectGeckoDevToolsPage(expectedTab: Int): Boolean =
                showDevToolsSheet && devToolsTargetIsGecko &&
                    DevToolsAvailabilityPolicy.canCaptureGecko(activeMode, currentTab.engine) &&
                    devToolsTab == expectedTab && currentTabHasLoadedWebPage()

            /** Opens the DevTools sheet on the current Gecko tab, served
             *  by the bridge extension. Mirrors the WebView open path's
             *  state reset; never switches engines or modes. */
            fun openGeckoDevToolsPanel() {
                val session = currentGeckoDevToolsSession()
                if (session == null) {
                    Toast.makeText(
                        this@MainActivity,
                        "The page view is still starting. Wait a moment, then reopen DevTools.",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                invalidateDevToolsSession()
                devToolsConsoleMessagesConsent = false
                devToolsCaptureEnabled = false
                devToolsConsoleCaptureEnabled = false
                devToolsTargetWebView = null
                devToolsLogs.clear()
                devToolsNetwork.clear()
                devToolsSources.clear()
                devToolsDomSnapshot = null
                devToolsSelectedNodePath = null
                devToolsSelectedStyles = null
                devToolsDeviceInfo = null
                devToolsTab = 0
                devToolsTargetIsGecko = true
                devToolsTargetGeckoSession = session
                com.click.browser.engine.DevToolsBridge.consoleListener = { entrySession, entry ->
                    if (entrySession === devToolsTargetGeckoSession) {
                        addDevToolsGeckoLog(entry, entrySession, devToolsConsoleCaptureGeneration)
                    }
                }
                showDevToolsSheet = true
            }

            /** True while a bridge callback still belongs to the panel's
             *  current Gecko target (same tab, same URL, same panel tab,
             *  same session generation). */
            fun isCurrentGeckoDevToolsResult(
                capturedGeneration: Long,
                capturedTabId: String,
                capturedUrl: String,
                expectedTab: Int
            ): Boolean = capturedGeneration == devToolsSessionGeneration &&
                showDevToolsSheet && devToolsTargetIsGecko &&
                currentTab.id == capturedTabId && currentTab.url == capturedUrl &&
                devToolsTab == expectedTab

            fun refreshGeckoDevToolsPageSnapshot() {
                val session = currentGeckoDevToolsSession()
                if (!canInspectGeckoDevToolsPage(expectedTab = 0) || session == null) {
                    devToolsDomSnapshot = null
                    devToolsSelectedNodePath = null
                    devToolsSelectedStyles = null
                    return
                }
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                com.click.browser.engine.DevToolsBridge.evaluate(
                    session, DevToolsInspectionPolicy.domSnapshotScript
                ) { result ->
                    if (isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 0)) {
                        val snapshot = DevToolsInspectionPolicy.parseDomSnapshot(result)
                        devToolsDomSnapshot = snapshot
                        val selectedPath = devToolsSelectedNodePath
                        fun containsPath(node: DevToolsDomNode?): Boolean = node != null &&
                            (node.path == selectedPath || node.children.any { containsPath(it) })
                        if (selectedPath != null && !containsPath(snapshot.root)) {
                            devToolsSelectedNodePath = null
                            devToolsSelectedStyles = null
                        }
                    }
                }
            }

            fun refreshGeckoDevToolsSources() {
                val session = currentGeckoDevToolsSession()
                if (!canInspectGeckoDevToolsPage(expectedTab = 3) || session == null) {
                    devToolsSources.clear()
                    return
                }
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                com.click.browser.engine.DevToolsBridge.evaluate(
                    session, DevToolsInspectionPolicy.sourceReferencesScript
                ) { result ->
                    if (isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 3)) {
                        val sources = DevToolsInspectionPolicy.parseSourceReferences(result)
                        devToolsSources.clear()
                        devToolsSources.addAll(sources)
                    }
                }
            }

            fun inspectGeckoDevToolsRenderedDom() {
                val session = currentGeckoDevToolsSession()
                if (!canInspectGeckoDevToolsPage(expectedTab = 3) || session == null) {
                    devToolsRenderedDomMarkup = null
                    devToolsRenderedDomLoading = false
                    return
                }
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                devToolsRenderedDomLoading = true
                com.click.browser.engine.DevToolsBridge.evaluate(
                    session, DevToolsInspectionPolicy.renderedDomSourceScript
                ) { result ->
                    if (isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 3)) {
                        devToolsRenderedDomMarkup = DevToolsInspectionPolicy.parseRenderedDomSource(result)
                            ?: "Rendered DOM could not be read for this page."
                        devToolsRenderedDomLoading = false
                    }
                }
            }

            fun selectGeckoDevToolsNode(path: List<Int>) {
                val session = currentGeckoDevToolsSession()
                val script = DevToolsInspectionPolicy.buildComputedStylesScript(path)
                if (script == null || session == null ||
                    !canInspectGeckoDevToolsPage(expectedTab = 0)
                ) return
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                devToolsSelectedNodePath = path.toList()
                devToolsSelectedStyles = null
                com.click.browser.engine.DevToolsBridge.evaluate(session, script) { result ->
                    if (isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 0) &&
                        devToolsSelectedNodePath == path
                    ) {
                        devToolsSelectedStyles = DevToolsInspectionPolicy.parseComputedStyles(result)
                    }
                }
            }

            fun runGeckoDevToolsConsoleCommand(command: String, onResult: (String) -> Unit) {
                val session = currentGeckoDevToolsSession()
                val script = DevToolsInspectionPolicy.buildConsoleEvaluationScript(command)
                if (script == null) {
                    onResult("Enter a command first.")
                    return
                }
                if (session == null || !canInspectGeckoDevToolsPage(expectedTab = 1)) {
                    onResult("Console is no longer active for this page.")
                    return
                }
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                com.click.browser.engine.DevToolsBridge.evaluate(session, script) { result ->
                    if (isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 1)) {
                        onResult(DevToolsInspectionPolicy.parseConsoleResult(result))
                    }
                }
            }

            fun refreshGeckoDevToolsDeviceInfo() {
                val session = currentGeckoDevToolsSession()
                if (!canInspectGeckoDevToolsPage(expectedTab = 4) || session == null) {
                    devToolsDeviceInfo = null
                    return
                }
                val tabId = currentTab.id
                val pageUrl = currentTab.url
                val generation = devToolsSessionGeneration
                val script = """(function(){
                        try {
                            return JSON.stringify({
                                viewport: window.innerWidth + 'x' + window.innerHeight,
                                dpr: String(window.devicePixelRatio || '?'),
                                ua: navigator.userAgent || '',
                                screen: screen.width + 'x' + screen.height,
                                platform: navigator.platform || '',
                                lang: navigator.language || '',
                                touch: ('ontouchstart' in window) ? 'yes' : 'no',
                                cookies: navigator.cookieEnabled ? 'yes' : 'no'
                            });
                        } catch(e) { return '{}'; }
                    })()"""
                com.click.browser.engine.DevToolsBridge.evaluate(session, script) { result ->
                    if (!isCurrentGeckoDevToolsResult(generation, tabId, pageUrl, expectedTab = 4)) {
                        return@evaluate
                    }
                    devToolsDeviceInfo = if (result.orEmpty().length > 8_192) null else try {
                        val inner = if (result.isNullOrBlank() || result == "null") "{}"
                        else org.json.JSONArray("[$result]").optString(0, "{}")
                        val json = org.json.JSONObject(inner)
                        DeviceInfo(
                            viewport = json.optString("viewport"),
                            devicePixelRatio = json.optString("dpr"),
                            userAgent = json.optString("ua"),
                            screenSize = json.optString("screen"),
                            platform = json.optString("platform"),
                            language = json.optString("lang"),
                            touchSupport = json.optString("touch"),
                            cookiesEnabled = json.optString("cookies")
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            }

            fun requestDevToolsForCurrentTab() {
                if (activeMode != BrowserMode.DEVELOPER) {
                    Toast.makeText(this@MainActivity, "DevTools is only available in Developer mode.", Toast.LENGTH_LONG).show()
                    return
                }
                if (!currentTabCanRequestDevTools()) {
                    Toast.makeText(this@MainActivity, "Open an HTTP(S) page and wait for it to load before opening DevTools.", Toast.LENGTH_LONG).show()
                    return
                }
                if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                    // B2: Gecko tabs are inspected directly through the
                    // DevTools bridge — no WebView reload/switch anymore.
                    openGeckoDevToolsPanel()
                } else {
                    devToolsOpenRequestedTabId = currentTab.id
                }
            }

            fun handleFeature(id: FeatureId) {
                showFeatureMenu = false
                val capability = ModeCapabilityRegistry.availability(
                    feature = id,
                    mode = activeMode,
                    engine = currentTab.engine,
                    hasLoadedPage = currentTabHasLoadedWebPage()
                )
                if (!capability.visible) return
                if (!capability.enabled) {
                    Toast.makeText(
                        this@MainActivity,
                        capability.explanation ?: "This action is not available in the current mode.",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                when (id) {
                    FeatureId.HISTORY -> showHistory = true
                    FeatureId.SETTINGS -> showSettings = true
                    FeatureId.STORAGE, FeatureId.CLEAR_DATA -> showDeleteBrowsingConfirm = true
                    FeatureId.PASSWORDS -> {
                        requestPasswordManagerAccess {
                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Saved logins are available; page autofill/save capture is not wired to GeckoView yet.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    FeatureId.COOKIES -> showCookieManager = true
                    FeatureId.TOOLS -> showQuickTogglesDialog = true
                    FeatureId.DEVTOOLS -> requestDevToolsForCurrentTab()
                    FeatureId.DOWNLOADS -> showDownloads = true
                    FeatureId.BOOKMARKS -> showBookmarks = true
                    FeatureId.AI_CHAT -> {
                        // Same tamper gate as the drawer entry (Play-policy critical).
                        if (tamperBlocked) showTamperDialog = true else showAiChat = true
                    }
                    FeatureId.TRANSLATE -> {
                        val url = currentTab.url
                        if (url == "about:blank" || !url.startsWith("http")) {
                            Toast.makeText(this@MainActivity, "Open a page first to translate it.", Toast.LENGTH_SHORT).show()
                        } else {
                            // On-device ML Kit translation sheet (models download
                            // on demand — no Google Translate proxy tab anymore).
                            showTranslateSheet = true
                        }
                    }
                    FeatureId.DESKTOP -> {
                        val host = try { android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty() } catch (_: Exception) { "" }
                        scope.launch {
                            if (host.isEmpty() || currentTab.url == "about:blank") {
                                Toast.makeText(this@MainActivity, "Open a page first.", Toast.LENGTH_SHORT).show()
                            } else {
                                val isWideLayout = DesktopLayoutPolicy.enabledForHost(
                                    host, liveDesktopOverrides, activeMode,
                                    forceDesktopMode, effectiveDesktopDefault
                                )
                                persistDesktopOverride(host, !isWideLayout)
                                val nextWideLayout = DesktopLayoutPolicy.enabledForHost(
                                    host, liveDesktopOverrides, activeMode,
                                    forceDesktopMode, effectiveDesktopDefault
                                )
                                applyWideLayoutToTab(currentTab, nextWideLayout)
                                Toast.makeText(
                                    this@MainActivity,
                                    if (nextWideLayout) "Wide layout ON" else "Wide layout OFF",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                    FeatureId.NEW_TAB -> {
                        tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                        activeTabIndex = tabs.size - 1
                    }
                    FeatureId.PRIVATE_TAB -> {
                        tabs.add(TabItem(url = "about:blank", title = "Private Tab", isIncognito = true))
                        activeTabIndex = tabs.size - 1
                        Toast.makeText(this@MainActivity, "Private tab opened — history is not recorded.", Toast.LENGTH_SHORT).show()
                    }
                    FeatureId.TABS -> showTabsManager = true
                    FeatureId.RECENT_TABS -> showRecentTabs = true
                    FeatureId.SHARE -> {
                        val url = currentTab.url
                        if (url == "about:blank") {
                            Toast.makeText(this@MainActivity, "Nothing to share yet.", Toast.LENGTH_SHORT).show()
                        } else {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, currentTab.title)
                                putExtra(Intent.EXTRA_TEXT, "${currentTab.title}\n$url")
                            }
                            startActivity(Intent.createChooser(share, "Share page via"))
                        }
                    }
                    FeatureId.OPEN_IN_APP -> {
                        this@MainActivity.openPageInExternalApp(currentTab.url)
                    }
                    FeatureId.FIND_IN_PAGE -> {
                        findQuery = ""
                        showFindInPageDialog = true
                    }
                    FeatureId.ADBLOCK -> {
                        adBlockerEnabled = !adBlockerEnabled
                        Toast.makeText(
                            this@MainActivity,
                            if (adBlockerEnabled) "AdBlock ON" else "AdBlock OFF",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    // Reader mode is real: AccessibilityJs.READER_MODE_JS is
                    // injected on page load when liveReaderMode is true
                    // (see the WebViewClient). Toggle + persist + reload.
                    FeatureId.READER -> {
                        readerModeEnabled = !readerModeEnabled
                        scope.launch {
                            dataStore.edit { prefs ->
                                prefs[AppSettings.READER_MODE] = readerModeEnabled
                            }
                        }
                        currentTab.browserSession?.reload()
                        Toast.makeText(
                            this@MainActivity,
                            if (readerModeEnabled) "Reader mode ON" else "Reader mode OFF",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    // Real screenshot: capture the visible WebView into
                    // Pictures/ClickBrowser via MediaStore (no permission
                    // needed on API 29+).
                    FeatureId.SCREENSHOT -> {
                        val wv = currentTab.webView
                        if (wv == null || wv.width == 0 || wv.height == 0) {
                            Toast.makeText(this@MainActivity, "Nothing to capture yet.", Toast.LENGTH_SHORT).show()
                        } else {
                            try {
                                val bmp = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
                                wv.draw(android.graphics.Canvas(bmp))
                                val name = "Click_${System.currentTimeMillis()}.png"
                                val values = android.content.ContentValues().apply {
                                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ClickBrowser")
                                }
                                val uri = contentResolver.insert(
                                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                                )
                                if (uri != null) {
                                    contentResolver.openOutputStream(uri)?.use { out ->
                                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                                    }
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Screenshot saved to Pictures/ClickBrowser",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    Toast.makeText(this@MainActivity, "Could not save screenshot.", Toast.LENGTH_SHORT).show()
                                }
                                bmp.recycle()
                            } catch (_: Exception) {
                                Toast.makeText(this@MainActivity, "Screenshot failed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    FeatureId.SAVE_PDF -> {
                        val geckoSession = currentTab.browserSession as? GeckoBrowserTabSession
                        if (geckoSession != null) {
                            runCatching { geckoSession.session.printPageContent() }
                                .onFailure {
                                    Toast.makeText(this@MainActivity, "Gecko print could not start.", Toast.LENGTH_SHORT).show()
                                }
                        } else {
                            val printManager = getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
                            val adapter = currentTab.webView?.createPrintDocumentAdapter("Click Browser Print Job")
                            if (printManager != null && adapter != null) {
                                printManager.print("Click Browser Document", adapter, android.print.PrintAttributes.Builder().build())
                            } else {
                                Toast.makeText(this@MainActivity, "Printing not available.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    // Real Add to Home: pinned shortcut to the current page
                    // via ShortcutManagerCompat. The launcher asks the user
                    // to confirm; tapping the shortcut opens the URL here
                    // (ACTION_VIEW is handled in onNewIntent).
                    FeatureId.ADD_HOME -> {
                        val url = currentTab.url
                        if (url.isBlank() || url == "about:blank") {
                            Toast.makeText(this@MainActivity, "Open a page first.", Toast.LENGTH_SHORT).show()
                        } else if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(this@MainActivity)) {
                            Toast.makeText(this@MainActivity, "Home shortcuts not supported on this launcher.", Toast.LENGTH_SHORT).show()
                        } else {
                            try {
                                val shortcutIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                                    setPackage(packageName)
                                }
                                val shortcut = androidx.core.content.pm.ShortcutInfoCompat.Builder(
                                    this@MainActivity, "click_home_${url.hashCode()}"
                                )
                                    .setShortLabel(currentTab.title.take(20).ifBlank { url })
                                    .setLongLabel(currentTab.title.ifBlank { url })
                                    .setIcon(
                                        androidx.core.graphics.drawable.IconCompat.createWithResource(
                                            this@MainActivity, R.mipmap.ic_launcher
                                        )
                                    )
                                    .setIntent(shortcutIntent)
                                    .build()
                                androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(
                                    this@MainActivity, shortcut, null
                                )
                            } catch (_: Exception) {
                                Toast.makeText(this@MainActivity, "Could not add shortcut.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    FeatureId.SITE_INFO -> {
                        showSiteSettings = true
                    }
                    FeatureId.PRIVACY_GUARDS -> showPrivacyGuards = true
                    // V9: Shield screen (built-in VPN and DNS controls).
                    FeatureId.V9_SHIELD -> showV9Shield = true
                    FeatureId.HELP_FEEDBACK -> showHelp = true
                    FeatureId.FULLSCREEN -> immersiveMode = !immersiveMode
                    FeatureId.TEXT_SIZE -> {
                        // Open the text-size sheet: live slider + optional
                        // per-site persistence (accessibility).
                        sheetScale = com.click.browser.engine.TextScaleStore.clamp(
                            currentTab.webView?.settings?.textZoom ?: liveGlobalTextScale
                        )
                        showTextScaleSheet = true
                    }
                    FeatureId.ABOUT -> showAboutApp = true
                    FeatureId.FLAGS -> showClickPage = "flags"
                    FeatureId.VERSION -> showClickPage = "version"
                    FeatureId.GAMES -> showClickPage = "games"
                }
            }

            // Bookmarks (for the address-bar bookmark star)
            val bookmarks by repository.bookmarksFlow.collectAsState(initial = emptyList())

            // Keep the WebViewClient-safe live copies in sync with composable state
            LaunchedEffect(activeMode) {
                liveMode = activeMode
                currentProcessMode = activeMode
            }
            // DevTools bridge (B2): the bridge extension is enabled
            // exactly while Developer mode is active.
            LaunchedEffect(activeMode) {
                com.click.browser.engine.DevToolsBridge.sync(
                    this@MainActivity,
                    activeMode == BrowserMode.DEVELOPER
                )
            }
            LaunchedEffect(httpsMode) { liveHttpsMode = httpsMode }
            LaunchedEffect(httpsStrictExceptions) { liveHttpsStrictExceptions = httpsStrictExceptions.toSet() }
            LaunchedEffect(dntEnabled) { liveDntEnabled = dntEnabled }
            LaunchedEffect(gpcEnabled) { liveGpcEnabled = gpcEnabled }
            // WebRTC block: keep the WebViewClient-safe flag current and sync
            // the built-in GeckoView guard extension with the setting.
            LaunchedEffect(webrtcBlocked) {
                liveWebRtcBlocked = webrtcBlocked
                com.click.browser.engine.WebRtcGuard.sync(this@MainActivity, webrtcBlocked)
            }
            // Userscripts (B1): load the installed-script snapshot and
            // reconcile the built-in engine extension once per activity.
            LaunchedEffect(Unit) {
                com.click.browser.engine.UserscriptEngine.sync(this@MainActivity)
            }
            // Pre-installed extensions: the install pass is deliberately
            // NOT started here. It used to run at first composition and its
            // Gecko-side installs raced the first page's first composite,
            // stretching the black screen on cold starts (1.8.5 ANR fix).
            // It now runs once after the first successful page load (see
            // the onPageLoaded callback) — and immediately whenever the
            // user opens the extensions panel, which refreshes through
            // PreinstalledExtensions.ensureInstalled itself.
            LaunchedEffect(forceNightModeWebsites) { liveNightMode = forceNightModeWebsites }
            LaunchedEffect(dataSaverEnabled) { liveDataSaver = dataSaverEnabled }
            LaunchedEffect(advanceIntroEnabled) { liveAdvanceIntroEnabled = advanceIntroEnabled }
            // Privacy quick wins: keep WebViewClient-safe live copies in sync.
            LaunchedEffect(stripTrackingParams) { liveStripTrackingParams = stripTrackingParams }
            LaunchedEffect(forgetfulBrowsing) { liveForgetfulBrowsing = forgetfulBrowsing }
            LaunchedEffect(forgetfulExceptions) { liveForgetfulExceptions = forgetfulExceptions }
            // Accessibility: keep WebViewClient-safe live copies in sync.
            LaunchedEffect(forceZoomEnabled) { liveForceZoom = forceZoomEnabled }
            LaunchedEffect(readerModeEnabled) { liveReaderMode = readerModeEnabled }
            LaunchedEffect(reducedMotionEnabled) { liveReducedMotion = reducedMotionEnabled }
            LaunchedEffect(sharpViewEnabled) { liveSharpViewEnabled = sharpViewEnabled }
            LaunchedEffect(onDeviceSiteDataEnabled) { liveOnDeviceSiteDataEnabled = onDeviceSiteDataEnabled }
            LaunchedEffect(desktopSiteDefaultEnabled) { liveDesktopSiteDefault = desktopSiteDefaultEnabled }
            LaunchedEffect(desktopOverrides) { liveDesktopOverrides = desktopOverrides }
            LaunchedEffect(forceDesktopMode) { liveForceDesktopMode = forceDesktopMode }
            LaunchedEffect(adBlockerEnabled) { liveAdBlockerEnabled = adBlockerEnabled }
            LaunchedEffect(siteSettings) { liveSiteSettings = siteSettings }

            // Runs the real WebRTC leak test in the current tab.
            fun runWebrtcLeakTest() {
                val wv = currentTab.webView
                if (wv == null || currentTab.url.isBlank() || currentTab.url == "about:blank") {
                    Toast.makeText(
                        this@MainActivity,
                        "Open a website first, then run the test.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                val runId = java.util.UUID.randomUUID().toString()
                webrtcTestRunning = true
                webrtcResult = null
                webrtcRunId = runId
                WebRtcTestRunGate.begin(runId)
                wv.evaluateJavascript(PrivacyGuards.webRtcLeakTestScript(runId), null)
                scope.launch {
                    delay(9000)
                    if (webrtcRunId == runId) {
                        WebRtcTestRunGate.cancel(runId)
                        webrtcRunId = null
                        webrtcTestRunning = false
                        webrtcResult = WebRtcTestResult(WebRtcTestOutcome.TIMED_OUT)
                    }
                }
            }

            // Load AI + privacy + appearance settings after the application-level migration.
            LaunchedEffect(Unit) {
                dataStore.data.first().let { prefs ->
                    aiApiKey = prefs[AppSettings.AI_API_KEY].orEmpty()
                    aiProvider = prefs[AppSettings.AI_PROVIDER] ?: "groq"
                    aiModel = prefs[AppSettings.AI_MODEL].orEmpty()
                    val autoRotate = prefs[AppSettings.AUTO_ROTATE_THEMES] ?: false
                    val storedVariantId = prefs[AppSettings.LIGHT_THEME_VARIANT]
                    val launchVariant = ThemeController.variantForLaunch(
                        storedVariantId,
                        autoRotate && savedInstanceState == null
                    )
                    // Real theme mode: honor the stored choice (existing
                    // installs carry "light" from the old light-only era, so
                    // nobody's look changes until they pick Dark or Follow
                    // system themselves). Legacy per-mode dark flags are
                    // cleared once — the single app-wide choice replaces them.
                    val resolvedThemeMode = ThemeController.normalize(prefs[AppSettings.THEME_MODE])
                    val needsThemePreferenceWrite =
                        prefs[AppSettings.THEME_MODE] != resolvedThemeMode ||
                            prefs[AppSettings.APPEARANCE_MODE] != resolvedThemeMode ||
                            prefs[AppSettings.UI_DARK_MODE] != (resolvedThemeMode == ThemeController.MODE_DARK) ||
                            BrowserMode.values().any { prefs[AppSettings.darkModeKey(it)] == true } ||
                            storedVariantId != launchVariant.id ||
                            prefs[AppSettings.AUTO_ROTATE_THEMES] == null
                    if (needsThemePreferenceWrite) {
                        dataStore.edit { appearance ->
                            appearance[AppSettings.APPEARANCE_MODE] = resolvedThemeMode
                            appearance[AppSettings.THEME_MODE] = resolvedThemeMode
                            appearance[AppSettings.UI_DARK_MODE] =
                                resolvedThemeMode == ThemeController.MODE_DARK
                            appearance[AppSettings.LIGHT_THEME_VARIANT] = launchVariant.id
                            appearance[AppSettings.AUTO_ROTATE_THEMES] = autoRotate
                            BrowserMode.values().forEach { mode ->
                                appearance[AppSettings.darkModeKey(mode)] = false
                            }
                        }
                    }
                    themeMode = resolvedThemeMode
                    lightThemeVariant = launchVariant
                    autoRotateThemes = autoRotate
                    // HTTPS mode (default "standard" = historical HTTPS-Only upgrade behavior).
                    httpsMode = AppSettings.normalizeMode(prefs[AppSettings.HTTPS_MODE])
                    httpsStrictExceptions = AppSettings.parseHostList(prefs[AppSettings.HTTPS_STRICT_EXCEPTIONS])
                    dntEnabled = prefs[AppSettings.DNT_ENABLED] == true || prefs[ExperimentalFlags.K_DNT_HEADER] == true
                    gpcEnabled = prefs[AppSettings.GPC_ENABLED] == true
                    historyRecordingEnabled = prefs[AppSettings.HISTORY_RECORDING_ENABLED] != false
                    remoteSuggestionsEnabled = prefs[AppSettings.REMOTE_SUGGESTIONS_ENABLED] != false
                    webrtcBlocked = prefs[AppSettings.WEBRTC_BLOCKED] == true
                    secureDnsEnabled = prefs[AppSettings.SECURE_DNS_ENABLED] == true
                    backgroundAudioEnabled = prefs[AppSettings.BACKGROUND_AUDIO_ENABLED] == true
                    // Home feed: default ON (UC-style homepage), explicit off respected; separate from background notifications.
                    homeNewsFeedEnabled = com.click.browser.engine.HomeNewsFeedPolicy.isEnabled(
                        prefs[AppSettings.HOME_NEWS_FEED_ENABLED]
                    )
                    // Tabs settings: layout defaults to grid; restore defaults ON.
                    tabSwitcherLayout = prefs[AppSettings.TAB_SWITCHER_LAYOUT] ?: "grid"
                    restoreTabsOnStartup = prefs[AppSettings.RESTORE_TABS_ON_STARTUP] != false
                    // Background news notifications (opt-in, default OFF).
                    newsNotificationsEnabled = prefs[AppSettings.NEWS_NOTIFICATIONS_ENABLED] == true
                    newsTopics = prefs[AppSettings.NEWS_NOTIFICATION_TOPICS]
                        ?.takeIf { it.isNotEmpty() }
                        ?: NewsNotifications.DEFAULT_TOPICS
                    advanceIntroEnabled = prefs[AppSettings.ADVANCE_INTRO_ENABLED] ?: true
                    sharpViewEnabled = prefs[AppSettings.SHARP_VIEW_ENABLED] != false
                    // Chrome-parity Site settings globals.
                    desktopSiteDefaultEnabled = prefs[AppSettings.DESKTOP_SITE_DEFAULT] == true
                    onDeviceSiteDataEnabled = prefs[AppSettings.ON_DEVICE_SITE_DATA] != false
                    autoRemovePermissionsEnabled = prefs[AppSettings.AUTO_REMOVE_PERMISSIONS] == true
                    // Brave-inspired privacy quick wins.
                    stripTrackingParams = prefs[AppSettings.STRIP_TRACKING_PARAMS] ?: true
                    forgetfulBrowsing = prefs[AppSettings.FORGETFUL_BROWSING] == true
                    forgetfulExceptions = prefs[AppSettings.FORGETFUL_BROWSING_EXCEPTIONS] ?: emptySet()
                    // Protection + Privacy & Safety settings (Nov 2026):
                    // seed the states, the live mirrors and the Gecko
                    // runtime's content-blocking values from one snapshot.
                    protectionLevel = AppSettings.normalizeProtectionLevel(prefs[AppSettings.PROTECTION_LEVEL])
                    fingerprintingProtection = prefs[AppSettings.FINGERPRINTING_PROTECTION] != false
                    blockThirdPartyCookies = prefs[AppSettings.BLOCK_THIRD_PARTY_COOKIES] == true
                    safeBrowsingEnabled = prefs[AppSettings.SAFE_BROWSING_ENABLED] != false
                    clearOnExitEnabled = prefs[AppSettings.CLEAR_ON_EXIT] == true
                    // openLinksMode not seeded here: live collect is authoritative.
                    liveProtectionLevel = protectionLevel
                    liveBlockThirdPartyCookies = blockThirdPartyCookies
                    liveSafeBrowsingEnabled = safeBrowsingEnabled
                    clearOnExitCached = clearOnExitEnabled
                    val loadedProtection = com.click.browser.engine.ProtectionState(
                        level = protectionLevel,
                        fingerprinting = fingerprintingProtection,
                        blockThirdPartyCookies = blockThirdPartyCookies,
                        safeBrowsing = safeBrowsingEnabled
                    )
                    com.click.browser.engine.ProtectionRuntime.update(loadedProtection)
                    // Apply to the Gecko runtime only if it already exists —
                    // creating it here would force an eager engine start on
                    // every launch. A runtime created later is seeded from
                    // the same persisted values in ExtensionBrowserRuntime.
                    com.click.browser.extensions.ExtensionBrowserRuntime.peek()?.let { existingRuntime ->
                        com.click.browser.engine.ProtectionRuntime.applyToRuntime(
                            existingRuntime,
                            loadedProtection
                        )
                    }
                    // Advanced Safety (1.9.3): Secure DNS choice + privacy
                    // totals, seeded the same way as Protection above.
                    secureDnsProvider = com.click.browser.engine.SecureDnsProviders.normalize(
                        prefs[AppSettings.SECURE_DNS_PROVIDER]
                    )
                    secureDnsCustomUri = prefs[AppSettings.SECURE_DNS_CUSTOM_URI] ?: ""
                    val loadedSecureDns = com.click.browser.engine.SecureDnsState(
                        provider = secureDnsProvider,
                        customUri = secureDnsCustomUri
                    )
                    com.click.browser.engine.SecureDnsRuntime.update(loadedSecureDns)
                    com.click.browser.extensions.ExtensionBrowserRuntime.peek()?.let { existingRuntime ->
                        com.click.browser.engine.SecureDnsRuntime.applyToRuntime(
                            existingRuntime,
                            loadedSecureDns
                        )
                    }
                    trackersBlockedDay = prefs[AppSettings.TRACKERS_BLOCKED_DAY]
                        ?: java.time.LocalDate.now().toString()
                    trackersBlockedTotal = prefs[AppSettings.TRACKERS_BLOCKED_TOTAL] ?: 0L
                    trackersBlockedToday =
                        if (trackersBlockedDay == java.time.LocalDate.now().toString()) {
                            prefs[AppSettings.TRACKERS_BLOCKED_TODAY] ?: 0L
                        } else {
                            0L
                        }
                    // Accessibility settings.
                    forceZoomEnabled = prefs[AppSettings.FORCE_ZOOM] == true
                    readerModeEnabled = prefs[AppSettings.READER_MODE] == true
                    reducedMotionEnabled = prefs[AppSettings.REDUCED_MOTION] == true
                    wallpaperUri = prefs[AppSettings.WALLPAPER_URI]
                    userProfileName = prefs[AppSettings.USER_PROFILE_NAME] ?: ""
                    userProfilePhotoUri = prefs[AppSettings.USER_PROFILE_PHOTO_URI]
                    showOnboarding = prefs[AppSettings.ONBOARDING_COMPLETED] != true
                    onboardingReady = true
                    // Biometric private-tab lock + text scaling.
                    biometricLockEnabled = prefs[AppSettings.BIOMETRIC_TAB_LOCK] == true
                    liveBiometricLockEnabled = biometricLockEnabled
                    appLockEnabled = prefs[AppSettings.APP_LOCK_ENABLED] == true
                    liveAppLockEnabled = appLockEnabled
                    hasStrongBiometric = com.click.browser.engine.PrivateTabLock.hasStrongBiometric(this@MainActivity)
                    val (gScale, hScales) = com.click.browser.engine.TextScaleStore.snapshot(this@MainActivity)
                    globalTextScale = gScale
                    hostTextScales = hScales
                    liveGlobalTextScale = gScale
                    liveHostTextScales = hScales
                    // Customizable browser menu: order + hidden items.
                    menuOrder = MenuCustomization.loadOrder(prefs[MenuCustomization.MENU_ORDER_JSON])
                    menuHidden = MenuCustomization.loadHidden(prefs[MenuCustomization.MENU_HIDDEN_JSON])
                    // Experimental flags (click://flags).
                    liveFlags = ExperimentalFlags.load(prefs)
                    // Signal the crash-restore saver/check: clearOnExit is
                    // now the real DataStore value, safe to read.
                    flagsLoaded = true
                    flagsUi = liveFlags
                    applyScreenshotFlag()
                }
            }

            // Keep the activity-level cache in sync for onPause/onResume.
            LaunchedEffect(backgroundAudioEnabled) {
                backgroundAudioEnabledCached = backgroundAudioEnabled
            }

            // Keep the Protection live mirrors + the onDestroy cache in sync.
            LaunchedEffect(protectionLevel) { liveProtectionLevel = protectionLevel }
            LaunchedEffect(blockThirdPartyCookies) { liveBlockThirdPartyCookies = blockThirdPartyCookies }
            LaunchedEffect(safeBrowsingEnabled) { liveSafeBrowsingEnabled = safeBrowsingEnabled }
            LaunchedEffect(clearOnExitEnabled) { clearOnExitCached = clearOnExitEnabled }

            // Search preference is profile-specific and drives both the visible brand mark
            // and the URL used when a query (rather than a website address) is submitted.
            var currentSearchEngineSetting by remember(activeMode) {
                mutableStateOf(ModePersonalization.defaultSearchEngine(activeMode))
            }
            LaunchedEffect(activeMode) {
                currentSearchEngineSetting = try {
                    ModePersonalization.getSearchEngine(this@MainActivity, activeMode)
                } catch (_: Exception) {
                    ModePersonalization.defaultSearchEngine(activeMode)
                }
            }
            // Custom search engines for this profile: drive the picker UI,
            // Settings, and the formatUrl() cache.
            var customSearchEngines by remember(activeMode) {
                mutableStateOf<List<com.click.browser.engine.CustomSearchEngine>>(emptyList())
            }
            LaunchedEffect(activeMode) {
                com.click.browser.engine.CustomSearchEngines.flow(this@MainActivity, activeMode)
                    .collect { engines ->
                        customSearchEngines = engines
                        customSearchEnginesCached = engines
                    }
            }

            // Drawer Navigation State (Simple, Dev, Power and shortcuts inside the hamburger menu)
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

            // Comprehensive Mobile Back Key Handling (System Navigation Back button / Gesture)
            // 1. Fullscreen video: back exits fullscreen first.
            BackHandler(enabled = exitFullscreenVideo != null) {
                exitFullscreenVideo?.invoke()
            }

            // 2. Active overlays, sub-screens, sheets, dialogs & drawers: Back closes the active sheet first.
            val isAnyOverlayOpen = drawerState.isOpen || showBrowserMenu || showInstalledAddonsPanel ||
                showTabsManager || showSettings || showProtectionSettings || showPrivacySafety ||
                showBookmarks || showHistory || showDownloads ||
                showAiChat || showSiteSettings || showPrivacyGuards || showPrivacySecurity || showLocationSettings ||
                showQuickTogglesDialog || showFindInPageDialog || showPlaylist || showStreamPlayer ||
                showClickDiagnostics || showMenuCustomize || showFeatureMenu || showRecentTabs ||
                showMusicDetails || showVideoDetails || showPdfDetails || showImageDetails ||
                showPostInstallGeckoSwitchConfirmation ||
                showPrivacyPolicy || showAboutApp || showLicenses || showV9Shield || showVpn

            BackHandler(enabled = isAnyOverlayOpen && exitFullscreenVideo == null) {
                when {
                    drawerState.isOpen -> scope.launch { drawerState.close() }
                    showBrowserMenu -> showBrowserMenu = false
                    showInstalledAddonsPanel -> showInstalledAddonsPanel = false
                    showTabsManager -> showTabsManager = false
                    showSettings -> showSettings = false
                    showProtectionSettings -> showProtectionSettings = false
                    showPrivacySafety -> showPrivacySafety = false
                    showPrivacySecurity -> showPrivacySecurity = false
                    showBookmarks -> showBookmarks = false
                    showHistory -> showHistory = false
                    showDownloads -> showDownloads = false
                    showAiChat -> showAiChat = false
                    showSiteSettings -> showSiteSettings = false
                    showPrivacyGuards -> showPrivacyGuards = false
                    showLocationSettings -> showLocationSettings = false
                    showQuickTogglesDialog -> showQuickTogglesDialog = false
                    showFindInPageDialog -> showFindInPageDialog = false
                    showPlaylist -> showPlaylist = false
                    showStreamPlayer -> showStreamPlayer = false
                    showClickDiagnostics -> showClickDiagnostics = false
                    showMenuCustomize -> showMenuCustomize = false
                    showFeatureMenu -> showFeatureMenu = false
                    showRecentTabs -> showRecentTabs = false
                    showMusicDetails -> showMusicDetails = false
                    showVideoDetails -> showVideoDetails = false
                    showPdfDetails -> showPdfDetails = false
                    showImageDetails -> showImageDetails = false
                    showPostInstallGeckoSwitchConfirmation -> showPostInstallGeckoSwitchConfirmation = false
                    showPrivacyPolicy -> showPrivacyPolicy = false
                    showAboutApp -> showAboutApp = false
                    showLicenses -> showLicenses = false
                    showV9Shield -> showV9Shield = false
                    showVpn -> showVpn = false
                }
            }

            // 3. click:// page open: back closes the native page.
            BackHandler(enabled = showClickPage != null && !isAnyOverlayOpen && exitFullscreenVideo == null) {
                showClickPage = null
            }

            // 4. Game player open: back closes the player.
            BackHandler(enabled = showGamePlayer != null && !isAnyOverlayOpen && exitFullscreenVideo == null) {
                showGamePlayer = null
            }

            // 5. Active webpage browsing: go back in page history; if at start, navigate back to Home.
            val canCurrentTabGoBack = if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                currentTab.canGoBack
            } else {
                currentTab.browserSession?.canGoBack() == true
            }
            val isWebPageActive = currentTab.url.isNotBlank() && currentTab.url != "about:blank" && currentTab.url != homeUrl()

            BackHandler(enabled = isWebPageActive && !immersiveMode && !isAnyOverlayOpen && showClickPage == null && showGamePlayer == null && exitFullscreenVideo == null) {
                // Back must reach the PREVIOUS PAGE (Prince, 14 Nov 2026):
                // a stuck junk/redirect page usually sits in a popup tab
                // whose own history has no previous entry, so falling
                // through to Home was wrong — close the popup and return
                // to the opener tab's page. Home is only for a tab that
                // genuinely has no previous page anywhere.
                val openerTabId = currentTab.openerTabId
                val openerStillOpen = openerTabId != null &&
                    tabs.any { it.id == openerTabId }
                // Read the session's history state LIVE at press time
                // (Chrome parity, Prince 2026-12-03): the composed snapshot
                // can lag a step behind a just-finished navigation, which
                // made the phone's back button feel dead or dump the tab
                // Home. The live session answer is the truth.
                val liveCanGoBack = runCatching {
                    currentTab.browserSession?.canGoBack()
                }.getOrNull() ?: canCurrentTabGoBack
                when (webPageBackAction(liveCanGoBack, openerStillOpen)) {
                    WebPageBackAction.IN_TAB ->
                        currentTab.browserSession.goBackIfPossible()
                    WebPageBackAction.RETURN_TO_OPENER -> {
                        closeTabAt(activeTabIndex)
                        val openerIndex = tabs.indexOfFirst { it.id == openerTabId }
                        if (openerIndex >= 0) activeTabIndex = openerIndex
                    }
                    WebPageBackAction.GO_HOME -> {
                        val home = homeUrl()
                        currentTab.url = home
                        currentTab.browserSession?.loadUrl(home)
                    }
                }
            }

            // 6. Multiple tabs open on Home: back closes the active tab.
            BackHandler(enabled = !isWebPageActive && !immersiveMode && showClickPage == null && showGamePlayer == null && !isAnyOverlayOpen && exitFullscreenVideo == null && tabs.size > 1) {
                closeTabAt(activeTabIndex)
            }

            // 7. Confirm-exit flag: ask before closing the browser on a single Home tab.
            BackHandler(enabled = !isWebPageActive && !immersiveMode && showClickPage == null && showGamePlayer == null && !isAnyOverlayOpen && exitFullscreenVideo == null && tabs.size <= 1 && flagsUi.confirmExit) {
                showExitConfirm = true
            }

            // Manual immersive browsing exits before page history, tab-close, or app-exit behavior.
            val shouldExitManualFullscreenOnBack = ManualFullscreenBackPolicy.shouldExitBeforeBrowserBack(
                manualFullscreen = immersiveMode,
                overlayOpen = isAnyOverlayOpen,
                videoFullscreen = videoFullscreenActive || exitFullscreenVideo != null,
                internalPageOpen = showClickPage != null,
                gamePlayerOpen = showGamePlayer != null
            )
            BackHandler(enabled = shouldExitManualFullscreenOnBack) {
                immersiveMode = false
                showFeatureMenu = false
            }

            fun setSiteTrackingProtection(tab: TabItem, enabled: Boolean) {
                val permission = tab.siteTrackingPermission
                if (permission == null) {
                    Toast.makeText(
                        this@MainActivity,
                        "This site's tracking-protection state is not available yet. Let the page finish loading, then try again.",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                val newValue = if (enabled) {
                    org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                } else {
                    org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                }
                try {
                    val storageController =
                        ExtensionBrowserRuntime.get(applicationContext).storageController
                    if (tab.isIncognito) {
                        storageController.setPrivateBrowsingPermanentPermission(permission, newValue)
                    } else {
                        storageController.setPermission(permission, newValue)
                    }
                    tab.trackingProtectionException = !enabled
                    // The permission is evaluated at load time; reload so the
                    // change applies to the page on screen. The reload's
                    // onLocationChange re-delivers the permission, confirming
                    // the state from Gecko's own record. If this tab is
                    // showing a navigation-failure page, retry its URL
                    // instead of a plain reload, like reloadCurrentTab does
                    // (that helper lives in the top bar's narrower scope and
                    // is not visible from here; Kilo warning on PR #280).
                    val navigationFailure = tab.geckoNavigationFailure
                    if (tab.engine == BrowserTabEngine.GECKOVIEW && navigationFailure != null) {
                        navigationFailure.retryUrl?.let { retryUrl ->
                            tab.geckoNavigationFailure = null
                            tab.browserSession?.loadUrl(retryUrl)
                        }
                    } else {
                        tab.browserSession?.reload()
                    }
                } catch (error: Exception) {
                    Toast.makeText(
                        this@MainActivity,
                        "Could not change tracking protection for this site: ${error.message ?: "GeckoView error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            fun openExtensionStore(tab: TabItem) {
                if (tab.isIncognito) {
                    Toast.makeText(
                        this@MainActivity,
                        "Extensions are unavailable in Private tabs. Open a regular tab.",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                val intent = Intent(this@MainActivity, ExtensionBrowserActivity::class.java)
                    .putExtra(ExtensionBrowserActivity.EXTRA_START_URL, com.click.browser.extensions.FirefoxAmoCatalog.ANDROID_STORE_URL)
                    .putExtra(ExtensionBrowserActivity.EXTRA_RETURN_TAB_ID, tab.id)
                    .putExtra(ExtensionBrowserActivity.EXTRA_SHOW_MANAGER, false)
                extensionStoreLauncher.launch(intent)
            }
            fun openExtensionManager(tab: TabItem) {
                if (tab.isIncognito) {
                    Toast.makeText(
                        this@MainActivity,
                        "Extensions are unavailable in Private tabs. Open a regular tab.",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                val intent = Intent(this@MainActivity, ExtensionBrowserActivity::class.java)
                    .putExtra(ExtensionBrowserActivity.EXTRA_START_URL, com.click.browser.extensions.FirefoxAmoCatalog.ANDROID_STORE_URL)
                    .putExtra(ExtensionBrowserActivity.EXTRA_RETURN_TAB_ID, tab.id)
                    .putExtra(ExtensionBrowserActivity.EXTRA_SHOW_MANAGER, true)
                extensionStoreLauncher.launch(intent)
            }
            fun clearGeckoSiteData(host: String) {
                val normalizedHost = host.trim().lowercase().trimEnd('.')
                if (normalizedHost.isBlank() || clearSiteDataInProgress) return
                clearSiteDataInProgress = true
                normalTabExtensionRouter?.closePopup()
                tabs.forEach { tab ->
                    if (tab.engine != BrowserTabEngine.GECKOVIEW) return@forEach
                    val browserSession = tab.browserSession
                    if (browserSession != null) {
                        runCatching { browserSession.stopLoading() }
                        runCatching { browserSession.setSelected(false) }
                        runCatching { browserSession.detachFromParent() }
                        liveBrowserSessions.remove(browserSession)
                        runCatching { browserSession.destroy() }
                        tab.attachBrowserSession(null)
                    }
                    tab.takePendingGeckoSession()?.let { pending -> runCatching { pending.close() } }
                    tab.canGoBack = false
                    tab.canGoForward = false
                }
                val result = try {
                    ExtensionBrowserRuntime.get(applicationContext).storageController
                        .clearDataFromHost(
                            normalizedHost, org.mozilla.geckoview.StorageController.ClearFlags.SITE_DATA
                        )
                } catch (error: Exception) {
                    browserSessionGeneration += 1
                    clearSiteDataInProgress = false
                    showClearSiteDataConfirm = false
                    Toast.makeText(
                        this@MainActivity,
                        "Could not start site-data clearing: ${error.message ?: "GeckoView error"}",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                result.accept(
                    {
                        runOnUiThread {
                            browserSessionGeneration += 1
                            clearSiteDataInProgress = false
                            showClearSiteDataConfirm = false
                            showSiteSettings = false
                            scope.launch {
                                repository.clearWebsiteMicrophonePermissionsForHostAcrossProfiles(
                                    normalizedHost
                                )
                            }
                            Toast.makeText(
                                this@MainActivity,
                                "Gecko site data cleared for $normalizedHost. Normal Gecko tabs are reopening; new site data can be created as you browse.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    { error ->
                        runOnUiThread {
                            browserSessionGeneration += 1
                            clearSiteDataInProgress = false
                            showClearSiteDataConfirm = false
                            Toast.makeText(
                                this@MainActivity,
                                "Could not confirm site-data clearing: ${error?.message ?: "GeckoView error"}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )
            }

            fun replaceTabEngine(tab: TabItem, targetEngine: BrowserTabEngine): Boolean {
                if (tab.engine == targetEngine) return true
                // Private tabs may use GeckoView too (A-list #4): the new
                // session is created with usePrivateMode for incognito tabs.
                // (This guard existed only while private tabs were WebView-only.)

                val previousSession = tab.browserSession
                val currentUrl = (previousSession as? WebViewBrowserTabSession)?.webView?.url
                    ?.takeIf { it.isNotBlank() } ?: tab.url
                previousSession?.let { session ->
                    runCatching { session.stopLoading() }
                    runCatching { session.setSelected(false) }
                    runCatching { session.detachFromParent() }
                    liveBrowserSessions.remove(session)
                    (session as? WebViewBrowserTabSession)?.webView?.let { liveWebViews.remove(it) }
                    runCatching { session.destroy() }
                }
                tab.attachBrowserSession(null)
                tab.url = currentUrl
                tab.engine = targetEngine
                tab.loadProgress = 0
                tab.isPageLoading = currentUrl != "about:blank"
                tab.hasCommittedContent = false
                tab.webViewNavigationStopRecovery = false
                return true
            }

            fun requestExtensionsForTab(tab: TabItem) {
                when (extensionTabEntryAction(tab.engine, tab.isIncognito)) {
                    ExtensionTabEntryAction.PRIVATE_TAB_UNAVAILABLE -> {
                        Toast.makeText(
                            this@MainActivity,
                            "Extensions are unavailable in Private tabs. Open a regular tab.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    ExtensionTabEntryAction.OPEN_AMO_STORE -> {
                        refreshInstalledAddonPanel()
                        showInstalledAddonsPanel = true
                    }
                }
            }

            fun canInspectDevToolsPage(expectedTab: Int, webView: WebView? = currentTab.webView): Boolean {
                val pageUrl = webView?.url.orEmpty()
                val pageLoaded = currentTab.url.isNotBlank() && currentTab.url != "about:blank" &&
                    pageUrl.isNotBlank() && pageUrl != "about:blank" &&
                    currentTab.hasCommittedContent &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(currentTab.url) &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(pageUrl)
                return DevToolsInspectionPolicy.shouldCaptureSelectedTabData(
                    mode = activeMode,
                    engine = currentTab.engine,
                    panelVisible = showDevToolsSheet,
                    pageLoaded = pageLoaded,
                    targetMatches = webView != null && devToolsTargetWebView === webView,
                    selectedTab = devToolsTab,
                    requiredTab = expectedTab
                )
            }

            fun isCurrentDevToolsSession(
                capturedGeneration: Long,
                expectedTab: Int,
                webView: WebView
            ): Boolean = DevToolsInspectionPolicy.acceptsSessionResult(
                capturedGeneration = capturedGeneration,
                currentGeneration = devToolsSessionGeneration,
                targetMatches = currentTab.webView === webView && devToolsTargetWebView === webView,
                sessionActive = canInspectDevToolsPage(expectedTab = expectedTab, webView = webView)
            )

            /**
             * Reads live viewport facts only while the Device tab is selected.
             * This is a targeted WebView query; it does not collect page text,
             * form values, cookies, or storage values.
             */
            fun refreshDevToolsDeviceInfo() {
                if (devToolsTargetIsGecko) {
                    refreshGeckoDevToolsDeviceInfo()
                    return
                }
                val wv = currentTab.webView
                if (!canInspectDevToolsPage(expectedTab = 4, webView = wv) || wv == null) {
                    devToolsDeviceInfo = null
                    return
                }
                val pageUrl = wv.url.orEmpty()
                val sessionGeneration = devToolsSessionGeneration
                try {
                    wv.evaluateJavascript(
                    """(function(){
                        try {
                            return JSON.stringify({
                                viewport: window.innerWidth + 'x' + window.innerHeight,
                                dpr: String(window.devicePixelRatio || '?'),
                                ua: navigator.userAgent || '',
                                screen: screen.width + 'x' + screen.height,
                                platform: navigator.platform || '',
                                lang: navigator.language || '',
                                touch: ('ontouchstart' in window) ? 'yes' : 'no',
                                cookies: navigator.cookieEnabled ? 'yes' : 'no'
                            });
                        } catch(e) { return '{}'; }
                    })()"""
                ) { result ->
                    val info = if (result.orEmpty().length > 8_192) null else try {
                        // evaluateJavascript returns the JS string as a JSON string
                        // literal (quoted + escaped). Decode via a JSON array wrapper.
                        val inner = if (result.isNullOrBlank() || result == "null") "{}"
                        else org.json.JSONArray("[$result]").optString(0, "{}")
                        val json = org.json.JSONObject(inner)
                        DeviceInfo(
                            viewport = json.optString("viewport"),
                            devicePixelRatio = json.optString("dpr"),
                            userAgent = json.optString("ua"),
                            screenSize = json.optString("screen"),
                            platform = json.optString("platform"),
                            language = json.optString("lang"),
                            touchSupport = json.optString("touch"),
                            cookiesEnabled = json.optString("cookies")
                        )
                    } catch (_: Exception) {
                        null
                    }
                    if (isCurrentDevToolsSession(sessionGeneration, expectedTab = 4, webView = wv) &&
                        wv.url == pageUrl
                    ) {
                        devToolsDeviceInfo = info
                    }
                }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) devToolsDeviceInfo = null
                }
            }

            /** Reads a bounded structure-only DOM snapshot while Elements is selected. */
            fun refreshDevToolsPageSnapshot() {
                if (devToolsTargetIsGecko) {
                    refreshGeckoDevToolsPageSnapshot()
                    return
                }
                val wv = currentTab.webView
                val pageUrl = wv?.url.orEmpty()
                if (!canInspectDevToolsPage(expectedTab = 0, webView = wv) || wv == null) {
                    devToolsDomSnapshot = null
                    devToolsSelectedNodePath = null
                    devToolsSelectedStyles = null
                    return
                }
                val sessionGeneration = devToolsSessionGeneration

                try {
                    wv.evaluateJavascript(DevToolsInspectionPolicy.domSnapshotScript) { result ->
                        if (isCurrentDevToolsSession(sessionGeneration, expectedTab = 0, webView = wv) &&
                            wv.url == pageUrl
                        ) {
                            val snapshot = DevToolsInspectionPolicy.parseDomSnapshot(result)
                            devToolsDomSnapshot = snapshot
                            val selectedPath = devToolsSelectedNodePath
                            fun containsPath(node: DevToolsDomNode?): Boolean = node != null &&
                                (node.path == selectedPath || node.children.any { containsPath(it) })
                            if (selectedPath != null && !containsPath(snapshot.root)) {
                                devToolsSelectedNodePath = null
                                devToolsSelectedStyles = null
                            }
                        }
                    }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) devToolsDomSnapshot = null
                }
            }

            /** Reads only markup resource references while Sources is selected. */
            fun refreshDevToolsSources() {
                if (devToolsTargetIsGecko) {
                    refreshGeckoDevToolsSources()
                    return
                }
                val wv = currentTab.webView
                val pageUrl = wv?.url.orEmpty()
                if (!canInspectDevToolsPage(expectedTab = 3, webView = wv) || wv == null) {
                    devToolsSources.clear()
                    return
                }
                val sessionGeneration = devToolsSessionGeneration
                try {
                    wv.evaluateJavascript(DevToolsInspectionPolicy.sourceReferencesScript) { result ->
                        if (isCurrentDevToolsSession(sessionGeneration, expectedTab = 3, webView = wv) &&
                            wv.url == pageUrl
                        ) {
                            val sources = DevToolsInspectionPolicy.parseSourceReferences(result)
                            devToolsSources.clear()
                            devToolsSources.addAll(sources)
                        }
                    }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) devToolsSources.clear()
                }
            }

            /** Reads a bounded, redacted rendered-DOM preview only after the user confirms in Sources. */
            fun inspectDevToolsRenderedDom() {
                if (devToolsTargetIsGecko) {
                    inspectGeckoDevToolsRenderedDom()
                    return
                }
                val selectedTabAtConfirmation = tabs.getOrNull(activeTabIndex)
                val wv = selectedTabAtConfirmation?.webView
                val pageUrl = wv?.url.orEmpty()
                val selectionMatchesConfirmation = selectedTabAtConfirmation?.id == currentTab.id &&
                    wv === currentTab.webView &&
                    selectedTabAtConfirmation?.url == currentTab.url
                val pageLoaded = selectionMatchesConfirmation &&
                    selectedTabAtConfirmation?.hasCommittedContent == true &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(selectedTabAtConfirmation?.url) &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(pageUrl)
                val canCapture = selectedTabAtConfirmation != null && wv != null &&
                    DevToolsInspectionPolicy.shouldCaptureRenderedDom(
                    mode = activeMode,
                    engine = selectedTabAtConfirmation.engine,
                    panelVisible = showDevToolsSheet,
                    pageLoaded = pageLoaded,
                    targetMatches = wv != null && devToolsTargetWebView === wv,
                    selectedTab = devToolsTab,
                    userConfirmed = true
                )
                if (!canCapture || wv == null) {
                    devToolsRenderedDomMarkup = null
                    devToolsRenderedDomLoading = false
                    Toast.makeText(
                        this@MainActivity,
                        "The webpage is no longer ready. Reopen DevTools after it finishes loading.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }

                val capturedTabIndex = activeTabIndex
                val capturedTabId = selectedTabAtConfirmation?.id?.toString().orEmpty()
                val capturedTabUrl = selectedTabAtConfirmation?.url.orEmpty()
                val sessionGeneration = devToolsSessionGeneration
                devToolsRenderedDomMarkup = null
                devToolsRenderedDomLoading = true

                fun isCurrentRenderedDomSession(): Boolean {
                    val liveTab = tabs.getOrNull(activeTabIndex)
                    val liveWebView = liveTab?.webView
                    val liveTabUrl = liveTab?.url.orEmpty()
                    val livePageUrl = liveWebView?.url.orEmpty()
                    val sessionActive = activeMode == BrowserMode.DEVELOPER &&
                        liveTab?.engine == BrowserTabEngine.WEBVIEW &&
                        liveTab?.hasCommittedContent == true &&
                        showDevToolsSheet && devToolsTab == 3 &&
                        DevToolsInspectionPolicy.isInspectableWebPageUrl(liveTabUrl) &&
                        DevToolsInspectionPolicy.isInspectableWebPageUrl(livePageUrl)
                    return DevToolsInspectionPolicy.acceptsRenderedDomResult(
                        capturedGeneration = sessionGeneration,
                        currentGeneration = devToolsSessionGeneration,
                        capturedTabIndex = capturedTabIndex,
                        currentTabIndex = activeTabIndex,
                        capturedTabId = capturedTabId,
                        currentTabId = liveTab?.id?.toString().orEmpty(),
                        capturedTabUrl = capturedTabUrl,
                        currentTabUrl = liveTabUrl,
                        capturedPageUrl = pageUrl,
                        currentPageUrl = livePageUrl,
                        targetMatches = liveWebView === wv && devToolsTargetWebView === wv,
                        sessionActive = sessionActive
                    )
                }

                try {
                    wv.evaluateJavascript(DevToolsInspectionPolicy.renderedDomSourceScript) { result ->
                        if (isCurrentRenderedDomSession()) {
                            devToolsRenderedDomMarkup =
                                DevToolsInspectionPolicy.parseRenderedDomSource(result)
                                    ?: "Rendered DOM could not be read for this page."
                            devToolsRenderedDomLoading = false
                        } else if (devToolsSessionGeneration == sessionGeneration) {
                            devToolsRenderedDomMarkup = null
                            devToolsRenderedDomLoading = false
                        }
                    }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) {
                        devToolsRenderedDomMarkup = "Rendered DOM could not be read for this page."
                        devToolsRenderedDomLoading = false
                    }
                }
            }

            fun selectDevToolsNode(path: List<Int>) {
                if (devToolsTargetIsGecko) {
                    selectGeckoDevToolsNode(path)
                    return
                }
                val wv = currentTab.webView
                val script = DevToolsInspectionPolicy.buildComputedStylesScript(path)
                if (script == null || wv == null || !canInspectDevToolsPage(expectedTab = 0, webView = wv)) return
                val pageUrl = wv.url.orEmpty()
                val sessionGeneration = devToolsSessionGeneration
                devToolsSelectedNodePath = path.toList()
                devToolsSelectedStyles = null
                try {
                    wv.evaluateJavascript(script) { result ->
                        if (isCurrentDevToolsSession(sessionGeneration, expectedTab = 0, webView = wv) &&
                            wv.url == pageUrl && devToolsSelectedNodePath == path
                        ) {
                            devToolsSelectedStyles = DevToolsInspectionPolicy.parseComputedStyles(result)
                        }
                    }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) devToolsSelectedStyles = null
                }
            }

            fun runDevToolsConsoleCommand(command: String, onResult: (String) -> Unit) {
                if (devToolsTargetIsGecko) {
                    runGeckoDevToolsConsoleCommand(command, onResult)
                    return
                }
                val wv = currentTab.webView
                val script = DevToolsInspectionPolicy.buildConsoleEvaluationScript(command)
                if (script == null) {
                    onResult("Enter a command first.")
                    return
                }
                if (wv == null || !canInspectDevToolsPage(expectedTab = 1, webView = wv)) {
                    onResult("Console is no longer active for this page.")
                    return
                }
                val pageUrl = wv.url.orEmpty()
                val sessionGeneration = devToolsSessionGeneration
                try {
                    wv.evaluateJavascript(script) { result ->
                        if (isCurrentDevToolsSession(sessionGeneration, expectedTab = 1, webView = wv) &&
                            wv.url == pageUrl
                        ) {
                            onResult(DevToolsInspectionPolicy.parseConsoleResult(result))
                        }
                    }
                } catch (_: IllegalStateException) {
                    if (devToolsSessionGeneration == sessionGeneration) {
                        onResult("The current page is no longer available.")
                    }
                }
            }

            // Opens the real DevTools bottom sheet only when the current mode
            // and tab engine support it. This launcher never switches modes or engines.
            fun openDevToolsTab(tab: Int) {
                scope.launch {
                    drawerState.close()
                    if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                        requestDevToolsForCurrentTab()
                        return@launch
                    }
                    val capability = ModeCapabilityRegistry.availability(
                        feature = FeatureId.DEVTOOLS,
                        mode = activeMode,
                        engine = currentTab.engine,
                        hasLoadedPage = currentTabHasLoadedWebPage()
                    )
                    if (!capability.visible || !capability.enabled) {
                        val reason = capability.explanation
                            ?: "DevTools is only available in Developer mode."
                        Toast.makeText(this@MainActivity, reason, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    val webView = currentTab.webView
                    if (webView == null) {
                        Toast.makeText(
                            this@MainActivity,
                            "The page view is still starting. Wait a moment, then reopen DevTools.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    if (!DevToolsInspectionPolicy.isInspectableWebPageUrl(webView.url)) {
                        Toast.makeText(
                            this@MainActivity,
                            "DevTools only inspects ordinary HTTP(S) webpages.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    invalidateDevToolsSession()
                    devToolsConsoleMessagesConsent = false
                    devToolsCaptureEnabled = false
                    devToolsConsoleCaptureEnabled = false
                    devToolsTargetWebView = null
                    devToolsLogs.clear()
                    devToolsNetwork.clear()
                    devToolsSources.clear()
                    devToolsDomSnapshot = null
                    devToolsSelectedNodePath = null
                    devToolsSelectedStyles = null
                    devToolsDeviceInfo = null
                    devToolsTab = tab
                    devToolsTargetWebView = webView
                    devToolsTargetIsGecko = false
                    devToolsTargetGeckoSession = null
                    showDevToolsSheet = true
                }
            }

            fun closeDevToolsPanel() {
                invalidateDevToolsSession()
                devToolsConsoleMessagesConsent = false
                showDevToolsSheet = false
                devToolsCaptureEnabled = false
                devToolsConsoleCaptureEnabled = false
                devToolsTargetWebView = null
                devToolsTargetIsGecko = false
                devToolsTargetGeckoSession = null
                com.click.browser.engine.DevToolsBridge.consoleListener = null
                devToolsLogs.clear()
                devToolsNetwork.clear()
                devToolsSources.clear()
                devToolsDomSnapshot = null
                devToolsSelectedNodePath = null
                devToolsSelectedStyles = null
                devToolsDeviceInfo = null
            }

            LaunchedEffect(
                showDevToolsSheet,
                activeMode,
                activeTabIndex,
                currentTab.engine,
                currentTab.browserSession,
                currentTab.webView,
                currentTab.url,
                currentTab.hasCommittedContent,
                devToolsTab
            ) {
                // B2 Gecko target exemption (fix, 30 Nov 2026): when the
                // panel is inspecting a Gecko tab, the bridge path owns the
                // panel state — this legacy WebView capture effect must not
                // invalidate the bridge session, clear its results, or close
                // the sheet. Before this exemption it did all three on every
                // Gecko open, so DevTools on Gecko tabs never actually
                // opened and only the "not connected to GeckoView" toast
                // showed (Prince's device report). The Gecko path gets the
                // same per-tab auto-refresh the WebView branch performs
                // below; if its target session is gone (tab switch, mode
                // change) the panel closes cleanly instead.
                if (devToolsTargetIsGecko) {
                    val targetAlive = showDevToolsSheet &&
                        DevToolsAvailabilityPolicy.canCaptureGecko(activeMode, currentTab.engine) &&
                        currentGeckoDevToolsSession() != null &&
                        currentGeckoDevToolsSession() === devToolsTargetGeckoSession
                    if (!targetAlive) {
                        if (showDevToolsSheet) closeDevToolsPanel()
                    } else {
                        when (devToolsTab) {
                            0 -> refreshDevToolsPageSnapshot()
                            3 -> refreshDevToolsSources()
                            4 -> refreshDevToolsDeviceInfo()
                        }
                    }
                    return@LaunchedEffect
                }
                invalidateDevToolsSession()
                devToolsConsoleMessagesConsent = false
                val webView = currentTab.webView
                val pageLoaded = currentTab.hasCommittedContent &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(currentTab.url) &&
                    DevToolsInspectionPolicy.isInspectableWebPageUrl(webView?.url)
                val canInspect = DevToolsInspectionPolicy.canInspectPage(
                    mode = activeMode,
                    engine = currentTab.engine,
                    panelVisible = showDevToolsSheet,
                    pageLoaded = pageLoaded,
                    targetMatches = webView != null
                )
                devToolsLogs.clear()
                devToolsNetwork.clear()
                devToolsSources.clear()
                devToolsDomSnapshot = null
                devToolsSelectedNodePath = null
                devToolsSelectedStyles = null
                devToolsDeviceInfo = null
                if (canInspect && webView != null) {
                    devToolsTargetWebView = webView
                    devToolsCaptureEnabled = DevToolsInspectionPolicy.shouldCaptureSelectedTabData(
                        mode = activeMode,
                        engine = currentTab.engine,
                        panelVisible = showDevToolsSheet,
                        pageLoaded = pageLoaded,
                        targetMatches = true,
                        selectedTab = devToolsTab,
                        requiredTab = 2
                    )
                    devToolsConsoleCaptureEnabled = DevToolsInspectionPolicy.shouldCapturePageConsoleMessages(
                        mode = activeMode,
                        engine = currentTab.engine,
                        panelVisible = showDevToolsSheet,
                        pageLoaded = pageLoaded,
                        targetMatches = true,
                        selectedTab = devToolsTab,
                        consentGranted = devToolsConsoleMessagesConsent
                    )
                    when (devToolsTab) {
                        0 -> refreshDevToolsPageSnapshot()
                        3 -> refreshDevToolsSources()
                        4 -> refreshDevToolsDeviceInfo()
                    }
                } else {
                    devToolsCaptureEnabled = false
                    devToolsConsoleCaptureEnabled = false
                    devToolsTargetWebView = null
                    if (showDevToolsSheet) {
                        showDevToolsSheet = false
                        val message = when {
                            activeMode != BrowserMode.DEVELOPER -> "DevTools is only available in Developer mode."
                            currentTab.engine == BrowserTabEngine.GECKOVIEW -> "DevTools is not connected to GeckoView yet."
                            !currentTab.hasCommittedContent ->
                                "Wait for the webpage to render its first content, then reopen DevTools."
                            !DevToolsInspectionPolicy.isInspectableWebPageUrl(currentTab.url) ||
                                !DevToolsInspectionPolicy.isInspectableWebPageUrl(webView?.url) ->
                                "DevTools only inspects ordinary HTTP(S) webpages."
                            else -> "The active WebView page is not available for inspection."
                        }
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            LaunchedEffect(
                devToolsOpenRequestedTabId,
                currentTab.id,
                currentTab.engine,
                currentTab.browserSession,
                currentTab.hasCommittedContent,
                currentTab.url,
                currentTab.isPageLoading
            ) {
                val requestedTabId = devToolsOpenRequestedTabId ?: return@LaunchedEffect
                if (currentTab.id != requestedTabId) {
                    devToolsOpenRequestedTabId = null
                    return@LaunchedEffect
                }
                val hasAttachedWebView = currentTab.webView != null
                if (currentTab.engine == BrowserTabEngine.WEBVIEW && hasAttachedWebView && currentTabCanRequestDevTools()) {
                    devToolsOpenRequestedTabId = null
                    openDevToolsTab(tab = 0)
                } else if (currentTab.engine == BrowserTabEngine.WEBVIEW && hasAttachedWebView && !currentTab.isPageLoading) {
                    devToolsOpenRequestedTabId = null
                    val message = when {
                        !currentTab.hasCommittedContent ->
                            "Wait for the webpage to render content, then reopen DevTools."
                        !DevToolsInspectionPolicy.isInspectableWebPageUrl(currentTab.url) ->
                            "DevTools only inspects ordinary HTTP(S) webpages."
                        else -> "The page is not ready for DevTools yet. Try again."
                    }
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
            }

            MaterialTheme(colorScheme = themeColors) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    // Gestures OFF — settled for good (Prince, 2026-12-03,
                    // device test): the full-surface drawer gesture competes
                    // with GeckoView's own touch handling, which does not
                    // join Compose nested scrolling, so ordinary downward
                    // page scrolls kept dragging the drawer in — the exact
                    // misfire he reported on 2026-11-28, and again within
                    // minutes of the 2026-12-03 restore. The drawer opens
                    // from the bottom bar's Features button (present on web
                    // pages too), the home top-bar hamburger, and the
                    // browser menu's All Features row.
                    gesturesEnabled = false,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.width(300.dp),
                            drawerContainerColor = theme.surface,
                            drawerContentColor = theme.onSurface
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    // Drawer header — logo + name + visible close button
                                    // (Prince: no "Click Pro / Luxury 5D Edition").
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 16.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(theme.primary, theme.secondary)
                                                    ),
                                                    RoundedCornerShape(12.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.FlashOn,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Click Browser",
                                                fontWeight = FontWeight.Bold,
                                                color = theme.onSurface,
                                                fontSize = 17.sp
                                            )
                                            Text(
                                                theme.modePillText.lowercase()
                                                    .replaceFirstChar { it.uppercase() },
                                                color = theme.primary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        // Visible close affordance (Prince: drawer had no
                                        // close button — previously only outside-tap worked).
                                        IconButton(
                                            onClick = { scope.launch { drawerState.close() } },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Close menu",
                                                tint = theme.onSurface.copy(alpha = 0.7f),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = theme.onSurface.copy(0.1f))
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                // Hamburger menu items in order (50+ categorized working options)
                                item { DrawerCategoryHeader(title = "Browser Core Modes") }
                                item {
                                    DrawerItem(
                                        label = BrowserMode.SIMPLE.display().title,
                                        subtitle = BrowserMode.SIMPLE.display().tagline,
                                        icon = Icons.Default.Filter1, color = Color(0xFF3B82F6),
                                        selected = activeMode == BrowserMode.SIMPLE
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            // Mode switch needs a restart — ask first.
                                            // Same-mode taps are a no-op (no dialog).
                                            if (activeMode != BrowserMode.SIMPLE) {
                                                pendingModeSwitch = BrowserMode.SIMPLE
                                            } else {
                                                Toast.makeText(this@MainActivity, "Already in Simple Mode", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = BrowserMode.DEVELOPER.display().title,
                                        subtitle = BrowserMode.DEVELOPER.display().tagline,
                                        icon = Icons.Default.Filter2, color = Color(0xFF7C3AED),
                                        selected = activeMode == BrowserMode.DEVELOPER
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            if (activeMode != BrowserMode.DEVELOPER) {
                                                pendingModeSwitch = BrowserMode.DEVELOPER
                                            } else {
                                                Toast.makeText(this@MainActivity, "Already in Developer Mode", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = BrowserMode.HACK.display().title,
                                        subtitle = BrowserMode.HACK.display().tagline,
                                        icon = Icons.Default.Filter3, color = Color(0xFFDC2626),
                                        selected = activeMode == BrowserMode.HACK
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            if (activeMode != BrowserMode.HACK) {
                                                pendingModeSwitch = BrowserMode.HACK
                                            } else {
                                                Toast.makeText(this@MainActivity, "Already in Power Mode", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = BrowserMode.ADVANCED.display().title,
                                        subtitle = BrowserMode.ADVANCED.display().tagline,
                                        icon = Icons.Default.Filter4, color = Color(0xFF06B6D4),
                                        selected = activeMode == BrowserMode.ADVANCED,
                                        onInfoClick = { showAdvanceSpecs = true }
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            // Advance enters a fresh isolated space — nothing
                                            // carries over from the other modes.
                                            if (activeMode != BrowserMode.ADVANCED) {
                                                pendingModeSwitch = BrowserMode.ADVANCED
                                            } else {
                                                Toast.makeText(this@MainActivity, "Already in Advance Mode", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }

                                item { DrawerCategoryHeader(title = "Navigation & Core Features") }
                                item {
                                    DrawerItem(label = "New Tab", icon = Icons.Default.Add, color = Color(0xFF10B981)) {
                                        scope.launch {
                                            drawerState.close()
                                            tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                                            activeTabIndex = tabs.size - 1
                                            Toast.makeText(this@MainActivity, "New Tab Created", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Tabs", icon = Icons.Default.FilterNone, color = Color(0xFF3B82F6)) {
                                        scope.launch { drawerState.close(); showTabsManager = true }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = "Extensions",
                                        subtitle = if (currentTab.isIncognito) "Unavailable in Private tabs" else "Installed add-ons and Mozilla Store",
                                        icon = Icons.Default.Extension,
                                        color = theme.primary
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            requestExtensionsForTab(currentTab)
                                        }
                                    }
                                }
                                if (activeMode == BrowserMode.DEVELOPER) {
                                    item {
                                        val devToolsReady = currentTabCanRequestDevTools()
                                        val devToolsSubtitle = when {
                                            !devToolsReady && currentTab.isPageLoading -> "Wait for the page to finish loading"
                                            !devToolsReady -> "Open an HTTP(S) page first"
                                            currentTab.engine == BrowserTabEngine.GECKOVIEW -> "Confirm a reload into WebView"
                                            else -> "Inspect the current page"
                                        }
                                        DrawerItem(
                                            label = "Developer Tools",
                                            subtitle = devToolsSubtitle,
                                            icon = Icons.Default.Code,
                                            color = theme.primary,
                                            enabled = devToolsReady
                                        ) {
                                            scope.launch {
                                                drawerState.close()
                                                requestDevToolsForCurrentTab()
                                            }
                                        }
                                    }
                                }
                                // No "Switch this tab to WebView" item anymore
                                // (removed 2026-11-28, Prince's one-engine
                                // order): every tab runs GeckoView, DevTools
                                // inspects Gecko tabs directly through its
                                // bridge, and no user action can turn a
                                // browsing tab into a second-class WebView
                                // tab ever again.
                                item {
                                    DrawerItem(label = "Bookmarks Manager", icon = Icons.Default.Bookmark, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showBookmarks = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Browsing History", icon = Icons.Default.History, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showHistory = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Downloads Center", icon = Icons.Default.Download, color = Color.LightGray) {
                                        scope.launch {
                                            drawerState.close()
                                            showDownloads = true
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Settings Dashboard", icon = Icons.Default.Settings, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showSettings = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Quick Toggles", icon = Icons.Default.Tune, color = Color(0xFF00FF00)) {
                                        scope.launch { drawerState.close(); showQuickTogglesDialog = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Incognito / Private Mode", icon = Icons.Default.Security, color = Color(0xFFFF9800)) {
                                        scope.launch {
                                            drawerState.close()
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Private mode is not available in GeckoView tabs. Switch this tab to WebView first.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                currentTab.isIncognito = !currentTab.isIncognito
                                                Toast.makeText(this@MainActivity, "Incognito Mode is now " + (if(currentTab.isIncognito) "Enabled" else "Disabled"), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }

                                item { DrawerCategoryHeader(title = "Media Players & Tools") }
                                item {
                                    DrawerItem(label = "Device Music Player", icon = Icons.Default.MusicNote, color = Color(0xFFEC4899)) {
                                        scope.launch { drawerState.close(); showMusicDetails = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Click Cinema (Video)", icon = Icons.Default.PlayArrow, color = Color(0xFF3EE7B0)) {
                                        scope.launch { drawerState.close(); showVideoDetails = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Document Reader (PDF)", icon = Icons.Default.PictureAsPdf, color = Color(0xFFEF5350)) {
                                        scope.launch { drawerState.close(); showPdfDetails = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Image Gallery", icon = Icons.Default.Image, color = Color(0xFFFFA726)) {
                                        scope.launch { drawerState.close(); showImageDetails = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Camera Capture", icon = Icons.Default.CameraAlt, color = Color(0xFF60A5FA)) {
                                        scope.launch {
                                            drawerState.close()
                                            val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                                            try {
                                                startActivity(intent)
                                            } catch (e: Exception) {
                                                Toast.makeText(this@MainActivity, "No camera app found on this device.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Import from PowerCut Editor", icon = Icons.Default.VideoFile, color = Color(0xFFFF5722)) {
                                        scope.launch {
                                            drawerState.close()
                                            requestStoragePermissions()
                                            importFromPowerCut()
                                        }
                                    }
                                }

                                item { DrawerCategoryHeader(title = "Power & Performance Utilities") }
                                item {
                                    DrawerItem(label = "RAM Booster & Optimizer", icon = Icons.Default.Speed, color = Color(0xFF34D399)) {
                                        scope.launch {
                                            drawerState.close()
                                            val before = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
                                            System.gc()
                                            val after = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
                                            val reclaimed = maxOf(0L, (before - after) / (1024 * 1024))
                                            Toast.makeText(this@MainActivity, "RAM Boosted! Reclaimed $reclaimed MB of active heap memory.", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Clean Browser Cache", icon = Icons.Default.Delete, color = Color(0xFFF87171)) {
                                        scope.launch {
                                            drawerState.close()
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Per-category Gecko cache clearing is unavailable; use Clear all current mode data.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                currentTab.webView?.clearCache(true)
                                                Toast.makeText(this@MainActivity, "Browser cache purged successfully.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Clear Web Cookies", icon = Icons.Default.Cookie, color = Color(0xFFF59E0B)) {
                                        scope.launch {
                                            drawerState.close()
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Per-category Gecko cookie clearing is unavailable; use Clear all current mode data.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                                                Toast.makeText(this@MainActivity, "All persistent WebView cookies cleared.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Force Reload Page", icon = Icons.Default.Refresh, color = Color(0xFF60A5FA)) {
                                        scope.launch {
                                            drawerState.close()
                                            currentTab.browserSession?.reload()
                                            Toast.makeText(this@MainActivity, "Forcing page reload...", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Auto-Scroll Web Page", icon = Icons.Default.KeyboardDoubleArrowDown, color = Color(0xFFA78BFA)) {
                                        scope.launch {
                                            drawerState.close()
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                                Toast.makeText(this@MainActivity, "Auto-scroll is not available in Gecko tabs yet.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                currentTab.webView?.evaluateJavascript(
                                                    "var scrollInterval = setInterval(function() { window.scrollBy(0, 2); }, 30);", null
                                                )
                                                Toast.makeText(this@MainActivity, "Continuous Auto-Scroll Active. Click address bar to focus.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Find in Page Tool", icon = Icons.Default.Search, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showFindInPageDialog = true }
                                    }
                                }
                                item {
                                    // Per-site wide-layout toggle (persisted per host).
                                    val pageHost = try {
                                        android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                                    } catch (e: Exception) { "" }
                                    val isWideLayoutForSite = DesktopLayoutPolicy.enabledForHost(
                                        pageHost, desktopOverrides, activeMode,
                                        forceDesktopMode, effectiveDesktopDefault
                                    )
                                    DrawerItem(
                                        label = if (isWideLayoutForSite) "Wide layout: ON (this site)" else "Wide layout (this site)",
                                        icon = Icons.Default.DesktopWindows,
                                        color = theme.secondary
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            if (pageHost.isEmpty() || currentTab.url == "about:blank") {
                                                Toast.makeText(this@MainActivity, "Open a page first.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                persistDesktopOverride(pageHost, !isWideLayoutForSite)
                                                val nextWideLayout = DesktopLayoutPolicy.enabledForHost(
                                                    pageHost, liveDesktopOverrides, activeMode,
                                                    forceDesktopMode, effectiveDesktopDefault
                                                )
                                                applyWideLayoutToTab(currentTab, nextWideLayout)
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    if (nextWideLayout) "Wide layout enabled for $pageHost"
                                                    else "Mobile layout restored for $pageHost",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Share This Page", icon = Icons.Default.Share, color = Color(0xFF34D399)) {
                                        scope.launch {
                                            drawerState.close()
                                            val url = currentTab.url
                                            if (url == "about:blank") {
                                                Toast.makeText(this@MainActivity, "Nothing to share yet.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, currentTab.title)
                                                    putExtra(Intent.EXTRA_TEXT, "${currentTab.title}\n$url")
                                                }
                                                startActivity(Intent.createChooser(share, "Share page via"))
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Copy Page Link", icon = Icons.Default.ContentCopy, color = Color(0xFFFBBF24)) {
                                        scope.launch {
                                            drawerState.close()
                                            val url = currentTab.url
                                            if (url == "about:blank") {
                                                Toast.makeText(this@MainActivity, "Nothing to copy yet.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Click Browser link", url))
                                                Toast.makeText(this@MainActivity, "Link copied", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = if (immersiveMode) "Exit Fullscreen View" else "Fullscreen View",
                                        icon = Icons.Default.Fullscreen,
                                        color = Color(0xFFA78BFA)
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            immersiveMode = !immersiveMode
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Translate Web Page", icon = Icons.Default.Translate, color = Color(0xFF3B82F6)) {
                                        scope.launch {
                                            drawerState.close()
                                            val currentUrl = currentTab.url
                                            if (currentUrl != "about:blank" && currentUrl.startsWith("http")) {
                                                // On-device ML Kit translation sheet.
                                                showTranslateSheet = true
                                            } else {
                                                Toast.makeText(this@MainActivity, "Please load a web page first to translate.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Read Text Aloud (TTS)", icon = Icons.Default.RecordVoiceOver, color = Color(0xFFF43F5E)) {
                                        scope.launch {
                                            drawerState.close()
                                            val wv = currentTab.webView
                                            if (wv == null || currentTab.url == "about:blank") {
                                                Toast.makeText(this@MainActivity, "Load a web page first.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                wv.evaluateJavascript(
                                                    "(function(){return document.body ? document.body.innerText.slice(0,1500) : ''})()"
                                                ) { result ->
                                                    val text = result
                                                        ?.removeSurrounding("\"")
                                                        ?.replace("\\n", " ")
                                                        ?.replace("\\\"", "\"")
                                                        ?.trim()
                                                        .orEmpty()
                                                    if (text.isBlank()) {
                                                        Toast.makeText(this@MainActivity, "No readable text on this page.", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        speakOutLoud(text)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Print / PDF Generator", icon = Icons.Default.Print, color = Color(0xFF94A3B8)) {
                                        scope.launch {
                                            drawerState.close()
                                            val printManager = getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
                                            val adapter = currentTab.webView?.createPrintDocumentAdapter("Click Browser Print Job")
                                            if (printManager != null && adapter != null) {
                                                printManager.print("Click Browser Document", adapter, android.print.PrintAttributes.Builder().build())
                                            } else {
                                                Toast.makeText(this@MainActivity, "Printing simulated or failed.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }

                                item { DrawerCategoryHeader(title = "WebView Settings Control") }
                                item {
                                    DrawerItem(label = "Toggle AdBlocker Guard", icon = Icons.Default.Shield, color = Color(0xFFEF4444)) {
                                        scope.launch {
                                            drawerState.close()
                                            adBlockerEnabled = !adBlockerEnabled
                                            Toast.makeText(this@MainActivity, "AdBlocker " + (if(adBlockerEnabled) "ENABLED" else "DISABLED"), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(
                                        label = "HTTPS Mode: ${httpsMode.replaceFirstChar { it.uppercase() }}",
                                        icon = Icons.Default.Lock, color = Color(0xFF34D399)
                                    ) {
                                        scope.launch {
                                            drawerState.close()
                                            // Cycle Off -> Standard -> Strict -> Off.
                                            httpsMode = when (httpsMode) {
                                                "standard" -> "strict"
                                                "strict" -> "off"
                                                else -> "standard"
                                            }
                                            dataStore.edit { prefs -> prefs[AppSettings.HTTPS_MODE] = httpsMode }
                                            currentTab.webView?.let {
                                                applyPrivacyToggles(it, httpsMode, forceNightModeWebsites, dataSaverEnabled)
                                            }
                                            val hint = when (httpsMode) {
                                                "strict" -> " — plain-http pages are BLOCKED"
                                                "off" -> " — http allowed"
                                                else -> " — http upgrades to https"
                                            }
                                            Toast.makeText(
                                                this@MainActivity,
                                                "HTTPS Mode: ${httpsMode.uppercase()}$hint",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Toggle JavaScript Engine", icon = Icons.Default.Code, color = Color(0xFFFBBF24)) {
                                        scope.launch {
                                            drawerState.close()
                                            javaScriptEnabledGlobal = !javaScriptEnabledGlobal
                                            currentTab.webView?.settings?.javaScriptEnabled = javaScriptEnabledGlobal
                                            Toast.makeText(this@MainActivity, "JS Engine execution is " + (if(javaScriptEnabledGlobal) "ENABLED" else "DISABLED"), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Toggle Block Image Loading", icon = Icons.Default.ImageNotSupported, color = Color(0xFF94A3B8)) {
                                        scope.launch {
                                            drawerState.close()
                                            val isBlocked = currentTab.webView?.settings?.blockNetworkImage == true
                                            currentTab.webView?.settings?.blockNetworkImage = !isBlocked
                                            Toast.makeText(this@MainActivity, "Bandwidth Saver (Block Images): " + (if(!isBlocked) "ENABLED" else "DISABLED"), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Font Size: Text Size", icon = Icons.Default.ZoomIn, color = Color(0xFFA78BFA)) {
                                        scope.launch {
                                            drawerState.close()
                                            sheetScale = com.click.browser.engine.TextScaleStore.clamp(
                                                currentTab.webView?.settings?.textZoom ?: liveGlobalTextScale
                                            )
                                            showTextScaleSheet = true
                                        }
                                    }
                                }

                                item { DrawerCategoryHeader(title = "DevTools & Console Options") }
                                item {
                                    DrawerItem(label = "Toggle DevTools Overlay", icon = Icons.Default.Layers, color = Color(0xFF818CF8)) {
                                        scope.launch {
                                            drawerState.close()
                                            showDebugOverlay = !showDebugOverlay
                                            Toast.makeText(this@MainActivity, "Live Diagnostics Overlay " + (if(showDebugOverlay) "ENABLED" else "DISABLED"), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Read-only DOM Snapshot", icon = Icons.Default.ManageSearch, color = Color(0xFFF472B6)) {
                                        openDevToolsTab(0)
                                    }
                                }
                                item {
                                    DrawerItem(label = "Live Network Traffic Monitor", icon = Icons.Default.NetworkCheck, color = Color(0xFF60A5FA)) {
                                        openDevToolsTab(2)
                                    }
                                }
                                item {
                                    DrawerItem(label = "Page Resources", icon = Icons.Default.OfflineShare, color = Color(0xFFFBBF24)) {
                                        openDevToolsTab(3)
                                    }
                                }

                                item { DrawerCategoryHeader(title = "AI & Privacy Guards") }
                                item {
                                    DrawerItem(label = "AI Chat Assistant", icon = Icons.Default.AutoAwesome, color = Color(0xFF4FC3FF)) {
                                        scope.launch {
                                            drawerState.close()
                                            // Tampered/repackaged copy: warn instead of opening AI chat.
                                            if (tamperBlocked) showTamperDialog = true else showAiChat = true
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Privacy Guards", icon = Icons.Default.Shield, color = Color(0xFF34D399)) {
                                        scope.launch { drawerState.close(); showPrivacyGuards = true }
                                    }
                                }
                                item { DrawerCategoryHeader(title = "About & System Info") }
                                item {
                                    DrawerItem(label = "System Diagnostic Benchmark", icon = Icons.Default.Dns, color = Color(0xFF60A5FA)) {
                                        scope.launch {
                                            drawerState.close()
                                            val totalHeap = Runtime.getRuntime().totalMemory() / (1024 * 1024)
                                            val freeHeap = Runtime.getRuntime().freeMemory() / (1024 * 1024)
                                            Toast.makeText(this@MainActivity, "Benchmark Core: Total Heap: ${totalHeap}MB | Free: ${freeHeap}MB | Threads Active: " + Thread.activeCount(), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Team PK AI Credits", icon = Icons.Default.Group, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showAboutApp = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Privacy & Security Policy", icon = Icons.Default.Security, color = Color.LightGray) {
                                        scope.launch { drawerState.close(); showPrivacyPolicy = true }
                                    }
                                }
                                item {
                                    DrawerItem(label = "Check Updates & Version", icon = Icons.Default.Tag, color = Color.Gray) {
                                        scope.launch {
                                            drawerState.close()
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Click Browser v${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE} build)",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                                item {
                                    DrawerItem(label = "UI Builder: Prince Laghari", icon = Icons.Default.Brush, color = Color(0xFF00FF00)) {
                                        scope.launch {
                                            drawerState.close()
                                            Toast.makeText(this@MainActivity, "UI Design Built By: Prince Laghari", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        // Edge-to-edge (API 35+ enforced): respect system bars so no
                        // chrome is hidden behind the status/navigation bars.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {

                            // Immersive Fullscreen WebView setup: if loaded, hide overlays for full screen coverage!
                            val showOverlays = currentTab.url == "about:blank"
                            // Prince's full-screen web rule (14 Nov 2026): while a
                            // real web page is showing there is NO bottom bar over
                            // or under it — the website gets the full screen. The
                            // old Menu - Home - Tabs - More browse bar is removed
                            // from web pages for good; the home dashboard keeps
                            // its own ClickBottomNav. This flag now only tracks
                            // the browsing surface for the optional bottom
                            // address bar (an opt-in experimental flag).
                            val showBrowseBottomChrome = !showOverlays && !immersiveMode && !videoFullscreenActive

                            // Manual immersive mode and site video fullscreen both hide system bars.
                            LaunchedEffect(immersiveMode, videoFullscreenActive) {
                                val controller = WindowInsetsControllerCompat(window, window.decorView)
                                if (immersiveMode || videoFullscreenActive) {
                                    controller.hide(WindowInsetsCompat.Type.systemBars())
                                    controller.systemBarsBehavior =
                                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                } else {
                                    controller.show(WindowInsetsCompat.Type.systemBars())
                                }
                            }

                            // Bottom-address-bar flag: the bar renders below the page.
                            // Defined at this outer scope so both top and bottom
                            // call sites can see it.
                            //
                            // Browse-surface polish: toolbar auto-hides on scroll-down /
                            // reveals on scroll-up (event-driven, battery-safe), thin
                            // page-load progress bar, one-shot theme crossfade.
                            var toolbarVisible by remember { mutableStateOf(true) }
                            // Browsing bottom bar's Search button bumps this to
                            // pull focus into the address field (Mises-style
                            // bottom options, Prince, 30 Nov 2026); the bar
                            // consumes it back to 0 once focus lands.
                            var addressBarFocusRequest by remember { mutableStateOf(0) }
                            // Keep page content clear of any bottom chrome; reserve
                            // room for the bottom address bar only while it is shown.
                            // With the browse bottom bar gone, the only bottom
                            // chrome that can still sit over a web page is the
                            // opt-in bottom address bar — reserve exactly its
                            // height while visible, nothing otherwise, so the
                            // WebView truly fills the screen.
                            val browseBottomNavInset = browseBottomChromeInsetDp(
                                bottomAddressBarEnabled = flagsUi.bottomAddressBar &&
                                    activeMode != BrowserMode.SIMPLE &&
                                    showBrowseBottomChrome,
                                toolbarVisible = toolbarVisible
                            ).dp
                            // Toolbar show/hide with scroll HYSTERESIS (Prince's
                            // professional-browser round, 2026-11-28): the old
                            // ±8px instant toggle flickered on every reading
                            // scroll. Now the bar hides only after ~140px of
                            // accumulated downward scroll and returns after
                            // ~60px upward; a direction change resets the
                            // accumulator so a deliberate reverse flick counts
                            // at once. This is how the big browsers feel calm.
                            val toolbarScrollConnection = remember {
                                object : NestedScrollConnection {
                                    private var accumulatedY = 0f
                                    override fun onPreScroll(
                                        available: Offset,
                                        source: NestedScrollSource
                                    ): Offset {
                                        val dy = available.y
                                        if ((dy > 0f && accumulatedY < 0f) ||
                                            (dy < 0f && accumulatedY > 0f)
                                        ) {
                                            accumulatedY = 0f
                                        }
                                        accumulatedY += dy
                                        // Compose nested-scroll sign: dy > 0 is
                                        // scrolling DOWN the page (content moving
                                        // up), dy < 0 is scrolling back UP. Hide
                                        // after ~140px down, reveal after ~60px up.
                                        if (accumulatedY > 140f) {
                                            toolbarVisible = false
                                            accumulatedY = 0f
                                        } else if (accumulatedY < -60f) {
                                            toolbarVisible = true
                                            accumulatedY = 0f
                                        }
                                        return Offset.Zero
                                    }
                                }
                            }
                            // New page → reveal the compact top bar; page scrolling can still hide it.
                            LaunchedEffect(currentTab.url) { toolbarVisible = true }

                            // The old periodic privacy-status popup (a glass card
                            // fading in over the page every ~18s) is REMOVED
                            // (Prince's professional-browser round, 2026-11-28):
                            // no professional browser interrupts reading on a
                            // timer. Protection status now lives in the toolbar
                            // shield and on the home page stats strip only.

                            fun canReloadCurrentTab(): Boolean =
                                currentTab.engine != BrowserTabEngine.GECKOVIEW ||
                                    currentTab.geckoNavigationFailure == null ||
                                    currentTab.geckoNavigationFailure?.retryUrl != null

                            fun reloadCurrentTab() {
                                val failure = currentTab.geckoNavigationFailure
                                if (currentTab.engine == BrowserTabEngine.GECKOVIEW && failure != null) {
                                    failure.retryUrl?.let { retryUrl ->
                                        currentTab.geckoNavigationFailure = null
                                        currentTab.browserSession?.loadUrl(retryUrl)
                                    }
                                } else {
                                    currentTab.browserSession?.reload()
                                }
                            }

                            fun stopCurrentTabLoading() {
                                val stopResult = runCatching {
                                    currentTab.browserSession?.stopLoading()
                                }
                                if (stopResult.isSuccess) {
                                    refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                        refreshingTabIds,
                                        completedTabId = currentTab.id,
                                        isCurrentNavigation = true
                                    )
                                    currentTab.isPageLoading = false
                                    if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                        if (!currentTab.hasCommittedContent) {
                                            currentTab.geckoNavigationFailure = geckoNavigationStopOutcome(
                                                success = false,
                                                failedUrl = currentTab.url,
                                                safeRetryUrl = null,
                                                wasCancelled = true
                                            ).failure
                                        }
                                    } else {
                                        currentTab.webViewNavigationStopRecovery =
                                            com.click.browser.engine.shouldShowWebViewStopRecovery(
                                                hasCommittedContent = currentTab.hasCommittedContent,
                                                url = currentTab.url
                                            )
                                        if (!currentTab.webViewNavigationStopRecovery) {
                                            currentTab.hasCommittedContent = true
                                        }
                                    }
                                    currentTab.loadProgress = 0
                                } else {
                                    stopResult.exceptionOrNull()?.let { error ->
                                        android.util.Log.w(
                                            "BrowserNavigation",
                                            "Browser stop-loading request failed",
                                            error
                                        )
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Couldn't stop loading. Try again or close the tab.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }

                            @Composable
                            fun BrowseTopBarBlock(showAddressBar: Boolean = true) {
                                val showExtensionButton = currentTab.engine == BrowserTabEngine.GECKOVIEW &&
                                    !currentTab.isIncognito && !showOverlays
                                Column {
                                    // Prince's top-bar rule (restated 13 Nov,
                                    // applies to ALL four modes): the top shows
                                    // ONLY the thin address-bar strip — no tab
                                    // strip, no bookmarks bar, no extra header.
                                    // Tabs live behind the Tabs button / tab
                                    // switcher in every mode, Power included
                                    // (this removes the Power tab strip that
                                    // PR #214 kept at the top).
                                    AnimatedVisibility(
                                        visible = showAddressBar && !immersiveMode && toolbarVisible,
                                        enter = androidx.compose.animation.slideInVertically(
                                            animationSpec = androidx.compose.animation.core.tween(200)
                                        ) { -it } + fadeIn(
                                            animationSpec = androidx.compose.animation.core.tween(200)
                                        ),
                                        exit = androidx.compose.animation.slideOutVertically(
                                            animationSpec = androidx.compose.animation.core.tween(200)
                                        ) { -it } + fadeOut(
                                            animationSpec = androidx.compose.animation.core.tween(200)
                                        )
                                    ) {
                                        Crossfade(targetState = theme, label = "topbarTheme") { themed ->
                                            Column {
                                                CompactBrowseBar(
                                                    theme = themed,
                                                    activeMode = activeMode,
                                                    currentUrl = if (showOverlays) "" else currentTab.url,
                                                    isPageLoading = !showOverlays && currentTab.isPageLoading,
                                                    connectionSecurity = ConnectionSecurityPolicy.forPage(
                                                        currentTab.url, currentTab.connectionSecurity
                                                    ),
                                                    searchEngine = currentSearchEngineSetting,
                                                    historyItems = historyItems,
                                                    bookmarks = bookmarkItems,
                                                    remoteSuggestionsEnabled = remoteSuggestionsEnabled,
                                                    canGoBack = !showOverlays && currentTab.canGoBack,
                                                    onBack = { currentTab.browserSession.goBackIfPossible() },
                                                    canGoForward = !showOverlays && currentTab.canGoForward,
                                                    onForward = { currentTab.browserSession.goForwardIfPossible() },
                                                    // Same go-home behaviour as the Back
                                                    // policy's GO_HOME and the error card's
                                                    // Home action (Prince, 15 Nov 2026:
                                                    // Home button in the address bar).
                                                    onHomeClick = {
                                                        val home = homeUrl()
                                                        currentTab.geckoNavigationFailure = null
                                                        currentTab.url = home
                                                        currentTab.browserSession?.loadUrl(home)
                                                    },
                                                    onNavigate = { input ->
                                                        pendingKeyboardDismissTabId = currentTab.id.takeIf {
                                                            currentTab.engine == BrowserTabEngine.WEBVIEW
                                                        }
                                                        dismissBrowserKeyboard()
                                                        val destination = cleanTrackingUrl(formatUrl(input, currentSearchEngineSetting))
                                                        currentTab.url = destination
                                                        currentTab.connectionSecurity = ConnectionSecurityPolicy.checking(destination)
                                                        currentTab.browserSession?.loadUrl(destination)
                                                    },
                                                    onReload = { reloadCurrentTab() },
                                                    canReload = canReloadCurrentTab(),
                                                    onStopLoading = { stopCurrentTabLoading() },
                                                    onNewTab = {
                                                        tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                                                        activeTabIndex = tabs.lastIndex
                                                    },
                                                    onMenuClick = { showBrowserMenu = true },
                                                    onSiteSettingsClick = {
                                                        val host = try {
                                                            android.net.Uri.parse(currentTab.url).host
                                                        } catch (_: Exception) { null }
                                                        if (!host.isNullOrBlank()) showSiteInfoPanel = true
                                                    },
                                                    onSettingsClick = { showSettings = true },
                                                    // 2026 style: sidebar (drawer) accessible from top bar.
                                                    onDrawerClick = { scope.launch { drawerState.open() } },
                                                    onModeChange = { mode ->
                                                        if (activeMode != mode) {
                                                            pendingModeSwitch = mode
                                                        } else {
                                                            Toast.makeText(
                                                                this@MainActivity,
                                                                "Already in ${mode.display().title}",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    tabCount = tabs.size,
                                                    onTabsClick = { showTabsManager = true },
                                                    showDeveloperTools = activeMode == BrowserMode.DEVELOPER,
                                                    onDeveloperToolsClick = { openDevToolsTab(1) },
                                                    showExtensionButton = showExtensionButton,
                                                    onAddonsClick = { requestExtensionsForTab(currentTab) },
                                                    extensionActions = if (showExtensionButton) {
                                                        geckoTabActionsState.value[currentTab.id].orEmpty().take(2).map { action ->
                                                            com.click.browser.ui.screens.ToolbarExtensionAction(
                                                                extensionId = action.extensionId,
                                                                label = action.label,
                                                                iconAssetPath = PreinstalledExtensions.entry(action.extensionId)?.iconAssetPath
                                                            )
                                                        }
                                                    } else emptyList(),
                                                    onExtensionActionClick = { extensionId ->
                                                        val tab = currentTab
                                                        val action = geckoTabActionsState.value[tab.id]
                                                            .orEmpty()
                                                            .firstOrNull { it.extensionId == extensionId }
                                                        if (tab.engine != BrowserTabEngine.GECKOVIEW || tab.isIncognito ||
                                                            action == null || normalTabExtensionRouter?.clickAction(tab.id, action, tab.url) !=
                                                            NormalTabActionDispatchResult.REQUESTED
                                                        ) {
                                                            Toast.makeText(
                                                                this@MainActivity,
                                                                "This add-on action is unavailable on the active regular tab.",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    onSearchEngineClick = { showSearchEnginePicker = true },
                                                    // Extension pages show the add-on's name in the
                                                    // bar instead of the raw moz-extension:// URL.
                                                    pageLabel = if (currentTab.url.startsWith("moz-extension://")) {
                                                        currentTab.title.removeSuffix(" Options").trim()
                                                            .ifBlank { "Extension" }
                                                    } else null,
                                                    focusRequest = addressBarFocusRequest,
                                                    onFocusRequestConsumed = { addressBarFocusRequest = 0 }
                                                )
                                                // Thin page-load progress indicator — visible for the
                                                // entire load like Chrome's bar: a determinate fill once
                                                // the engine reports a percentage, an animated
                                                // indeterminate bar before that (progress still 0), so a
                                                // loading page never looks like a silent blank screen.
                                                val progress = currentTab.loadProgress
                                                // B3 premium polish: glide the determinate
                                                // fill between engine progress reports
                                                // instead of jumping step to step. A new
                                                // load (target below the current fill)
                                                // snaps instantly — never glide backwards.
                                                val loadProgressAnimatable = remember(currentTab.id) {
                                                    androidx.compose.animation.core.Animatable(0f)
                                                }
                                                LaunchedEffect(currentTab.id, progress) {
                                                    val target = progress / 100f
                                                    if (target < loadProgressAnimatable.value) {
                                                        loadProgressAnimatable.snapTo(target)
                                                    } else {
                                                        loadProgressAnimatable.animateTo(
                                                            target,
                                                            androidx.compose.animation.core.tween(durationMillis = 300)
                                                        )
                                                    }
                                                }
                                                val animatedLoadProgress = loadProgressAnimatable.value
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = currentTab.isPageLoading || progress in 1..99,
                                                    enter = fadeIn(),
                                                    exit = fadeOut()
                                                ) {
                                                    if (progress in 1..99) {
                                                        LinearProgressIndicator(
                                                            progress = { animatedLoadProgress },
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(2.5.dp),
                                                            color = themed.primary,
                                                            trackColor = themed.topBarBg
                                                        )
                                                    } else {
                                                        LinearProgressIndicator(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(2.5.dp),
                                                            color = themed.primary,
                                                            trackColor = themed.topBarBg
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            /**
                             * The four-mode dashboard (home) branch of the main content
                             * container, extracted from the onCreate composition: the full
                             * inline tree pushed one onCreate lambda past the JVM 64 KB
                             * method limit (MethodTooLargeException).
                             */
                            @Composable
                            fun HomeDashboardContent() {
                                // B3 premium polish: switching modes crossfades
                                // between the per-mode dashboards — each rendered
                                // with its own palette — instead of hard-cutting.
                                androidx.compose.animation.Crossfade(
                                    targetState = activeMode,
                                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
                                    label = "homeModeCrossfade"
                                ) { mode ->
                                    val modeTheme = remember(mode, lightThemeVariant, darkActive) {
                                        ModeThemes.forMode(mode, dark = darkActive, lightVariant = lightThemeVariant)
                                    }
                                    // Overhauled premium dashboard home page
                                    ClickHomeScreen(
                                        theme = modeTheme,
                                        activeMode = mode,
                                    searchEngine = currentSearchEngineSetting,
                                    adBlockStatusLabel = adBlockStatus.label,
                                    adBlockStatusActive = adBlockStatus.active,
                                    homeNewsFeedEnabled = homeNewsFeedEnabled,
                                    onHomeNewsFeedEnabledChange = { enabled ->
                                        setHomeNewsFeedEnabled(enabled)
                                    },
                                    wallpaperUri = wallpaperUri,
                                    profileName = userProfileName,
                                    profilePhotoUri = userProfilePhotoUri,
                                    historyItems = historyItems,
                                                    bookmarks = bookmarkItems,
                                    shieldActive = shieldActive,
                                    onV9ShieldClick = { showV9Shield = true },
                                    onShieldToggle = { toggleDnsShield() },
                                    onGamesClick = { showClickPage = "games" },
                                    onNavigate = { input ->
                                        pendingKeyboardDismissTabId = currentTab.id.takeIf {
                                            currentTab.engine == BrowserTabEngine.WEBVIEW
                                        }
                                        dismissBrowserKeyboard()
                                        val destination = cleanTrackingUrl(formatUrl(input, currentSearchEngineSetting))
                                        currentTab.url = destination
                                        currentTab.browserSession?.loadUrl(destination)
                                    },
                                    onOpenAiChat = {
                                        if (tamperBlocked) showTamperDialog = true else showAiChat = true
                                    },
                                    onTranslate = { handleFeature(FeatureId.TRANSLATE) },
                                    onReaderMode = { handleFeature(FeatureId.READER) },
                                    onProfileClick = { showProfileEditor = true },
                                    recentlyClosedTabs = RecentlyClosedTabs.list(activeMode),
                                    onReopenRecentTab = { reopenClosedTab(it) },
                                    tabCount = tabs.size,
                                    onOpenDownloads = { showDownloads = true },
                                    onOpenDevToolsTab = { tab -> openDevToolsTab(tab) },
                                    onOpenCookieManager = { showCookieManager = true },
                                    onOpenPrivacyGuards = { showPrivacyGuards = true },
                                    onOpenDiagnostics = { showClickDiagnostics = true },
                                    onSearchEngineClick = { showSearchEnginePicker = true },
                                    onQrScanClick = {
                                        if (ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                android.Manifest.permission.CAMERA
                                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                        ) {
                                            showQrScanner = true
                                        } else {
                                            cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
                                        }
                                    },
                                    remoteSuggestionsEnabled = remoteSuggestionsEnabled
                                    )
                                    if (showProfileEditor) {
                                        com.click.browser.ui.screens.ProfileEditorDialog(
                                            theme = modeTheme,
                                            initialName = userProfileName,
                                            initialPhotoUri = userProfilePhotoUri,
                                            onDismiss = { showProfileEditor = false },
                                            onSave = { name, photoUri ->
                                                userProfileName = name
                                                userProfilePhotoUri = photoUri
                                                showProfileEditor = false
                                                scope.launch {
                                                    dataStore.edit { prefs ->
                                                        prefs[AppSettings.USER_PROFILE_NAME] = name
                                                        if (photoUri == null) {
                                                            prefs.remove(AppSettings.USER_PROFILE_PHOTO_URI)
                                                        } else {
                                                            prefs[AppSettings.USER_PROFILE_PHOTO_URI] = photoUri
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            /**
                             * The web-page branch of the main content container (pull-to-
                             * refresh wrapper, page transitions, the Gecko/WebView session
                             * view and its failure/recovery UI, plus the page-only overlay
                             * sections), extracted from the onCreate composition for the
                             * same 64 KB method-limit reason as [HomeDashboardContent].
                             * BoxScope receiver: the floating overlay aligns itself inside
                             * the container Box.
                             */
                            @Composable
                            fun BoxScope.WebPageContent() {
                                    // Pull-to-refresh flag: when off, the page renders
                                    // without the PullToRefreshBox wrapper at all.
                                    @Composable
                                    fun RefreshablePage(content: @Composable () -> Unit) {
                                        val refreshAvailable = currentTab.browserSession != null &&
                                            pullToRefreshGetUrl(currentTab.url) != null
                                        if (flagsUi.pullToRefreshEnabled && refreshAvailable) {
                                            // Start a fresh HTTP(S) GET; do not replay a prior form POST body.
                                            // Nested-scroll aware: only triggers at the top of the page.
                                            PullToRefreshBox(
                                                isRefreshing = currentTab.id in refreshingTabIds,
                                                onRefresh = {
                                                    val refreshTab = tabs.getOrNull(activeTabIndex) ?: currentTab
                                                    var refreshDispatchAccepted = false
                                                    try {
                                                        refreshDispatchAccepted = startPullToRefresh(
                                                            navigation = refreshTab.browserSession,
                                                            currentUrl = refreshTab.url
                                                        ) {
                                                            refreshingTabIds = refreshingTabIds + refreshTab.id
                                                        }
                                                    } finally {
                                                        if (!refreshDispatchAccepted) {
                                                            refreshingTabIds = refreshingTabIds - refreshTab.id
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                content()
                                            }
                                        } else {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                content()
                                            }
                                        }
                                    }
                                    RefreshablePage {
                                    // Adaptive Layout Frame to mimic Laptop / Tablet viewports cleanly
                                    val emulatorWidthModifier = when (deviceEmulatorMode) {
                                        "Tablet" -> Modifier.fillMaxHeight().width(768.dp)
                                        "Desktop" -> Modifier.fillMaxHeight().width(1024.dp)
                                        else -> Modifier.fillMaxSize()
                                    }

                                    // Page transition: subtle fade + slide on every
                                    // navigation start (see PageTransitionWrapper).
                                    PageTransitionWrapper(
                                        tick = pageTransitionTick,
                                        animationsEnabled = flagsUi.tabAnimations
                                    ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        key(currentTab.id, currentTab.engine, browserSessionGeneration) {
                                            AndroidView(
                                                modifier = emulatorWidthModifier,
                                                factory = { ctx ->
                                                    val existingSession = currentTab.browserSession
                                                    if (existingSession != null) {
                                                        existingSession.detachFromParent()
                                                        existingSession.view
                                                    } else if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                                        geckoContextIdsUsedInActivity +=
                                                            currentTab.pendingGeckoSession?.settings?.contextId
                                                                ?: geckoContextIdFor(activeMode)
                                                        val tabId = currentTab.id
                                                        var createdGeckoSession: GeckoBrowserTabSession? = null
                                                        val geckoSession = GeckoBrowserTabSession(
                                                            context = ctx,
                                                            selectionActivity = this@MainActivity,
                                                            runtime = ExtensionBrowserRuntime.get(applicationContext),
                                                            tabId = tabId,
                                                            isIncognito = currentTab.isIncognito,
                                                            mode = activeMode,
                                                            initialUrl = currentTab.url,
                                                            initialSessionState = currentTab.geckoSessionState,
                                                            extensionRouter = if (currentTab.isIncognito) null else normalTabExtensionRouter(),
                                                            onWebsiteMicrophoneRequest = { requestTabId, origin, grant, reject ->
                                                                runOnUiThread {
                                                                    permissionHandler.handleWebsiteMicrophoneRequest(
                                                                        tab = tabs.firstOrNull { it.id == requestTabId },
                                                                        requestedOrigin = origin,
                                                                        grant = grant,
                                                                        reject = reject
                                                                    )
                                                                }
                                                            },
                                                            initialGeckoSession = currentTab.takePendingGeckoSession(),
                                                            initialLoadIsRestore = currentTab.firstLoadIsRestore,
                                                            initiallySelected = true,
                                                            initiallyResumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                                                            navigationTarget = navigation@{ requestedUrl ->
                                                                var targetUrl = cleanTrackingUrl(requestedUrl)
                                                                if (targetUrl == "about:blank") return@navigation targetUrl
                                                                val approvedOptionsBase = approvedExtensionOptionsBasesByTab[tabId]
                                                                if (approvedOptionsBase != null &&
                                                                    ExtensionInstallPolicy.isSafeExtensionOptionsNavigation(
                                                                        approvedOptionsBase,
                                                                        targetUrl
                                                                    )
                                                                ) return@navigation targetUrl
                                                                ClickInternalPages.interceptNavigation(targetUrl)?.let { pageKey ->
                                                                    showClickPage = pageKey
                                                                    return@navigation null
                                                                }
                                                                // Website sign-in/OAuth pages stay in this Click tab
                                                                // (Prince, 2026-11-10): no Custom Tab / Chrome handoff.
                                                                // App-scheme destinations (tiktok://, intent://, …)
                                                                // never reach this gate: ExternalSchemePolicy
                                                                // offers them to the installed app first (1.8.6).
                                                                // What still lands here is only a destination no
                                                                // app could take, or a scheme that must never
                                                                // leave the browser — both stay denied.
                                                                if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
                                                                    return@navigation null
                                                                }
                                                                if (targetUrl.startsWith("http://")) {
                                                                    val host = hostOfUrl(targetUrl)
                                                                    if (!isIpAddress(host)) {
                                                                        when (liveHttpsMode) {
                                                                            "strict" -> if (!liveHttpsStrictExceptions.contains(host)) {
                                                                                return@navigation null
                                                                            }
                                                                            "standard" -> targetUrl = "https://" + targetUrl.removePrefix("http://")
                                                                        }
                                                                    }
                                                                }
                                                                if (liveMode == BrowserMode.HACK) targetUrl = forceDesktopHost(targetUrl)
                                                                // .onion sites (1.8.9 B10): never load directly —
                                                                // they only resolve inside the Tor network. The
                                                                // ACTIVE tab gets the Tor-route sheet; other
                                                                // tabs are simply held.
                                                                if (com.click.browser.engine.OnionRoutingPolicy.isOnionUrl(targetUrl)) {
                                                                    if (tabs.getOrNull(activeTabIndex)?.id == tabId) {
                                                                        onionOfferUrl = targetUrl
                                                                    }
                                                                    return@navigation null
                                                                }
                                                                // Held onion offer is moot once this tab navigates elsewhere.
                                                                if (tabs.getOrNull(activeTabIndex)?.id == tabId) onionOfferUrl = null
                                                                // Direct file detection (Prince, 2026-11-21):
                                                                // a site that serves a file at a plain URL
                                                                // should hand the user a download, not a
                                                                // dead end. Only the ACTIVE tab's navigation
                                                                // is held for the offer — background tabs and
                                                                // restores load normally, no surprise sheets.
                                                                if (tabs.getOrNull(activeTabIndex)?.id == tabId) {
                                                                    when (com.click.browser.engine.DirectDownloadPolicy
                                                                        .navigationAction(targetUrl, directMediaBypassUrl)) {
                                                                        com.click.browser.engine.DirectNavigationAction.OFFER_PDF -> {
                                                                            // Gecko parity with WebView tabs:
                                                                            // same view/download offer sheet.
                                                                            pdfOfferUrl = targetUrl
                                                                            return@navigation null
                                                                        }
                                                                        com.click.browser.engine.DirectNavigationAction.OFFER_MEDIA -> {
                                                                            directMediaOffer =
                                                                                com.click.browser.engine.DirectMediaOffer(
                                                                                    url = targetUrl,
                                                                                    fileName = com.click.browser.engine
                                                                                        .DirectDownloadPolicy.fileNameOf(targetUrl),
                                                                                    tabId = tabId
                                                                                )
                                                                            return@navigation null
                                                                        }
                                                                        com.click.browser.engine.DirectNavigationAction.ALLOW -> Unit
                                                                    }
                                                                    // The one "Open" bypass is consumed by
                                                                    // the navigation it was granted for.
                                                                    if (targetUrl == directMediaBypassUrl) {
                                                                        directMediaBypassUrl = null
                                                                    }
                                                                }
                                                                targetUrl
                                                            },
                                                            wideLayoutForUrl = ::wideLayoutEnabledForUrl,
                                                            onNavigationBlocked = { blockedUrl ->
                                                                val scheme = runCatching {
                                                                    android.net.Uri.parse(blockedUrl).scheme?.lowercase()
                                                                }.getOrNull()
                                                                val message = when {
                                                                    scheme == "http" && liveHttpsMode == "strict" ->
                                                                        "Blocked by the current HTTPS policy."
                                                                    scheme == "http" && liveHttpsMode == "standard" ->
                                                                        "This new window needs a URL adjustment. Open the link in the current tab to apply browser rules."
                                                                    else -> "This destination is not available in the Gecko tab."
                                                                }
                                                                Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                                                            },
                                                            onExternalSchemeRequest = { externalUri, hasGesture ->
                                                                // The confirmation prompt may only
                                                                // appear over the tab the user is
                                                                // actually looking at.
                                                                handleExternalAppHandoff(
                                                                    externalUri,
                                                                    hasGesture,
                                                                    allowPrompt =
                                                                        tabs.getOrNull(activeTabIndex)?.id == tabId
                                                                )
                                                            },
                                                            onNewSession = { uri, childSession ->
                                                                val scheme = runCatching {
                                                                    android.net.Uri.parse(uri).scheme?.lowercase()
                                                                }.getOrNull()
                                                                if (scheme !in setOf("http", "https") && uri != "about:blank") {
                                                                    childSession.close()
                                                                    null
                                                                } else {
                                                                    val childTab = TabItem(
                                                                        url = uri,
                                                                        title = "New Tab",
                                                                        isIncognito = currentTab.isIncognito,
                                                                        initialEngine = BrowserTabEngine.GECKOVIEW,
                                                                        initialGeckoSession = childSession,
                                                                        initialOpenerTabId = tabId
                                                                    )
                                                                    tabs.add(childTab)
                                                                    activeTabIndex = tabs.lastIndex
                                                                    org.mozilla.geckoview.GeckoResult.fromValue(childSession)
                                                                }
                                                            },
                                                            onUrlChanged = { url ->
                                                                tabs.firstOrNull { it.id == tabId }?.let { changedTab ->
                                                                    changedTab.passwordAutofillPromptGuard.onNavigationStarted()
                                                                    // A blank report from a reopened
                                                                    // session must never erase the
                                                                    // tab's real page (Prince's
                                                                    // minimise → return report,
                                                                    // 30 Nov 2026).
                                                                    if (!isSpuriousBlankUrlReport(url, changedTab.url)) {
                                                                        changedTab.url = url
                                                                    }
                                                                }
                                                            },
                                                            onConnectionSecurityChanged = { info ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }
                                                                        ?.connectionSecurity = info
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onTrackersBlockedChanged = { count ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        // Privacy totals (Advanced
                                                                        // Security screen): accumulate
                                                                        // only the positive delta — the
                                                                        // per-tab count resets to 0 at
                                                                        // every navigation start.
                                                                        val delta = count - tab.trackersBlocked
                                                                        tab.trackersBlocked = count
                                                                        if (delta > 0) {
                                                                            val todayKey = java.time.LocalDate.now().toString()
                                                                            if (trackersBlockedDay != todayKey) {
                                                                                trackersBlockedDay = todayKey
                                                                                trackersBlockedToday = 0L
                                                                            }
                                                                            trackersBlockedTotal += delta
                                                                            trackersBlockedToday += delta
                                                                        }
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onSiteTrackingProtectionChanged = { permission ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        tab.siteTrackingPermission = permission
                                                                        tab.trackingProtectionException =
                                                                            permission.value ==
                                                                            org.mozilla.geckoview.GeckoSession.PermissionDelegate
                                                                                .ContentPermission.VALUE_ALLOW
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onTitleChanged = { title ->
                                                                val titledTab = tabs.firstOrNull { it.id == tabId }
                                                                if (titledTab != null) {
                                                                    titledTab.title = title
                                                                    // Page-loaded can record history
                                                                    // before the real title arrives;
                                                                    // backfill it so the entry does
                                                                    // not keep the raw URL as its label.
                                                                    if (title.isNotBlank() && !titledTab.isIncognito) {
                                                                        val loadedUrl = titledTab.url
                                                                        if (loadedUrl.startsWith("http://") ||
                                                                            loadedUrl.startsWith("https://")
                                                                        ) {
                                                                            scope.launch {
                                                                                runCatching {
                                                                                    repository.updateHistoryTitle(loadedUrl, title)
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            onPageLoaded = { url ->
                                                                // First successful page load: the
                                                                // first composite is on screen, so
                                                                // the deferred pre-installed
                                                                // extensions pass may run now
                                                                // without stretching the startup
                                                                // black screen (1.8.5 ANR fix).
                                                                if (preinstalledExtensionsKicked
                                                                        .compareAndSet(false, true)
                                                                ) {
                                                                    PreinstalledExtensions.ensureInstalled(
                                                                        applicationContext
                                                                    )
                                                                }
                                                                val loadedTab = tabs.firstOrNull { it.id == tabId }
                                                                if (loadedTab != null &&
                                                                    (url.startsWith("http://") || url.startsWith("https://"))
                                                                ) {
                                                                    val title = loadedTab.title.ifBlank { url }
                                                                    val isIncognitoTab = loadedTab.isIncognito
                                                                    scope.launch {
                                                                        repository.addHistoryItem(
                                                                            HistoryItem(title, url, System.currentTimeMillis()),
                                                                            isIncognitoTab = isIncognitoTab
                                                                        )
                                                                        // Keep the auto-remove sweep's
                                                                        // last-visit stamps fresh for any
                                                                        // saved permission choice on this host.
                                                                        if (!isIncognitoTab) {
                                                                            runCatching { repository.refreshWebsitePermissionVisit(url) }
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            onSessionStateChanged = { encodedState ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }
                                                                        ?.geckoSessionState = encodedState
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onNavigationStarted = { url, generation ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        if (createdGeckoSession != null && tab.browserSession !== createdGeckoSession) {
                                                                            return@let
                                                                        }
                                                                        if (generation < tab.geckoNavigationGeneration) return@let
                                                                        tab.geckoNavigationGeneration = generation
                                                                        if (!isSpuriousBlankUrlReport(url, tab.url)) {
                                                                            tab.url = url
                                                                        }
                                                                        tab.loadProgress = 0
                                                                        tab.isPageLoading = true
                                                                        tab.hasCommittedContent = false
                                                                        tab.geckoNavigationFailure = null
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onProgressChanged = { progress, generation ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        if (createdGeckoSession != null && tab.browserSession !== createdGeckoSession) {
                                                                            return@let
                                                                        }
                                                                        if (tab.geckoNavigationGeneration != generation || !tab.isPageLoading) {
                                                                            return@let
                                                                        }
                                                                        tab.loadProgress = progress
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onPageFirstContentfulPaint = { generation ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        if (createdGeckoSession != null && tab.browserSession !== createdGeckoSession) {
                                                                            return@let
                                                                        }
                                                                        if (!com.click.browser.engine.shouldCommitGeckoContentOnFirstPaint(
                                                                                activeGeneration = tab.geckoNavigationGeneration,
                                                                                paintedGeneration = generation,
                                                                                isLoading = tab.isPageLoading
                                                                            )
                                                                        ) return@let
                                                                        // Keep navigation progress active, but stop covering
                                                                        // content once Gecko has actually painted the page.
                                                                        tab.hasCommittedContent = true
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onTabPreviewCaptured = { capturedUrl, bitmap ->
                                                                runOnUiThread {
                                                                    val previewTab = tabs.firstOrNull { it.id == tabId }
                                                                    val expectedSession = createdGeckoSession
                                                                    if (expectedSession != null &&
                                                                        previewTab != null &&
                                                                        previewTab.browserSession === expectedSession &&
                                                                        previewTab.engine == BrowserTabEngine.GECKOVIEW &&
                                                                        !previewTab.isIncognito &&
                                                                        previewTab.url == capturedUrl
                                                                    ) {
                                                                        TabThumbnailStore.put(tabId, bitmap)
                                                                        thumbnailVersion++
                                                                    } else {
                                                                        runCatching { bitmap.recycle() }
                                                                    }
                                                                }
                                                            },
                                                            onNavigationStopped = { completion ->
                                                                val update = {
                                                                    tabs.firstOrNull { it.id == tabId }?.let { tab ->
                                                                        if (createdGeckoSession != null && tab.browserSession !== createdGeckoSession) {
                                                                            return@let
                                                                        }
                                                                        val isCurrentCompletion = completion.isCurrent &&
                                                                            tab.geckoNavigationGeneration == completion.generation
                                                                        refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                                                            refreshingTabIds,
                                                                            completedTabId = tab.id,
                                                                            isCurrentNavigation = isCurrentCompletion
                                                                        )
                                                                        if (!isCurrentCompletion) {
                                                                            return@let
                                                                        }
                                                                        val outcome = completion.outcome
                                                                        if (!isSpuriousBlankUrlReport(completion.url, tab.url)) {
                                                                            tab.url = completion.url
                                                                        }
                                                                        tab.isPageLoading = false
                                                                        tab.loadProgress = if (outcome.commitsContent) 100 else 0
                                                                        tab.hasCommittedContent = outcome.commitsContent
                                                                        tab.geckoNavigationFailure = outcome.failure
                                                                    }
                                                                }
                                                                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
                                                                else runOnUiThread { update() }
                                                            },
                                                            onCanGoBackChanged = { canGoBack ->
                                                                tabs.firstOrNull { it.id == tabId }?.canGoBack = canGoBack
                                                            },
                                                            onCanGoForwardChanged = { canGoForward ->
                                                                tabs.firstOrNull { it.id == tabId }?.canGoForward = canGoForward
                                                            },
                                                            onFullscreenChanged = { active ->
                                                                if (tabs.getOrNull(activeTabIndex)?.id == tabId) {
                                                                    videoFullscreenActive = active
                                                                    if (active) {
                                                                        showFeatureMenu = false
                                                                        showBrowserMenu = false
                                                                    }
                                                                    exitFullscreenVideo = if (active) {
                                                                        { createdGeckoSession?.session?.exitFullScreen() }
                                                                    } else null
                                                                }
                                                            },
                                                            onRendererFailure = { event, error ->
                                                                runOnUiThread {
                                                                    val failedTab = tabs.firstOrNull { it.id == tabId }
                                                                    if (failedTab != null) {
                                                                        refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                                                            refreshingTabIds,
                                                                            completedTabId = failedTab.id,
                                                                            isCurrentNavigation = true
                                                                        )
                                                                        failedTab.rendererRecoveryRequired =
                                                                            geckoRendererRecoveryRequired(
                                                                                failedTab.rendererRecoveryRequired,
                                                                                event
                                                                            )
                                                                        failedTab.isPageLoading = false
                                                                        failedTab.loadProgress = 0
                                                                        // A crashed/killed renderer ends any video
                                                                        // fullscreen session without firing the
                                                                        // fullscreen-exit callback. Clear the stale
                                                                        // flag for the visible tab so the system
                                                                        // bars, bottom nav and the "Normal view"
                                                                        // exit cannot stay hidden forever.
                                                                        if (failedTab === tabs.getOrNull(activeTabIndex) && videoFullscreenActive) {
                                                                            videoFullscreenActive = false
                                                                            exitFullscreenVideo = null
                                                                        }
                                                                    }
                                                                    val code = when (event) {
                                                                        GeckoRenderEvent.PROCESS_CRASHED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RENDERER_CRASHED
                                                                        GeckoRenderEvent.PROCESS_KILLED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RENDERER_KILLED
                                                                        GeckoRenderEvent.RECOVERY_FAILED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RECOVERY_FAILED
                                                                        else -> null
                                                                    }
                                                                    if (code != null) {
                                                                        val details = when (event) {
                                                                            GeckoRenderEvent.PROCESS_CRASHED ->
                                                                                "GeckoSession.ContentDelegate.onCrash; automatic recovery exhausted or unavailable; manual retry reopens and restores saved state."
                                                                            GeckoRenderEvent.PROCESS_KILLED ->
                                                                                "GeckoSession.ContentDelegate.onKill; automatic recovery exhausted or unavailable; manual retry reopens and restores saved state."
                                                                            else ->
                                                                                "Session reopen, state restore, or reload failed; bounded exception class/cause and stack frames captured, messages omitted."
                                                                        }
                                                                        recordGeckoRendererDiagnostic(
                                                                            tabId = tabId,
                                                                            url = failedTab?.url,
                                                                            code = code,
                                                                            eventDetails = details,
                                                                            error = error
                                                                        )
                                                                    }
                                                                }
                                                            },
                                                            onRendererRecovery = { event ->
                                                                runOnUiThread {
                                                                    val recoveringTab = tabs.firstOrNull { it.id == tabId }
                                                                    val wasRecoveryRequired =
                                                                        recoveringTab?.rendererRecoveryRequired == true
                                                                    if (recoveringTab != null) {
                                                                        recoveringTab.rendererRecoveryRequired =
                                                                            geckoRendererRecoveryRequired(
                                                                                wasRecoveryRequired,
                                                                                event
                                                                            )
                                                                        if (event == GeckoRenderEvent.FIRST_COMPOSITE) {
                                                                            recoveringTab.awaitingForegroundPaint = false
                                                                        }
                                                                        if (event == GeckoRenderEvent.FIRST_COMPOSITE && wasRecoveryRequired) {
                                                                            recoveringTab.hasCommittedContent = true
                                                                            recoveringTab.isPageLoading = false
                                                                        }
                                                                    }
                                                                    if (event == GeckoRenderEvent.RECOVERY_RETRY_THROTTLED &&
                                                                        tabs.getOrNull(activeTabIndex)?.id == tabId
                                                                    ) {
                                                                        Toast.makeText(
                                                                            this@MainActivity,
                                                                            "Repeated renderer failures. Retry is paused temporarily; use Back or close the tab, or try again later.",
                                                                            Toast.LENGTH_LONG
                                                                        ).show()
                                                                    }
                                                                    val diagnostic = when (event) {
                                                                        GeckoRenderEvent.RECOVERY_STARTED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RECOVERY_STARTED to
                                                                                "Retry requested; reopen the closed GeckoSession, restore saved state, or load the remembered URL."
                                                                        GeckoRenderEvent.RECOVERY_RELOAD_STARTED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RECOVERY_RELOAD_STARTED to
                                                                                "Retry requested on the already-open GeckoSession; a close/open recovery cycle was not needed."
                                                                        GeckoRenderEvent.RECOVERY_RETRY_THROTTLED ->
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RECOVERY_RETRY_THROTTLED to
                                                                                "Retry was withheld after three recent renderer/recovery failures in the rolling 60-second window."
                                                                        GeckoRenderEvent.FIRST_COMPOSITE -> if (wasRecoveryRequired) {
                                                                            com.click.browser.engine.ClickCatLogCode.GECKO_RECOVERY_SUCCEEDED to
                                                                                "GeckoSession.ContentDelegate.onFirstComposite; recovery frame confirmed and overlay cleared."
                                                                        } else null
                                                                        else -> null
                                                                    }
                                                                    if (diagnostic != null) {
                                                                        recordGeckoRendererDiagnostic(
                                                                            tabId = tabId,
                                                                            url = recoveringTab?.url,
                                                                            code = diagnostic.first,
                                                                            eventDetails = diagnostic.second
                                                                        )
                                                                    }
                                                                }
                                                            },
                                                            onExternalResponse = { response ->
                                                                val body = response.body
                                                                val scheme = runCatching {
                                                                    android.net.Uri.parse(response.uri).scheme?.lowercase()
                                                                }.getOrNull()
                                                                if (body == null || response.statusCode !in 200..299 ||
                                                                    (scheme != "http" && scheme != "https")
                                                                ) {
                                                                    runCatching { body?.close() }
                                                                    Toast.makeText(
                                                                        this@MainActivity,
                                                                        "This download response cannot be saved.",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                } else if (liveSiteSettings.forHost(
                                                                        runCatching {
                                                                            android.net.Uri.parse(response.uri).host
                                                                                ?.lowercase().orEmpty()
                                                                        }.getOrDefault("")
                                                                    )?.autoDownloads == false
                                                                ) {
                                                                    // Same per-site "Automatic downloads"
                                                                    // gate the URL download funnel honors —
                                                                    // a blocked site must not slip a file
                                                                    // through the response path either.
                                                                    runCatching { body.close() }
                                                                    Toast.makeText(
                                                                        this@MainActivity,
                                                                        "Downloads are blocked for this site in Site settings",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                } else {
                                                                    response.setReadTimeoutMillis(120_000)
                                                                    val disposition = response.headers.entries
                                                                        .firstOrNull { it.key.equals("content-disposition", true) }
                                                                        ?.value
                                                                    val mimeType = response.headers.entries
                                                                        .firstOrNull { it.key.equals("content-type", true) }
                                                                        ?.value?.substringBefore(';')?.trim()
                                                                    val contentLengthBytes = response.headers.entries
                                                                        .firstOrNull { it.key.equals("content-length", true) }
                                                                        ?.value?.toLongOrNull() ?: -1L
                                                                    val fileName = android.webkit.URLUtil.guessFileName(
                                                                        response.uri, disposition, mimeType
                                                                    )
                                                                    val downloadMode = liveMode
                                                                    val downloadContext = applicationContext
                                                                    val downloadUrl = response.uri
                                                                    val downloadRepository = BrowserRepository(downloadContext)
                                                                    DownloadHelper.enqueueResponseInApplicationScope(
                                                                        context = downloadContext,
                                                                        responseBody = body,
                                                                        url = downloadUrl,
                                                                        fileName = fileName,
                                                                        mimeType = mimeType,
                                                                        mode = downloadMode,
                                                                        totalBytes = contentLengthBytes,
                                                                        onComplete = { saved ->
                                                                            if (saved != null) {
                                                                                downloadRepository.addDownloadItemFor(
                                                                                    downloadMode,
                                                                                    DownloadItem(
                                                                                        saved.fileName,
                                                                                        downloadUrl,
                                                                                        saved.location,
                                                                                        System.currentTimeMillis()
                                                                                    )
                                                                                )
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            },
                                                            onSelectedText = { selection, pageUrl ->
                                                                openSelectedTextForAi(
                                                                    selection = selection,
                                                                    sourceTabId = tabId,
                                                                    sourcePageUrl = pageUrl
                                                                )
                                                            },
                                                            onTranslateSelectedText = { selection, pageUrl ->
                                                                openSelectedTextForTranslation(
                                                                    selection = selection,
                                                                    sourceTabId = tabId,
                                                                    sourcePageUrl = pageUrl
                                                                )
                                                            },
                                                            onLoginSavePrompt = { promptTabId, promptSession, request ->
                                                                val completion = org.mozilla.geckoview.GeckoResult<org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse>()
                                                                val option = request.options.firstOrNull()
                                                                val login = option?.value
                                                                val candidate = login?.let {
                                                                    com.click.browser.engine.geckoLoginSaveCandidate(
                                                                        it.origin, it.username, it.password
                                                                    )
                                                                }
                                                                if (option == null || candidate == null) {
                                                                    org.mozilla.geckoview.GeckoResult.fromValue(request.dismiss())
                                                                } else {
                                                                    scope.launch {
                                                                        val managerEnabled = try {
                                                                            com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity)
                                                                        } catch (_: Exception) { false }
                                                                        val offerTab = tabs.firstOrNull { it.id == promptTabId }
                                                                        val liveSession = offerTab?.browserSession as? GeckoBrowserTabSession
                                                                        val activeRegularTab = offerTab != null &&
                                                                            offerTab.engine == BrowserTabEngine.GECKOVIEW &&
                                                                            !offerTab.isIncognito &&
                                                                            currentTab.id == promptTabId &&
                                                                            tabs.indexOf(offerTab) == activeTabIndex &&
                                                                            liveSession?.session === promptSession
                                                                        val offerAllowed = try {
                                                                            com.click.browser.engine.PasswordManager.saveOfferAllowed(
                                                                                this@MainActivity, candidate.host
                                                                            )
                                                                        } catch (_: Exception) { false }
                                                                        val canOffer = offerAllowed &&
                                                                            com.click.browser.engine.shouldOfferGeckoLoginSave(
                                                                            managerEnabled, activeRegularTab, candidate
                                                                        ) && !showPasswordSaveDialog &&
                                                                            pendingPasswordSave == null &&
                                                                            pendingGeckoPasswordSave == null
                                                                        if (canOffer) {
                                                                            pendingGeckoPasswordSave = PendingGeckoPasswordSaveOffer(
                                                                                tabId = promptTabId,
                                                                                session = promptSession,
                                                                                request = request,
                                                                                option = option,
                                                                                completion = completion,
                                                                                credential = com.click.browser.engine.SavedPassword(
                                                                                    host = candidate.host,
                                                                                    username = candidate.username,
                                                                                    password = candidate.password,
                                                                                    origin = candidate.origin
                                                                                )
                                                                            )
                                                                            showPasswordSaveDialog = true
                                                                        } else {
                                                                            completion.complete(request.dismiss())
                                                                        }
                                                                    }
                                                                    completion
                                                                }
                                                            }
                                                        )
                                                        createdGeckoSession = geckoSession
                                                        currentTab.attachBrowserSession(geckoSession)
                                                        if (!liveBrowserSessions.contains(geckoSession)) {
                                                            liveBrowserSessions.add(geckoSession)
                                                        }
                                                        geckoSession.setSelected(true)
                                                        geckoSession.view
                                                    } else {
                                                        WebView(ctx).apply {
                                                            webViewClient = object : WebViewClient() {
                                                                // Safe Browsing interstitial (Click's own premium UI).
                                                                // Framework API 27+; kept on plain WebViewClient (NOT the
                                                                // Compat wrapper — Compat's SHOULD_OVERRIDE_WITH_REDIRECTS
                                                                // caused redirect reload loops that broke page scrolling).
                                                                @RequiresApi(android.os.Build.VERSION_CODES.O_MR1)
                                                                override fun onSafeBrowsingHit(
                                                                    view: WebView,
                                                                    request: WebResourceRequest,
                                                                    threatType: Int,
                                                                    callback: android.webkit.SafeBrowsingResponse
                                                                ) {
                                                                    val url = request.url?.toString() ?: ""
                                                                    com.click.browser.engine.SafeBrowsingManager.reportHit(
                                                                        url, threatType, callback
                                                                    )
                                                                    com.click.browser.engine.SecurityNotifications.notifyDangerousSite(
                                                                        ctx, url,
                                                                        com.click.browser.engine.SafeBrowsingManager.threatLabel(threatType)
                                                                    )
                                                                }

                                                                // Renderer process death (API 26+; minSdk is 26): without
                                                                // this the system kills the whole app process when a
                                                                // WebView renderer dies (OOM/background kill). Returning
                                                                // true keeps Click alive; the dead WebView can never be
                                                                // reused, so destroy it, detach it from its tab, and
                                                                // bump the session generation so the tab is rebuilt
                                                                // fresh and reloads its remembered URL.
                                                                override fun onRenderProcessGone(
                                                                    view: WebView?,
                                                                    detail: android.webkit.RenderProcessGoneDetail?
                                                                ): Boolean {
                                                                    val dead = view ?: return true
                                                                    android.util.Log.w(
                                                                        "WebViewRenderer",
                                                                        "Renderer process gone (crashed=" + (detail?.didCrash() == true) + "); rebuilding tab"
                                                                    )
                                                                    val ownerTab = tabs.firstOrNull { it.webView === dead }
                                                                    ownerTab?.let { tab ->
                                                                        dead.url?.takeIf { it.isNotBlank() }?.let { tab.url = it }
                                                                        tab.isPageLoading = false
                                                                        tab.loadProgress = 0
                                                                    }
                                                                    (dead.parent as? android.view.ViewGroup)?.removeView(dead)
                                                                    liveBrowserSessions.removeAll {
                                                                        (it as? WebViewBrowserTabSession)?.webView === dead
                                                                    }
                                                                    liveWebViews.remove(dead)
                                                                    if (ownerTab != null && ownerTab.webView === dead) {
                                                                        ownerTab.webView = null
                                                                    }
                                                                    runCatching { dead.destroy() }
                                                                    // Recreate the AndroidView: the current tab gets a
                                                                    // fresh WebView (dead tab) or its existing session
                                                                    // reattached (background tab died).
                                                                    browserSessionGeneration += 1
                                                                    return true
                                                                }

                                                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                                                    // Never hijack subframes; never manually re-load a redirect
                                                                    // (reload loops reset scroll position — page feels unscrollable).
                                                                    if (request != null && !request.isForMainFrame) return false
                                                                    var urlStr = request?.url?.toString() ?: ""
                                                                    // Query-param stripping (Brave-style): drop tracking
                                                                    // params before anything else touches the URL.
                                                                    urlStr = cleanTrackingUrl(urlStr)
                                                                    // External app handoff (1.8.6, parity with Gecko
                                                                    // tabs): a destination that is not a web page —
                                                                    // an app scheme / intent:// URI, e.g. an app
                                                                    // sign-in step — goes to the installed app
                                                                    // instead of dying here. Web URLs are untouched,
                                                                    // including the redirect rule below; app
                                                                    // destinations are classified before it so a
                                                                    // redirect that ends at an app still hands off.
                                                                    if (ExternalSchemePolicy.kindOf(urlStr) ==
                                                                        NavigationSchemeKind.EXTERNAL_APP
                                                                    ) {
                                                                        val ownerTab = view?.let { v ->
                                                                            tabs.firstOrNull { it.webView === v }
                                                                        }
                                                                        when (val handoff = handleExternalAppHandoff(
                                                                            urlStr,
                                                                            request?.hasGesture() ?: true,
                                                                            allowPrompt = ownerTab != null &&
                                                                                ownerTab.id == currentTab.id
                                                                        )) {
                                                                            ExternalHandoffResult.Handled -> return true
                                                                            is ExternalHandoffResult.LoadFallback -> {
                                                                                view?.loadUrl(handoff.url)
                                                                                return true
                                                                            }
                                                                            ExternalHandoffResult.NotHandled -> return false
                                                                        }
                                                                    }
                                                                    // .onion sites (1.8.9 B10): never load directly —
                                                                    // they only resolve inside the Tor network.
                                                                    // ownerTab is resolved once here and shared by
                                                                    // the onion check below and the direct-media
                                                                    // offer check after the PDF block.
                                                                    val ownerTab = view?.let { v ->
                                                                        tabs.firstOrNull { it.webView === v }
                                                                    }
                                                                    if (com.click.browser.engine.OnionRoutingPolicy.isOnionUrl(urlStr)) {
                                                                        if (ownerTab != null && ownerTab.id == currentTab.id) {
                                                                            onionOfferUrl = urlStr
                                                                        }
                                                                        return true
                                                                    }
                                                                    // Held onion offer is moot once this tab
                                                                    // navigates elsewhere — clear it so the sheet
                                                                    // never reappears over an unrelated page.
                                                                    // Same condition as the Gecko delegate (the
                                                                    // navigating tab is the active tab), spelled
                                                                    // the same way in all three callbacks.
                                                                    if (tabs.getOrNull(activeTabIndex)?.id == ownerTab?.id) onionOfferUrl = null
                                                                    // PDF: offer in-app viewing instead of navigating.
                                                                    if (isPdfUrl(urlStr)) {
                                                                        pdfOfferUrl = urlStr
                                                                        return true
                                                                    }
                                                                    // Direct media file: same open/download offer
                                                                    // sheet Gecko tabs show (parity, 1.8.9 B8). Only
                                                                    // the ACTIVE tab is held for the offer.
                                                                    // (ownerTab was resolved once above, shared here.)
                                                                    if (ownerTab != null && ownerTab.id == currentTab.id &&
                                                                        com.click.browser.engine.DirectDownloadPolicy.navigationAction(
                                                                            urlStr, directMediaBypassUrl
                                                                        ) == com.click.browser.engine.DirectNavigationAction.OFFER_MEDIA
                                                                    ) {
                                                                        directMediaOffer = com.click.browser.engine.DirectMediaOffer(
                                                                            url = urlStr,
                                                                            fileName = com.click.browser.engine.DirectDownloadPolicy.fileNameOf(urlStr),
                                                                            tabId = ownerTab.id
                                                                        )
                                                                        return true
                                                                    }
                                                                    // The one "Open" bypass is consumed by the
                                                                    // navigation it was granted for (Gecko-path rule).
                                                                    if (urlStr == directMediaBypassUrl) directMediaBypassUrl = null
                                                                    // Website sign-in/OAuth pages load in this tab like any
                                                                    // other page (no Chrome/Custom Tab handoff).
                                                                    if (request != null && request.isRedirect) return false
                                                                    // HTTPS mode handling FIRST (so http://click://
                                                                    // can't bypass it). Standard upgrades http->https;
                                                                    // Strict BLOCKS plain-http unless the host is
                                                                    // in the per-site exception list; Off allows it.
                                                                    // IP-ADDRESS hosts are NEVER upgraded or blocked:
                                                                    // most IP servers (e.g. 182.180.50.52) have no TLS
                                                                    // cert, so upgrading breaks them. HTTP loads directly.
                                                                    if (urlStr.startsWith("http://")) {
                                                                        val ipHost = hostOfUrl(urlStr)
                                                                        if (!isIpAddress(ipHost)) {
                                                                            when (liveHttpsMode) {
                                                                                "strict" -> {
                                                                                    val host = ipHost
                                                                                    if (!liveHttpsStrictExceptions.contains(host)) {
                                                                                        showHttpsBlockedPage(view, urlStr, host)
                                                                                        return true
                                                                                    }
                                                                                }
                                                                                "standard" -> {
                                                                                    urlStr = "https://" + urlStr.removePrefix("http://")
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                    // Power mode host preference: some sites redirect to a
                                                                    // mobile-specific subdomain. Keep the selected host; wide
                                                                    // layout does not change the WebView identity.
                                                                    // so Power mode stays on the desktop host.
                                                                    if (liveMode == BrowserMode.HACK) {
                                                                        urlStr = forceDesktopHost(urlStr)
                                                                    }
                                                                    // click:// internal pages (chrome://-style): open natively.
                                                                    ClickInternalPages.interceptNavigation(urlStr)?.let { pageKey ->
                                                                        showClickPage = pageKey
                                                                        return true
                                                                    }
                                                                    if (urlStr.startsWith("http://") || urlStr.startsWith("https://")) {
                                                                        // Apply viewport/layout settings before loading the page.
                                                                        if (view != null) this@MainActivity.applyPerSiteDesktop(view, urlStr)
                                                                        if (view != null) this@MainActivity.applyPerSiteSettings(view, urlStr)
                                                                        // Optional DNT/GPC privacy signals ride on
                                                                        // navigations when enabled.
                                                                        val navHeaders = mutableMapOf<String, String>()
                                                                        if (liveFlags.dntHeader || liveDntEnabled) navHeaders["DNT"] = "1"
                                                                        if (liveGpcEnabled) navHeaders["Sec-GPC"] = "1"
                                                                        if (navHeaders.isNotEmpty()) {
                                                                            view?.loadUrl(urlStr, navHeaders)
                                                                        } else {
                                                                            view?.loadUrl(urlStr)
                                                                        }
                                                                        return true
                                                                    }
                                                                    return false
                                                                }

                                                                @Suppress("Deprecated")
                                                                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                                                                    var urlStr = url ?: ""
                                                                    // Query-param stripping (Brave-style).
                                                                    urlStr = cleanTrackingUrl(urlStr)
                                                                    // External app handoff (1.8.6, parity with Gecko
                                                                    // tabs). This legacy callback carries no gesture
                                                                    // information; it only fires for user-driven
                                                                    // main-frame navigations, so the navigation is
                                                                    // treated as gesture-backed.
                                                                    if (ExternalSchemePolicy.kindOf(urlStr) ==
                                                                        NavigationSchemeKind.EXTERNAL_APP
                                                                    ) {
                                                                        val ownerTab = view?.let { v ->
                                                                            tabs.firstOrNull { it.webView === v }
                                                                        }
                                                                        when (val handoff = handleExternalAppHandoff(
                                                                            urlStr,
                                                                            hasUserGesture = true,
                                                                            allowPrompt = ownerTab != null &&
                                                                                ownerTab.id == currentTab.id
                                                                        )) {
                                                                            ExternalHandoffResult.Handled -> return true
                                                                            is ExternalHandoffResult.LoadFallback -> {
                                                                                view?.loadUrl(handoff.url)
                                                                                return true
                                                                            }
                                                                            ExternalHandoffResult.NotHandled -> return false
                                                                        }
                                                                    }
                                                                    // Sign-in/OAuth pages stay in this tab (no handoff).
                                                                    // HTTPS mode handling FIRST (see above).
                                                                    // .onion sites (1.8.9 B10): never load directly —
                                                                    // they only resolve inside the Tor network.
                                                                    // ownerTab is resolved once here and shared by
                                                                    // the onion check below and the direct-media
                                                                    // offer check after the PDF block.
                                                                    val ownerTab = view?.let { v ->
                                                                        tabs.firstOrNull { it.webView === v }
                                                                    }
                                                                    if (com.click.browser.engine.OnionRoutingPolicy.isOnionUrl(urlStr)) {
                                                                        if (ownerTab != null && ownerTab.id == currentTab.id) {
                                                                            onionOfferUrl = urlStr
                                                                        }
                                                                        return true
                                                                    }
                                                                    // Held onion offer is moot once this tab
                                                                    // navigates elsewhere — clear it so the sheet
                                                                    // never reappears over an unrelated page.
                                                                    // Same condition as the Gecko delegate (the
                                                                    // navigating tab is the active tab), spelled
                                                                    // the same way in all three callbacks.
                                                                    if (tabs.getOrNull(activeTabIndex)?.id == ownerTab?.id) onionOfferUrl = null
                                                                    // PDF: offer in-app viewing instead of navigating.
                                                                    if (isPdfUrl(urlStr)) {
                                                                        pdfOfferUrl = urlStr
                                                                        return true
                                                                    }
                                                                    // Direct media file: same open/download offer
                                                                    // sheet Gecko tabs show (parity, 1.8.9 B8). Only
                                                                    // the ACTIVE tab is held for the offer.
                                                                    // (ownerTab was resolved once above, shared here.)
                                                                    if (ownerTab != null && ownerTab.id == currentTab.id &&
                                                                        com.click.browser.engine.DirectDownloadPolicy.navigationAction(
                                                                            urlStr, directMediaBypassUrl
                                                                        ) == com.click.browser.engine.DirectNavigationAction.OFFER_MEDIA
                                                                    ) {
                                                                        directMediaOffer = com.click.browser.engine.DirectMediaOffer(
                                                                            url = urlStr,
                                                                            fileName = com.click.browser.engine.DirectDownloadPolicy.fileNameOf(urlStr),
                                                                            tabId = ownerTab.id
                                                                        )
                                                                        return true
                                                                    }
                                                                    // The one "Open" bypass is consumed by the
                                                                    // navigation it was granted for (Gecko-path rule).
                                                                    if (urlStr == directMediaBypassUrl) directMediaBypassUrl = null
                                                                    if (urlStr.startsWith("http://")) {
                                                                        // IP hosts never upgraded/blocked (see above).
                                                                        val ipHost2 = hostOfUrl(urlStr)
                                                                        if (!isIpAddress(ipHost2)) {
                                                                            when (liveHttpsMode) {
                                                                                "strict" -> {
                                                                                    val host = ipHost2
                                                                                    if (!liveHttpsStrictExceptions.contains(host)) {
                                                                                        showHttpsBlockedPage(view, urlStr, host)
                                                                                        return true
                                                                                    }
                                                                                }
                                                                                "standard" -> {
                                                                                    urlStr = "https://" + urlStr.removePrefix("http://")
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                    // Power mode desktop host preference (see above).
                                                                    if (liveMode == BrowserMode.HACK) {
                                                                        urlStr = forceDesktopHost(urlStr)
                                                                    }
                                                                    // click:// internal pages (chrome://-style): open natively.
                                                                    ClickInternalPages.interceptNavigation(urlStr)?.let { pageKey ->
                                                                        showClickPage = pageKey
                                                                        return true
                                                                    }
                                                                    if (urlStr.startsWith("http://") || urlStr.startsWith("https://")) {
                                                                        if (view != null) this@MainActivity.applyPerSiteDesktop(view, urlStr)
                                                                        if (view != null) this@MainActivity.applyPerSiteSettings(view, urlStr)
                                                                        // Optional DNT/GPC signals ride on navigations
                                                                        // whenever enabled.
                                                                        val navHeaders = mutableMapOf<String, String>()
                                                                        if (liveFlags.dntHeader || liveDntEnabled) navHeaders["DNT"] = "1"
                                                                        if (liveGpcEnabled) navHeaders["Sec-GPC"] = "1"
                                                                        if (navHeaders.isNotEmpty()) {
                                                                            view?.loadUrl(urlStr, navHeaders)
                                                                        } else {
                                                                            view?.loadUrl(urlStr)
                                                                        }
                                                                        return true
                                                                    }
                                                                    return false
                                                                }

                                                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                            super.onPageStarted(view, url, favicon)
                                                            // Block WebRTC in WebView tabs (private
                                                            // tabs use WebView by default; any tab
                                                            // switched to the WebView engine lands
                                                            // here too): earliest hook WebView
                                                            // offers. GeckoView tabs are covered by
                                                            // the built-in guard extension instead
                                                            // (see WebRtcGuard). The script itself
                                                            // bails on non-http(s) schemes, so skip
                                                            // evaluating it there entirely.
                                                            if (liveWebRtcBlocked &&
                                                                (url?.startsWith("http://") == true ||
                                                                    url?.startsWith("https://") == true)
                                                            ) {
                                                                view?.evaluateJavascript(
                                                                    com.click.browser.engine.PrivacyGuards.WEBRTC_BLOCK_JS, null
                                                                )
                                                            }
                                                            val loadingTab = view?.let { target -> tabs.firstOrNull { it.webView === target } } ?: return
                                                            loadingTab.passwordAutofillPromptGuard.onNavigationStarted()
                                                            loadingTab.url = url ?: ""
                                                            loadingTab.connectionSecurity = ConnectionSecurityPolicy.checking(loadingTab.url)
                                                            loadingTab.isPageLoading = true
                                                            loadingTab.hasCommittedContent = false
                                                            loadingTab.webViewNavigationStopRecovery = false
                                                            loadingTab.loadProgress = 0
                                                            loadingTab.canGoBack = view?.canGoBack() == true
                                                            loadingTab.canGoForward = view?.canGoForward() == true
                                                            if (loadingTab === currentTab) {
                                                                invalidateDevToolsSession()
                                                                devToolsConsoleMessagesConsent = false
                                                                lastPageStart = System.currentTimeMillis()
                                                                pageTransitionTick++
                                                                networkRequests.clear()
                                                                logs.clear()
                                                                sourcesList.clear()
                                                                devToolsLogs.clear()
                                                                devToolsNetwork.clear()
                                                                devToolsSources.clear()
                                                                devToolsCaptureEnabled = false
                                                                devToolsConsoleCaptureEnabled = false
                                                                devToolsTargetWebView = null
                                                                devToolsDomSnapshot = null
                                                                devToolsSelectedNodePath = null
                                                                devToolsSelectedStyles = null
                                                            }
                                                        }

                                                        override fun onPageCommitVisible(view: WebView?, url: String?) {
                                                            super.onPageCommitVisible(view, url)
                                                            view?.let { target ->
                                                                tabs.firstOrNull { it.webView === target }?.let { committedTab ->
                                                                    committedTab.hasCommittedContent = true
                                                                    committedTab.webViewNavigationStopRecovery = false
                                                                }
                                                            }
                                                        }

                                                        override fun doUpdateVisitedHistory(
                                                            view: WebView?,
                                                            url: String?,
                                                            isReload: Boolean
                                                        ) {
                                                            super.doUpdateVisitedHistory(view, url, isReload)
                                                            val target = view ?: return
                                                            val updatedTab = tabs.firstOrNull { it.webView === target } ?: return
                                                            // History can grow while the URL stays
                                                            // the same (same-URL pushState): always
                                                            // resync the back/forward affordances
                                                            // from the view. This must not sit
                                                            // behind the DevTools gate below — with
                                                            // it there, the toolbar Back button
                                                            // stayed disabled on such pages while
                                                            // the system back key (which queries
                                                            // the view live) still worked.
                                                            updatedTab.canGoBack = target.canGoBack()
                                                            updatedTab.canGoForward = target.canGoForward()
                                                            val updatedUrl = url ?: target.url.orEmpty()
                                                            if (!DevToolsInspectionPolicy.shouldResetPageSessionForUrlChange(updatedTab.url, updatedUrl)) return
                                                            if (updatedTab === currentTab && showDevToolsSheet) {
                                                                invalidateDevToolsSession()
                                                                devToolsConsoleMessagesConsent = false
                                                                devToolsCaptureEnabled = false
                                                                devToolsConsoleCaptureEnabled = false
                                                                devToolsTargetWebView = null
                                                                devToolsLogs.clear()
                                                                devToolsNetwork.clear()
                                                                devToolsSources.clear()
                                                                devToolsDomSnapshot = null
                                                                devToolsSelectedNodePath = null
                                                                devToolsSelectedStyles = null
                                                                devToolsDeviceInfo = null
                                                            }
                                                            updatedTab.url = updatedUrl
                                                        }

                                                        override fun onPageFinished(view: WebView?, url: String?) {
                                                            super.onPageFinished(view, url)
                                                            val finishedTab = view?.let { target -> tabs.firstOrNull { it.webView === target } } ?: return
                                                            finishedTab.url = url ?: finishedTab.url
                                                            refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                                                refreshingTabIds,
                                                                completedTabId = finishedTab.id,
                                                                isCurrentNavigation = true
                                                            )
                                                            if (finishedTab.connectionSecurity.status == ConnectionSecurityStatus.CHECKING) {
                                                                @Suppress("DEPRECATION")
                                                                val certificate = view?.certificate
                                                                finishedTab.connectionSecurity = ConnectionSecurityPolicy.fromWebView(
                                                                    url = view?.url ?: url ?: finishedTab.url,
                                                                    pageFinished = true,
                                                                    certificatePresent = certificate != null,
                                                                    sslErrorObserved = false,
                                                                    certificateSubject = certificate?.issuedTo?.cName
                                                                        ?: certificate?.issuedTo?.dName,
                                                                    certificateIssuer = certificate?.issuedBy?.cName
                                                                        ?: certificate?.issuedBy?.dName
                                                                )
                                                            }
                                                            finishedTab.title = view.title ?: "Page"
                                                            finishedTab.isPageLoading = false
                                                            finishedTab.hasCommittedContent = true
                                                            finishedTab.webViewNavigationStopRecovery = false
                                                            finishedTab.loadProgress = 100
                                                            finishedTab.canGoBack = view?.canGoBack() == true
                                                            finishedTab.canGoForward = view?.canGoForward() == true
                                                            if (finishedTab === currentTab) {
                                                                pageLoadTime = System.currentTimeMillis() - lastPageStart
                                                            }
                                                            if (pendingKeyboardDismissTabId == finishedTab.id) {
                                                                pendingKeyboardDismissTabId = null
                                                                if (finishedTab === currentTab) {
                                                                    WindowInsetsControllerCompat(
                                                                        this@MainActivity.window,
                                                                        this@MainActivity.window.decorView
                                                                    ).hide(WindowInsetsCompat.Type.ime())
                                                                }
                                                            }

                                                            // Password manager: inspect only secure pages; authenticate
                                                            // before displaying or sending a saved login to the page.
                                                            view?.let { wv ->
                                                                val pageUrl = wv.url.orEmpty()
                                                                val pageOrigin = com.click.browser.engine.PasswordOriginPolicy.securePageOrigin(pageUrl)
                                                                val callbackMatchesPage =
                                                                    com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                        url.orEmpty(), pageUrl
                                                                    )
                                                                if (pageOrigin != null && callbackMatchesPage && !finishedTab.isIncognito) {
                                                                    wv.evaluateJavascript(
                                                                        com.click.browser.engine.PasswordDetector.PASSWORD_DETECT_JS,
                                                                        null
                                                                    )
                                                                    scope.launch {
                                                                        val managerEnabled = try {
                                                                            com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity) && com.click.browser.engine.PasswordManager.autofillEnabled(this@MainActivity)
                                                                        } catch (_: Exception) { false }
                                                                        if (!managerEnabled) return@launch
                                                                        val hasCredential = com.click.browser.engine.PasswordManager.hasForOrigin(
                                                                            this@MainActivity, pageOrigin
                                                                        )
                                                                        if (!hasCredential) return@launch
                                                                        val isActiveTarget =
                                                                            finishedTab.webView === wv &&
                                                                                finishedTab === currentTab &&
                                                                                tabs.indexOf(finishedTab) == activeTabIndex &&
                                                                                hasWindowFocus()
                                                                        val requestContext =
                                                                            com.click.browser.engine.PasswordAccessPolicy.AutofillContext(
                                                                                passwordManagerEnabled = managerEnabled,
                                                                                hasSavedCredential = hasCredential,
                                                                                isPrivateTab = finishedTab.isIncognito,
                                                                                isActiveTab = isActiveTarget,
                                                                                isSecurePage = pageOrigin != null,
                                                                                isSameOrigin = com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                                    pageUrl, wv.url.orEmpty()
                                                                                ),
                                                                                deviceAuthenticationAvailable =
                                                                                    com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity),
                                                                                deviceAuthenticated = false
                                                                            )
                                                                        if (!com.click.browser.engine.PasswordAccessPolicy
                                                                                .shouldRequestAutofillAuthentication(requestContext)
                                                                        ) return@launch
                                                                        if (!finishedTab.passwordAutofillPromptGuard.markIfNewOrigin(pageOrigin)) {
                                                                            return@launch
                                                                        }

                                                                        fun launchAutofillPrompt(manualRetry: Boolean = false) {
                                                                        val promptStarted = promptPasswordAction(
                                                                            title = "Use saved password?",
                                                                            subtitle = "Authenticate to fill the login for ${pageOrigin.removePrefix("https://")}",
                                                                            onCancelled = {
                                                                                scope.launch {
                                                                                    val result = snackbarHostState.showSnackbar(
                                                                                        message = "Authentication canceled; no password was filled.",
                                                                                        actionLabel = "Retry",
                                                                                        duration = SnackbarDuration.Long
                                                                                    )
                                                                                    if (result != SnackbarResult.ActionPerformed) return@launch
                                                                                    if (finishedTab.webView !== wv || finishedTab !== currentTab ||
                                                                                        tabs.indexOf(finishedTab) != activeTabIndex || !hasWindowFocus()
                                                                                    ) {
                                                                                        Toast.makeText(
                                                                                            this@MainActivity,
                                                                                            "Switch back to the login tab to retry.",
                                                                                            Toast.LENGTH_SHORT
                                                                                        ).show()
                                                                                        return@launch
                                                                                    }
                                                                                    val retryManagerEnabled = try {
                                                                                        com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity) && com.click.browser.engine.PasswordManager.autofillEnabled(this@MainActivity)
                                                                                    } catch (_: Exception) { false }
                                                                                    val retryHasCredential = if (retryManagerEnabled) {
                                                                                        try {
                                                                                            com.click.browser.engine.PasswordManager.hasForOrigin(
                                                                                                this@MainActivity, pageOrigin
                                                                                            )
                                                                                        } catch (_: Exception) { false }
                                                                                    } else false
                                                                                    if (finishedTab.webView !== wv || finishedTab !== currentTab ||
                                                                                        tabs.indexOf(finishedTab) != activeTabIndex || !hasWindowFocus()
                                                                                    ) return@launch
                                                                                    val retryUrl = wv.url.orEmpty()
                                                                                    val retryContext = requestContext.copy(
                                                                                        passwordManagerEnabled = retryManagerEnabled,
                                                                                        hasSavedCredential = retryHasCredential,
                                                                                        isPrivateTab = finishedTab.isIncognito,
                                                                                        isActiveTab =
                                                                                            finishedTab.webView === wv &&
                                                                                                finishedTab === currentTab &&
                                                                                                tabs.indexOf(finishedTab) == activeTabIndex &&
                                                                                                hasWindowFocus(),
                                                                                        isSecurePage =
                                                                                            com.click.browser.engine.PasswordOriginPolicy.securePageOrigin(retryUrl) != null,
                                                                                        isSameOrigin =
                                                                                            com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                                                pageUrl, retryUrl
                                                                                            ),
                                                                                        deviceAuthenticationAvailable =
                                                                                            com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)
                                                                                    )
                                                                                    if (com.click.browser.engine.PasswordAccessPolicy
                                                                                            .shouldRequestAutofillAuthentication(retryContext)
                                                                                    ) {
                                                                                        launchAutofillPrompt(manualRetry = true)
                                                                                    } else {
                                                                                        Toast.makeText(
                                                                                            this@MainActivity,
                                                                                            "Page changed or saved login is unavailable.",
                                                                                            Toast.LENGTH_SHORT
                                                                                        ).show()
                                                                                    }
                                                                                }
                                                                            }
                                                                        ) {
                                                                            scope.launch {
                                                                                val enabledAfterAuth = try {
                                                                                    com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity) && com.click.browser.engine.PasswordManager.autofillEnabled(this@MainActivity)
                                                                                } catch (_: Exception) { false }
                                                                                if (!enabledAfterAuth) return@launch
                                                                                if (finishedTab.webView !== wv) return@launch
                                                                                val saved = try {
                                                                                    com.click.browser.engine.PasswordManager.getForOrigin(
                                                                                        this@MainActivity, pageOrigin
                                                                                    )
                                                                                } catch (_: Exception) { null } ?: return@launch
                                                                                if (finishedTab.webView !== wv) return@launch
                                                                                val authContext =
                                                                                    com.click.browser.engine.PasswordAccessPolicy.AutofillContext(
                                                                                        passwordManagerEnabled = enabledAfterAuth,
                                                                                        hasSavedCredential = true,
                                                                                        isPrivateTab = finishedTab.isIncognito,
                                                                                        isActiveTab =
                                                                                            finishedTab.webView === wv &&
                                                                                                finishedTab === currentTab &&
                                                                                                tabs.indexOf(finishedTab) == activeTabIndex &&
                                                                                                hasWindowFocus(),
                                                                                        isSecurePage =
                                                                                            com.click.browser.engine.PasswordOriginPolicy.securePageOrigin(
                                                                                                wv.url.orEmpty()
                                                                                            ) != null,
                                                                                        isSameOrigin =
                                                                                            com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                                                pageUrl, wv.url.orEmpty()
                                                                                            ),
                                                                                        deviceAuthenticationAvailable =
                                                                                            com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity),
                                                                                        deviceAuthenticated = true
                                                                                    )
                                                                                    if (!com.click.browser.engine.PasswordAccessPolicy.mayAutofill(authContext)) {
                                                                                        return@launch
                                                                                    }
                                                                                val js = "(function(expectedOrigin, username, password) {" +
                                                                                    "if (window.location.origin !== expectedOrigin || window.top !== window) return;" +
                                                                                    "if (typeof window.__clickFillLogin !== 'function') return;" +
                                                                                    "window.__clickFillLogin(username, password);" +
                                                                                    "})(${org.json.JSONObject.quote(pageOrigin)}, " +
                                                                                    "${org.json.JSONObject.quote(saved.username)}, " +
                                                                                    "${org.json.JSONObject.quote(saved.password)});"
                                                                                fun fillIfStillEligible(managerIsEnabled: Boolean) {
                                                                                    if (finishedTab.webView !== wv) return
                                                                                    val latestUrl = wv.url.orEmpty()
                                                                                    val latestContext =
                                                                                        com.click.browser.engine.PasswordAccessPolicy.AutofillContext(
                                                                                            passwordManagerEnabled = managerIsEnabled,
                                                                                            hasSavedCredential = true,
                                                                                            isPrivateTab = finishedTab.isIncognito,
                                                                                            isActiveTab =
                                                                                                finishedTab.webView === wv &&
                                                                                                    finishedTab === currentTab &&
                                                                                                    tabs.indexOf(finishedTab) == activeTabIndex &&
                                                                                                    hasWindowFocus(),
                                                                                            isSecurePage =
                                                                                                com.click.browser.engine.PasswordOriginPolicy.securePageOrigin(latestUrl) != null,
                                                                                            isSameOrigin =
                                                                                                com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                                                    pageUrl, latestUrl
                                                                                                ),
                                                                                            deviceAuthenticationAvailable =
                                                                                                com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity),
                                                                                            deviceAuthenticated = true
                                                                                        )
                                                                                    if (finishedTab.webView === wv &&
                                                                                        com.click.browser.engine.PasswordAccessPolicy.mayAutofill(latestContext)
                                                                                    ) {
                                                                                        wv.evaluateJavascript(js, null)
                                                                                    }
                                                                                }
                                                                                // Fill now, then retry after a delay for SPA login forms.
                                                                                wv.post { fillIfStillEligible(enabledAfterAuth) }
                                                                                wv.postDelayed({
                                                                                    scope.launch {
                                                                                        val enabledLater = try {
                                                                                            com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity) && com.click.browser.engine.PasswordManager.autofillEnabled(this@MainActivity)
                                                                                        } catch (_: Exception) { false }
                                                                                        if (enabledLater) {
                                                                                            wv.post { fillIfStillEligible(enabledLater) }
                                                                                        }
                                                                                    }
                                                                                }, 1500)
                                                                            }
                                                                        }
                                                                        if (!promptStarted) {
                                                                            if (manualRetry) {
                                                                                Toast.makeText(
                                                                                    this@MainActivity,
                                                                                    "Could not start authentication; no password was filled.",
                                                                                    Toast.LENGTH_SHORT
                                                                                ).show()
                                                                            } else {
                                                                                finishedTab.passwordAutofillPromptGuard.clearIfNotStarted(pageOrigin)
                                                                            }
                                                                        }
                                                                        }
                                                                        launchAutofillPrompt()
                                                                    }
                                                                }
                                                            }

                                                            // History persistence enforces the captured private-mode flag.
                                                            if (url != null && url != "about:blank") {
                                                                val isIncognitoTab = finishedTab.isIncognito
                                                                scope.launch {
                                                                    repository.addHistoryItem(
                                                                        HistoryItem(finishedTab.title, url, System.currentTimeMillis()),
                                                                        isIncognitoTab = isIncognitoTab
                                                                    )
                                                                    // Keep the auto-remove sweep's
                                                                    // last-visit stamps fresh for any
                                                                    // saved permission choice on this host.
                                                                    if (!isIncognitoTab) {
                                                                        runCatching { repository.refreshWebsitePermissionVisit(url) }
                                                                    }
                                                                }
                                                            }

                                                            // Text scaling (accessibility): apply the per-host
                                                            // override for this host, else the global default.
                                                            view?.let { wv ->
                                                                val host = try {
                                                                    android.net.Uri.parse(url.orEmpty()).host.orEmpty().lowercase()
                                                                } catch (_: Exception) { "" }
                                                                wv.settings.textZoom =
                                                                    liveHostTextScales[host] ?: liveGlobalTextScale
                                                                // Accessibility injections: force zoom,
                                                                // reduced motion, reader mode (opt-in toggles).
                                                                try {
                                                                    if (liveForceZoom) {
                                                                        wv.evaluateJavascript(
                                                                            com.click.browser.engine.AccessibilityJs.FORCE_ZOOM_JS,
                                                                            null
                                                                        )
                                                                    }
                                                                    if (liveReducedMotion) {
                                                                        wv.evaluateJavascript(
                                                                            com.click.browser.engine.AccessibilityJs.REDUCED_MOTION_JS,
                                                                            null
                                                                        )
                                                                    }
                                                                    if (liveReaderMode) {
                                                                        wv.evaluateJavascript(
                                                                            com.click.browser.engine.AccessibilityJs.READER_MODE_JS,
                                                                            null
                                                                        )
                                                                    }
                                                                } catch (_: Exception) { /* non-fatal */ }
                                                            }

                                                            // Visual tab switcher thumbnails: capture the visible
                                                            // viewport ONCE per page finish, scaled down (360px).
                                                            // Never continuous, never for incognito tabs (privacy).
                                                            view?.let { wv ->
                                                                val finishedTab = tabs.firstOrNull { it.webView === wv }
                                                                if (finishedTab != null && !finishedTab.isIncognito
                                                                    && (url == null || !url.startsWith("about:"))
                                                                ) {
                                                                    wv.post {
                                                                        TabThumbnailStore.capture(wv)?.let { bmp ->
                                                                            // Keep only if this WebView still
                                                                            // belongs to the same tab.
                                                                            if (finishedTab.webView === wv) {
                                                                                TabThumbnailStore.put(finishedTab.id, bmp)
                                                                                thumbnailVersion++
                                                                            } else {
                                                                                bmp.recycle()
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }

                                                        }

                                                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                                            // Passive DevTools observation only; normal requests still
                                                            // continue through WebView unless Click's existing ad filter blocks them.
                                                            val shouldBlock = request != null &&
                                                                this@MainActivity.isAdBlockEnabledForHost(
                                                                    try { android.net.Uri.parse(view?.url ?: "").host } catch (_: Exception) { null }
                                                                ) && AdBlocker.shouldBlock(request.url.toString())
                                                            recordDevToolsRequest(view, request, blockedByClick = shouldBlock)
                                                            if (shouldBlock) {
                                                                return WebResourceResponse("text/plain", "UTF-8", null)
                                                            }
                                                            return super.shouldInterceptRequest(view, request)
                                                        }

                                                        override fun onReceivedError(
                                                            view: WebView?,
                                                            request: WebResourceRequest?,
                                                            error: WebResourceError?
                                                        ) {
                                                            super.onReceivedError(view, request, error)
                                                            recordDevToolsLoadError(view, request, error)
                                                            if (request?.isForMainFrame != true) return
                                                            val failedTab = view?.let { target -> tabs.firstOrNull { it.webView === target } } ?: return
                                                            refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                                                refreshingTabIds,
                                                                completedTabId = failedTab.id,
                                                                isCurrentNavigation = true
                                                            )
                                                            failedTab.connectionSecurity = ConnectionSecurityPolicy.afterWebViewLoadError(
                                                                failedTab.url, failedTab.connectionSecurity
                                                            )
                                                            failedTab.isPageLoading = false
                                                            failedTab.hasCommittedContent = true
                                                            failedTab.webViewNavigationStopRecovery = false
                                                            failedTab.loadProgress = 0
                                                            val retryUrl = request?.let { browserRetryUrl(it.method, it.url.toString()) }
                                                            this@MainActivity.showBrowserErrorPage(view, error?.description?.toString(), retryUrl)
                                                        }

                                                        override fun onReceivedSslError(
                                                            view: WebView?,
                                                            handler: android.webkit.SslErrorHandler?,
                                                            error: android.net.http.SslError?
                                                        ) {
                                                            val affectedTab = view?.let { target ->
                                                                tabs.firstOrNull { it.webView === target }
                                                            }
                                                            if (affectedTab != null) {
                                                                refreshingTabIds = refreshingTabIdsAfterNavigationEnd(
                                                                    refreshingTabIds,
                                                                    completedTabId = affectedTab.id,
                                                                    isCurrentNavigation = true
                                                                )
                                                                affectedTab.connectionSecurity = ConnectionSecurityPolicy.fromWebView(
                                                                    url = affectedTab.url.takeIf { it.isNotBlank() }
                                                                        ?: view?.url ?: error?.url ?: "",
                                                                    pageFinished = false,
                                                                    certificatePresent = false,
                                                                    sslErrorObserved = true
                                                                )
                                                            }
                                                            // Never bypass an invalid certificate. The default WebView behavior
                                                            // is to cancel; keep that explicit while surfacing the warning.
                                                            handler?.cancel()
                                                        }

                                                        override fun onReceivedHttpError(
                                                            view: WebView?,
                                                            request: WebResourceRequest?,
                                                            errorResponse: WebResourceResponse?
                                                        ) {
                                                            super.onReceivedHttpError(view, request, errorResponse)
                                                            recordDevToolsHttpError(view, request, errorResponse)
                                                        }

                                                    }

                                                    val devToolsOwnerWebView = this
                                                    webChromeClient = object : WebChromeClient() {

                                                        // Capture page console output only while the user has selected
                                                        // Console and explicitly enabled page-message capture. Never write page text to Logcat.
                                                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                                            val msg = consoleMessage ?: return true
                                                            val captureGeneration = devToolsConsoleCaptureGeneration
                                                            if (!devToolsConsoleCaptureEnabled || devToolsTargetWebView !== devToolsOwnerWebView) return true
                                                            val type = when (msg.messageLevel()) {
                                                                ConsoleMessage.MessageLevel.ERROR -> "error"
                                                                ConsoleMessage.MessageLevel.WARNING -> "warning"
                                                                ConsoleMessage.MessageLevel.LOG -> "success"
                                                                // TIP = developer tips from the page, not a
                                                                // success signal — show as neutral info.
                                                                ConsoleMessage.MessageLevel.TIP -> "info"
                                                                ConsoleMessage.MessageLevel.DEBUG -> "info"
                                                                else -> "info"
                                                            }
                                                            // sourceId can be a URL, a filename, or a pseudo-
                                                            // source like "console-api". Only show it when it
                                                            // looks like a real file (has an extension).
                                                            // Strip query params (?a=b) and hash fragments
                                                            // (#section) — they're noise in a log line.
                                                            val rawSrc = msg.sourceId()
                                                                ?.substringAfterLast('/')
                                                                ?.substringBefore('?')
                                                                ?.substringBefore('#')
                                                            val src = rawSrc?.takeIf { it.isNotBlank() && it.contains('.') }
                                                            val loc = if (src != null) " ($src:${msg.lineNumber()})" else ""
                                                            // Cap message length so a spammy page can't OOM the log list.
                                                            val text = msg.message().take(500)
                                                            addDevToolsLog(
                                                                LogEntry(type, "$text$loc"),
                                                                expectedTarget = devToolsOwnerWebView,
                                                                captureGeneration = captureGeneration
                                                            )
                                                            return true
                                                        }

                                                        // Fullscreen video support (YouTube, Facebook, etc.):
                                                        // when a page requests fullscreen video, show the
                                                        // custom view full-screen; hide it when done.
                                                        private var customView: android.view.View? = null
                                                        private var customViewCallback: CustomViewCallback? = null

                                                        override fun onShowCustomView(
                                                            view: android.view.View?,
                                                            callback: CustomViewCallback?
                                                        ) {
                                                            if (view == null) {
                                                                callback?.onCustomViewHidden()
                                                                return
                                                            }
                                                            if (customView != null) {
                                                                callback?.onCustomViewHidden()
                                                                return
                                                            }
                                                            val decor = this@MainActivity.window.decorView as? android.view.ViewGroup
                                                            if (decor == null) {
                                                                callback?.onCustomViewHidden()
                                                                return
                                                            }
                                                            val params = android.widget.FrameLayout.LayoutParams(
                                                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                                                            )
                                                            try {
                                                                decor.addView(view, params)
                                                            } catch (_: Exception) {
                                                                callback?.onCustomViewHidden()
                                                                return
                                                            }
                                                            customView = view
                                                            customViewCallback = callback
                                                            videoFullscreenActive = true
                                                            // Register the back-press exit hook.
                                                            this@MainActivity.exitFullscreenVideo = {
                                                                onHideCustomView()
                                                            }
                                                        }

                                                        override fun onHideCustomView() {
                                                            customView?.let { v ->
                                                                (this@MainActivity.window.decorView as? android.view.ViewGroup)?.removeView(v)
                                                            }
                                                            customView = null
                                                            videoFullscreenActive = false
                                                            this@MainActivity.exitFullscreenVideo = null
                                                            customViewCallback?.onCustomViewHidden()
                                                            customViewCallback = null

                                                        }

                                                        override fun onReceivedTitle(view: WebView?, title: String?) {
                                                            super.onReceivedTitle(view, title)
                                                            view?.let { target -> tabs.firstOrNull { it.webView === target }?.title = title ?: "Page" }
                                                        }

                                                        // Page-load progress → thin progress bar under the
                                                        // top bar (battery-safe: only fires while loading).
                                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                            super.onProgressChanged(view, newProgress)
                                                            tabs.firstOrNull { it.webView === view }?.loadProgress = newProgress
                                                        }

                                                        // Website location is a real per-site
                                                        // permission: the consent flow owns the
                                                        // callback and invokes it exactly once
                                                        // (saved choice / profile default / dialog,
                                                        // then the Android location grant).
                                                        override fun onGeolocationPermissionsShowPrompt(
                                                            origin: String?,
                                                            callback: GeolocationPermissions.Callback?
                                                        ) {
                                                            val ownerTab = tabs.firstOrNull {
                                                                it.webView === devToolsOwnerWebView
                                                            }
                                                            permissionHandler.handleWebsiteLocationRequest(
                                                                tab = ownerTab,
                                                                rawOrigin = origin,
                                                                callback = callback
                                                            )
                                                        }

                                                        override fun onGeolocationPermissionsHidePrompt() {
                                                            super.onGeolocationPermissionsHidePrompt()
                                                        }

                                                        // Audio capture enters the per-site microphone
                                                        // consent flow, video capture the camera flow,
                                                        // and a combined request the combined flow.
                                                        // Anything else (MIDI, unknown resources) is denied.
                                                        override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                                                            val permissionRequest = request ?: return
                                                            val ownerTab = tabs.firstOrNull {
                                                                it.webView === devToolsOwnerWebView
                                                            }
                                                            val resources = permissionRequest.resources?.toSet().orEmpty()
                                                            // Protected content (DRM): granted only
                                                            // when the user explicitly allowed it for
                                                            // this site in Site settings; denied
                                                            // otherwise (the historic behaviour).
                                                            if (resources == setOf(android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                                                                val drmHost = try {
                                                                    permissionRequest.origin?.host?.lowercase().orEmpty()
                                                                } catch (_: Exception) {
                                                                    ""
                                                                }
                                                                val drmAllowed = drmHost.isNotEmpty() &&
                                                                    liveSiteSettings.forHost(drmHost)?.protectedContent == true
                                                                if (drmAllowed) {
                                                                    permissionRequest.grant(
                                                                        arrayOf(android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
                                                                    )
                                                                } else {
                                                                    permissionRequest.deny()
                                                                }
                                                                return
                                                            }
                                                            val wantsAudio =
                                                                android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE in resources
                                                            val wantsVideo =
                                                                android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE in resources
                                                            val mediaResources = setOf(
                                                                android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE,
                                                                android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE
                                                            )
                                                            if (ownerTab == null || (!wantsAudio && !wantsVideo) ||
                                                                !mediaResources.containsAll(resources)
                                                            ) {
                                                                permissionRequest.deny()
                                                                return
                                                            }
                                                            val requestId = java.util.UUID.randomUUID().toString()
                                                            when {
                                                                wantsAudio && wantsVideo -> {
                                                                    pendingWebViewMediaRequestIds[permissionRequest] = requestId
                                                                    permissionHandler.handleWebsiteMediaRequest(
                                                                        tab = ownerTab,
                                                                        requestedOrigin = permissionRequest.origin.toString(),
                                                                        grant = { grantedResources ->
                                                                            permissionRequest.grant(grantedResources)
                                                                        },
                                                                        reject = { permissionRequest.deny() },
                                                                        requestId = requestId
                                                                    )
                                                                }
                                                                wantsVideo -> {
                                                                    pendingWebViewCameraRequestIds[permissionRequest] = requestId
                                                                    permissionHandler.handleWebsiteCameraRequest(
                                                                        tab = ownerTab,
                                                                        requestedOrigin = permissionRequest.origin.toString(),
                                                                        grant = {
                                                                            permissionRequest.grant(
                                                                                arrayOf(android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                                                                            )
                                                                        },
                                                                        reject = { permissionRequest.deny() },
                                                                        requestId = requestId
                                                                    )
                                                                }
                                                                else -> {
                                                                    pendingWebViewMicrophoneRequestIds[permissionRequest] = requestId
                                                                    permissionHandler.handleWebsiteMicrophoneRequest(
                                                                        tab = ownerTab,
                                                                        requestedOrigin = permissionRequest.origin.toString(),
                                                                        grant = {
                                                                            permissionRequest.grant(
                                                                                arrayOf(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                                                                            )
                                                                        },
                                                                        reject = { permissionRequest.deny() },
                                                                        requestId = requestId
                                                                    )
                                                                }
                                                            }
                                                        }

                                                        override fun onPermissionRequestCanceled(
                                                            request: android.webkit.PermissionRequest?
                                                        ) {
                                                            if (request != null) {
                                                                pendingWebViewMicrophoneRequestIds
                                                                    .remove(request)
                                                                    ?.let(permissionHandler::cancelWebsiteMicrophoneRequest)
                                                                pendingWebViewCameraRequestIds
                                                                    .remove(request)
                                                                    ?.let(permissionHandler::cancelWebsiteCameraRequest)
                                                                pendingWebViewMediaRequestIds
                                                                    .remove(request)
                                                                    ?.let(permissionHandler::cancelWebsiteMediaRequest)
                                                            }
                                                        }
                                                    }

                                                    // The DevTools panel does not expose a JavaScript bridge to page content.
                                                    // This separate legacy bridge is limited to the built-in WebRTC check.
                                                    addJavascriptInterface(
                                                        WebRtcTestBridge(
                                                            onResultCallback = { runId, result ->
                                                                scope.launch {
                                                                    if (webrtcRunId == runId) {
                                                                        webrtcResult = result
                                                                        webrtcRunId = null
                                                                        webrtcTestRunning = false
                                                                    }
                                                                }
                                                            }
                                                        ),
                                                        "WebRtcTestBridge"
                                                    )


                                                    // Password manager: accept messages only from HTTPS origins.
                                                    // Unlike addJavascriptInterface, WebMessageListener supplies
                                                    // the browser-verified source origin and frame status.
                                                    try {
                                                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                                            val passwordWebView = this
                                                            val passwordBridge = com.click.browser.engine.PasswordBridge { sourceOrigin, credentialOrigin, username, password ->
                                                                runOnUiThread {
                                                                    val offerTab = tabs.firstOrNull { it.webView === passwordWebView }
                                                                        ?: return@runOnUiThread
                                                                    if (offerTab.isIncognito || tabs.indexOf(offerTab) != activeTabIndex) return@runOnUiThread
                                                                    if (!com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                            sourceOrigin, passwordWebView.url.orEmpty()
                                                                        )
                                                                    ) return@runOnUiThread
                                                                    if (showPasswordSaveDialog || pendingPasswordSave != null || pendingGeckoPasswordSave != null) return@runOnUiThread
                                                                    val credentialHost = com.click.browser.engine.PasswordOriginPolicy.hostFromSecureOrigin(
                                                                        credentialOrigin
                                                                    ) ?: return@runOnUiThread
                                                                    scope.launch {
                                                                        val managerEnabled = try {
                                                                            com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity)
                                                                        } catch (_: Exception) { false }
                                                                        if (!managerEnabled) return@launch
                                                                        val offerAllowed = try {
                                                                            com.click.browser.engine.PasswordManager.saveOfferAllowed(
                                                                                this@MainActivity, credentialHost
                                                                            )
                                                                        } catch (_: Exception) { false }
                                                                        if (!offerAllowed) return@launch
                                                                        val currentOfferTab = tabs.firstOrNull { it.id == offerTab.id }
                                                                            ?: return@launch
                                                                        if (currentOfferTab.isIncognito ||
                                                                            tabs.indexOf(currentOfferTab) != activeTabIndex ||
                                                                            !com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                                sourceOrigin, passwordWebView.url.orEmpty()
                                                                            ) || showPasswordSaveDialog || pendingPasswordSave != null || pendingGeckoPasswordSave != null
                                                                        ) return@launch
                                                                        pendingPasswordSave = PendingPasswordSaveOffer(
                                                                            tabId = currentOfferTab.id,
                                                                            sourceOrigin = sourceOrigin,
                                                                            credential = com.click.browser.engine.SavedPassword(
                                                                                host = credentialHost,
                                                                                username = username,
                                                                                password = password,
                                                                                origin = credentialOrigin
                                                                            )
                                                                        )
                                                                        showPasswordSaveDialog = true
                                                                    }
                                                                }
                                                            }
                                                            WebViewCompat.addWebMessageListener(
                                                                this,
                                                                "PasswordBridge",
                                                                setOf("https://*"),
                                                                WebViewCompat.WebMessageListener { messageView, message, sourceOrigin, isMainFrame, _ ->
                                                                    val origin = sourceOrigin.toString()
                                                                    if (com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                            origin, messageView.url.orEmpty()
                                                                        )
                                                                    ) {
                                                                        passwordBridge.onMessage(origin, isMainFrame, message)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    } catch (e: Exception) {
                                                        android.util.Log.w("PasswordManager", "Secure password bridge unavailable", e)
                                                    }

                                                    // Config settings
                                                    settings.javaScriptEnabled = javaScriptEnabledGlobal
                                                    // On-device site data master switch
                                                    // (Site settings → On-device site data).
                                                    settings.domStorageEnabled = liveOnDeviceSiteDataEnabled
                                                    // The geolocation prompt callback above is
                                                    // the gate; the engine feature itself stays on.
                                                    // WebSettings exposes a setter only (no
                                                    // getter), so property syntax cannot resolve.
                                                    settings.setGeolocationEnabled(true)
                                                    // Privacy toggles (HTTPS-Only / night mode / data saver);
                                                    // MIXED_CONTENT_ALWAYS_ALLOW was removed — it contradicted HTTPS-Only.
                                                    this@MainActivity.applyPrivacyToggles(this)
                                                    settings.supportZoom()
                                                    settings.builtInZoomControls = true
                                                    settings.displayZoomControls = false

                                                            modeManager.applySettings(this, activeMode, forceDesktopMode || effectiveDesktopDefault, domStorageEnabled = liveOnDeviceSiteDataEnabled)
                                                            // Sharp View: full-density rendering
                                                            // (no artificial scale-down) so text
                                                            // & images stay crisp on high-DPI
                                                            // screens. Vector icons are already
                                                            // used throughout the UI.
                                                            if (liveSharpViewEnabled) setInitialScale(0)
                                                            // Experimental flags (click://flags) — AFTER mode settings
                                                            // so user-selected layout/zoom options override mode defaults.
                                                            // Consistent with the desktopDefault OR above: the flag
                                                            // participates in the mode decision, then fine-tunes it.
                                                            this@MainActivity.applyExperimentalFlags(this)
                                                            // Per-site desktop override for the initial URL.
                                                            this@MainActivity.applyPerSiteDesktop(this, currentTab.url)
                                                            this@MainActivity.applyPerSiteSettings(this, currentTab.url)
                                                            currentTab.webView = this
                                                            currentTab.browserSession?.let { session ->
                                                                if (!this@MainActivity.liveBrowserSessions.contains(session)) {
                                                                    this@MainActivity.liveBrowserSessions.add(session)
                                                                }
                                                            }
                                                            if (!this@MainActivity.liveWebViews.contains(this)) {
                                                                this@MainActivity.liveWebViews.add(this)
                                                            }

                                                            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                                                val scheme = try {
                                                                    android.net.Uri.parse(url).scheme?.lowercase()
                                                                } catch (_: Exception) { null }
                                                                if (scheme != "http" && scheme != "https") {
                                                                    Toast.makeText(this@MainActivity, "This download link is not supported.", Toast.LENGTH_SHORT).show()
                                                                } else {
                                                                    val fileName = android.webkit.URLUtil.guessFileName(
                                                                        url, contentDisposition, mimeType
                                                                    )
                                                                    val downloadMode = liveMode
                                                                    scope.launch {
                                                                        enqueueAndRecordDownload(
                                                                            url = url,
                                                                            fileName = fileName,
                                                                            userAgent = userAgent,
                                                                            mode = downloadMode,
                                                                            mimeType = mimeType
                                                                        )
                                                                    }
                                                                }
                                                            }

                                                            // WebView has no public native selection-action callback, so it
                                                            // deliberately offers no selected-text AI action.

                                                            // Long-press context menu (links + images).
                                                            // Attached once at WebView creation, so it works in
                                                            // every mode (Simple / Developer / Power / Advance).
                                                            // requestFocusNodeHref gives both the anchor URL
                                                            // ("url") and the image source ("src") for the
                                                            // long-pressed node; HitTestResult is the fallback.
                                                            // Returning false for plain text keeps the default
                                                            // text-selection behavior intact.
                                                            setOnLongClickListener { v ->
                                                                val wv = v as WebView
                                                                try {
                                                                    val handler = android.os.Handler(
                                                                        android.os.Looper.getMainLooper()
                                                                    )
                                                                    val msg = handler.obtainMessage()
                                                                    wv.requestFocusNodeHref(msg)
                                                                    val data = msg.data
                                                                    val hrefUrl = data.getString("url")
                                                                        ?.takeIf { it.isNotBlank() }
                                                                    val hrefSrc = data.getString("src")
                                                                        ?.takeIf { it.isNotBlank() }
                                                                    if (hrefUrl != null || hrefSrc != null) {
                                                                        longPressLinkUrl = hrefUrl
                                                                        longPressImageUrl = hrefSrc
                                                                        showLongPressMenu = true
                                                                        true
                                                                    } else {
                                                                        val result = wv.hitTestResult
                                                                        val extra = result.extra
                                                                            ?.takeIf { it.isNotBlank() }
                                                                        when (result.type) {
                                                                            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                                                                                longPressLinkUrl = extra
                                                                                longPressImageUrl = null
                                                                                showLongPressMenu = true
                                                                                true
                                                                            }
                                                                            WebView.HitTestResult.IMAGE_TYPE,
                                                                            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                                                                longPressImageUrl = extra
                                                                                longPressLinkUrl = null
                                                                                showLongPressMenu = true
                                                                                true
                                                                            }
                                                                            else -> false
                                                                        }
                                                                    }
                                                                } catch (_: Exception) {
                                                                    false
                                                                }
                                                            }

                                                            if (currentTab.url != "about:blank") {
                                                                loadUrl(currentTab.url)
                                                            }
                                                        }
                                                    }
                                                },
                                                update = { browserView ->
                                                    (browserView as? WebView)?.let { webView ->
                                                        webView.settings.javaScriptEnabled = javaScriptEnabledGlobal
                                                        // Re-apply privacy toggles with the freshest state on every recomposition
                                                        this@MainActivity.applyPrivacyToggles(
                                                            webView,
                                                            httpsMode,
                                                            forceNightModeWebsites,
                                                            dataSaverEnabled
                                                        )
                                                        // Re-apply experimental flags too.
                                                        this@MainActivity.applyExperimentalFlags(webView)
                                                    }
                                                }
                                            )
                                            // Prince's rule (14 Nov 2026): NO centre
                                            // "Loading page..." dialog over a web page,
                                            // in any mode — it is removed for good.
                                            // Load state still shows in the thin
                                            // address-bar progress line, and stopping a
                                            // load stays on the address bar's stop
                                            // control (onStopLoading).
                                            if (
                                                currentTab.engine == BrowserTabEngine.WEBVIEW &&
                                                currentTab.webViewNavigationStopRecovery &&
                                                !currentTab.hasCommittedContent
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(horizontal = 20.dp)
                                                        .fillMaxWidth(),
                                                    shape = RoundedCornerShape(20.dp),
                                                    color = theme.surface,
                                                    tonalElevation = 8.dp
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(20.dp),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Text(
                                                            "Loading stopped",
                                                            color = theme.onSurface,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            "Loading stopped before content appeared. Use Back or enter another address; retry isn't offered because the request type is unknown.",
                                                            color = theme.onSurface.copy(alpha = 0.8f)
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            if (currentTab.browserSession?.canGoBack() == true) {
                                                                TextButton(onClick = {
                                                                    currentTab.webViewNavigationStopRecovery = false
                                                                    currentTab.browserSession?.goBackIfPossible()
                                                                }) {
                                                                    Text("Back")
                                                                }
                                                            }
                                                            TextButton(onClick = {
                                                                currentTab.webViewNavigationStopRecovery = false
                                                                val homeDestination = homeUrl()
                                                                currentTab.url = homeDestination
                                                                currentTab.browserSession?.loadUrl(homeDestination)
                                                            }) {
                                                                Text("Home")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW &&
                                                currentTab.rendererRecoveryRequired
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(horizontal = 20.dp)
                                                        .fillMaxWidth(),
                                                    shape = RoundedCornerShape(20.dp),
                                                    color = theme.surface,
                                                    tonalElevation = 8.dp
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(20.dp),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Text(
                                                            "This page stopped rendering",
                                                            color = theme.onSurface,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        val isExtensionOptionsPage = currentTab.url.startsWith("moz-extension://", ignoreCase = true)
                                                        Text(
                                                            if (isExtensionOptionsPage) {
                                                                "This add-on settings page stopped rendering. Your previous webpage stays open in its own tab; close this tab or reload the settings page."
                                                            } else {
                                                                "The page address and browser history are still available. Reload the page or return to the previous page."
                                                            },
                                                            color = theme.onSurface.copy(alpha = 0.8f)
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            if (currentTab.canGoBack) {
                                                            TextButton(onClick = {
                                                                    currentTab.browserSession?.goBackIfPossible()
                                                                }) {
                                                                    Text("Back")
                                                                }
                                                            }
                                                            if (isExtensionOptionsPage && tabs.size > 1) {
                                                                TextButton(onClick = { closeTabAt(activeTabIndex) }) {
                                                                    Text("Close tab")
                                                                }
                                                            }
                                                            Button(onClick = {
                                                                currentTab.browserSession?.reload()
                                                            }) {
                                                                Text("Reload")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            val navigationFailure = currentTab.geckoNavigationFailure
                                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW &&
                                                !currentTab.rendererRecoveryRequired && navigationFailure != null
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(horizontal = 20.dp)
                                                        .fillMaxWidth(),
                                                    shape = RoundedCornerShape(20.dp),
                                                    color = theme.surface,
                                                    tonalElevation = 8.dp
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(20.dp),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Text(
                                                            if (navigationFailure.wasCancelled) "Loading stopped" else "Page couldn't load",
                                                            color = theme.onSurface,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            if (navigationFailure.wasCancelled) {
                                                                "This page did not finish loading, so Click hasn't marked it as loaded. You can go back, open Home, or enter another address."
                                                            } else {
                                                                "The page did not finish loading. Check your connection or return to the previous page."
                                                            },
                                                            color = theme.onSurface.copy(alpha = 0.8f)
                                                        )
                                                        navigationFailure.errorLabel?.let { errorLabel ->
                                                            Text(
                                                                text = "Reason: $errorLabel",
                                                                color = theme.onSurface.copy(alpha = 0.65f)
                                                            )
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            if (currentTab.canGoBack) {
                                                                TextButton(onClick = {
                                                                    currentTab.browserSession?.goBackIfPossible()
                                                                }) {
                                                                    Text("Back")
                                                                }
                                                            }
                                                            navigationFailure.retryUrl?.let { retryUrl ->
                                                                Button(onClick = {
                                                                    currentTab.geckoNavigationFailure = null
                                                                    currentTab.browserSession?.loadUrl(retryUrl)
                                                                }) {
                                                                    Text("Retry")
                                                                }
                                                            }
                                                            TextButton(onClick = {
                                                                currentTab.geckoNavigationFailure = null
                                                                currentTab.browserSession?.loadUrl(homeUrl())
                                                            }) {
                                                                Text("Home")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        // Foreground-return placeholder (Prince, 2026-12-03):
                                        // after an app resume or a tab switch, until this tab
                                        // paints again, cover the surface with its last captured
                                        // preview instead of a naked black/white void. The first
                                        // composite clears the flag (onRendererRecovery consumer)
                                        // and the live page takes over.
                                        if (currentTab.awaitingForegroundPaint &&
                                            currentTab.hasCommittedContent &&
                                            currentTab.engine == BrowserTabEngine.GECKOVIEW &&
                                            !currentTab.isIncognito
                                        ) {
                                            TabThumbnailStore.get(currentTab.id)?.let { previewBitmap ->
                                                Image(
                                                    bitmap = previewBitmap.asImageBitmap(),
                                                    contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                        }
                                    }
                                    }
                                    } // PageTransitionWrapper

                                // 5. FLOATING DEV DEBUG STATUS OVERLAY + DevTools toggle
                                // DevTools icon sits at the TOP-RIGHT corner (Prince's
                                // request); the diagnostics overlay hangs below it.
                                if (activeMode == BrowserMode.DEVELOPER &&
                                    currentTab.url.isNotBlank() && currentTab.url != "about:blank" &&
                                    ModeCapabilityRegistry.availability(
                                        feature = FeatureId.DEVTOOLS,
                                        mode = activeMode,
                                        engine = currentTab.engine,
                                        hasLoadedPage = currentTabHasLoadedWebPage()
                                    ).enabled
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        // DevTools panel toggle — top-right corner.
                                        IconButton(
                                            onClick = {
                                                if (showDevToolsSheet) closeDevToolsPanel()
                                                else requestDevToolsForCurrentTab()
                                            },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .background(
                                                    if (showDevToolsSheet) DevToolsPalette.selected
                                                    else DevToolsPalette.surface,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                        ) {
                                            Icon(
                                                Icons.Default.Code,
                                                contentDescription = "DevTools",
                                                tint = DevToolsPalette.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        if (showDebugOverlay) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            FloatingDebugOverlay(
                                                pageLoadTime = pageLoadTime
                                            )
                                        }
                                    }
                                }

                                // Browsing surface: floating glowing AI button (bottom-right)
                                // with quick popup (Ask Click AI · Summarize · Translate).
                                // Hidden in immersive fullscreen and on the home surface.
                                if (!immersiveMode && !showOverlays) {
                                    AiQuickFab(
                                        theme = theme,
                                        onAskAi = { if (tamperBlocked) showTamperDialog = true else showAiChat = true },
                                        onSummarize = { if (tamperBlocked) showTamperDialog = true else showAiChat = true },
                                        onTranslate = { handleFeature(FeatureId.TRANSLATE) },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 16.dp, bottom = 16.dp)
                                    )
                                }

                            }

                            // ---- Hoisted out of the overlay sections below ----
                            // These helpers are used by more than one overlay section
                            // (Settings reads the default-browser state/actions, and
                            // several screens clear the current mode’s data), so they
                            // live here in the main content scope instead of inside
                            // any single section.
                            // ---- Default browser: one-time first-launch prompt ----
                            // State + actions live here (after the restore dialog)
                            // so both this dialog and Settings can use them.
                            val isDefaultBrowser by isDefaultBrowserState.collectAsState()
                            var showDefaultBrowserPrompt by remember { mutableStateOf(false) }

                            /**
                             * Marks the first-launch prompt as shown so it
                             * never nags again (every exit path does this).
                             */
                            fun dismissDefaultBrowserPrompt() {
                                showDefaultBrowserPrompt = false
                                scope.launch {
                                    dataStore.edit { prefs ->
                                        prefs[AppSettings.DEFAULT_BROWSER_PROMPT_SHOWN] = true
                                    }
                                }
                            }

                            /**
                             * Launches the system "set Click as default
                             * browser" flow: the RoleManager role request on
                             * API 29+, else the system's Default-Apps page.
                             * Both paths are real — no dead button.
                             */
                            fun requestDefaultBrowser() {
                                if (DefaultBrowserHelper.canRequestRole(this@MainActivity)) {
                                    val roleIntent =
                                        DefaultBrowserHelper.requestRoleIntent(this@MainActivity)
                                    if (roleIntent != null) {
                                        defaultBrowserLauncher.launch(roleIntent)
                                        return
                                    }
                                }
                                DefaultBrowserHelper.openDefaultAppsSettings(this@MainActivity)
                            }

                            fun performCurrentModeDataClear() {
                                val modeToClear = activeMode
                                discardPendingTabUndoForMode(modeToClear)
                                CookieStore.clearAll()
                                currentTab.webView?.clearCache(true)
                                requestGeckoModeDataClear(modeToClear)
                                val historyScope = modeToClear.display().title
                                scope.launch {
                                    RecentlyClosedTabs.clearHistoryAndRecentlyClosedForMode(modeToClear) { historyMode ->
                                        repository.clearHistoryFor(historyMode)
                                    }
                                    Toast.makeText(
                                        this@MainActivity,
                                        "WebView cookies/cache and Gecko profile data clear requested for ${modeToClear.display().title}; $historyScope history and recently closed tabs cleared",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            /**
                             * Pushes the current Protection state into
                             * ProtectionRuntime and, when a Gecko runtime
                             * already exists, into its live content-blocking
                             * settings. WebView tabs pick the same state up
                             * through the live mirrors on their next settings
                             * application. Never creates the Gecko runtime.
                             */
                            fun applyProtectionSettings() {
                                val state = com.click.browser.engine.ProtectionState(
                                    level = protectionLevel,
                                    fingerprinting = fingerprintingProtection,
                                    blockThirdPartyCookies = blockThirdPartyCookies,
                                    safeBrowsing = safeBrowsingEnabled
                                )
                                liveProtectionLevel = protectionLevel
                                liveBlockThirdPartyCookies = blockThirdPartyCookies
                                liveSafeBrowsingEnabled = safeBrowsingEnabled
                                com.click.browser.engine.ProtectionRuntime.update(state)
                                com.click.browser.extensions.ExtensionBrowserRuntime.peek()?.let { existingRuntime ->
                                    com.click.browser.engine.ProtectionRuntime.applyToRuntime(existingRuntime, state)
                                }
                            }

                            /** Pushes the Secure DNS choice into SecureDnsRuntime
                             *  and, when a Gecko runtime already exists, into
                             *  its live TRR settings. Never creates the runtime. */
                            fun applySecureDnsSettings() {
                                val state = com.click.browser.engine.SecureDnsState(
                                    provider = secureDnsProvider,
                                    customUri = secureDnsCustomUri
                                )
                                com.click.browser.engine.SecureDnsRuntime.update(state)
                                com.click.browser.extensions.ExtensionBrowserRuntime.peek()?.let { existingRuntime ->
                                    com.click.browser.engine.SecureDnsRuntime.applyToRuntime(existingRuntime, state)
                                }
                            }

                            // ---- Browser overlay sections ----
                            // The sheets/dialogs below used to sit inline in this Box
                            // and pushed one onCreate lambda past the JVM 64 KB method
                            // limit (MethodTooLargeException). Each section is now a
                            // separate local composable; bodies moved verbatim, no
                            // behaviour change.

                            @Composable
                            fun BrowserSheetsLibrary() {
                            if (showTabsManager) {
                                key(thumbnailVersion) {
                                    TabSwitcherScreen(
                                        tabs = tabs,
                                        activeTabIndex = activeTabIndex,
                                        groups = switcherGroups,
                                        theme = theme,
                                        layout = tabSwitcherLayout,
                                        thumbnails = TabThumbnailStore.snapshot(),
                                        animationsEnabled = flagsUi.tabAnimations,
                                        onSelectTab = { idx ->
                                            activeTabIndex = idx
                                            showTabsManager = false
                                        },
                                        onCloseTab = { idx -> closeTabAt(idx) },
                                        onNewTab = {
                                            tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                                            activeTabIndex = tabs.size - 1
                                            // Jump straight into the new tab (every
                                            // other browser does); leaving the switcher
                                            // open over a new active tab confused the
                                            // flow (Prince, 2026-12-03).
                                            showTabsManager = false
                                        },
                                        onCloseAllTabs = { closeAllTabs() },
                                        onOpenRecentlyClosed = {
                                            showTabsManager = false
                                            showRecentTabs = true
                                        },
                                        onClose = { showTabsManager = false }
                                    )
                                }
                            }

                            // Overlays screens
                            if (showBookmarks) {
                                BookmarksScreen(
                                    repository = repository,
                                    onNavigate = { url ->
                                        val clean = cleanTrackingUrl(url)
                                        currentTab.url = clean
                                        currentTab.browserSession?.loadUrl(clean)
                                    },
                                    onClose = { showBookmarks = false }
                                )
                            }

                            if (showHistory) {
                                HistoryScreen(
                                    repository = repository,
                                    theme = theme,
                                    onNavigate = { url ->
                                        val clean = cleanTrackingUrl(url)
                                        currentTab.url = clean
                                        currentTab.browserSession?.loadUrl(clean)
                                    },
                                    onClearHistory = {
                                        val modeToClear = activeMode
                                        discardPendingTabUndoForMode(modeToClear)
                                        scope.launch {
                                            RecentlyClosedTabs.clearHistoryAndRecentlyClosedForMode(modeToClear) { historyMode ->
                                                repository.clearHistoryFor(historyMode)
                                            }
                                        }
                                    },
                                    onDeleteItem = { item ->
                                        scope.launch {
                                            runCatching { repository.removeHistoryItem(item) }
                                        }
                                    },
                                    onClose = { showHistory = false }
                                )
                            }

                            if (showDownloads) {
                                DownloadsScreen(
                                    repository = repository,
                                    mode = activeMode,
                                    resumeSignal = appResumeCount,
                                    onClose = { showDownloads = false },
                                    openWithRecordId = downloadsOpenWithRecordId,
                                    onOpenWithConsumed = { downloadsOpenWithRecordId = null }
                                )
                            }

                            if (showPlaylist) {
                                PlaylistScreen(
                                    playlistManager = playlistManager,
                                    onClose = { showPlaylist = false; playlistSeedUrl = null },
                                    seedUrl = playlistSeedUrl
                                )
                            }

                            // Live Stream player (ExoPlayer for HLS/DASH live streams).
                            if (showStreamPlayer) {
                                StreamPlayerScreen(
                                    onClose = { showStreamPlayer = false }
                                )
                            }

                            if (showInstalledAddonsPanel) {
                                val currentTabActions = if (
                                    currentTab.engine == BrowserTabEngine.GECKOVIEW && !currentTab.isIncognito
                                ) geckoTabActionsState.value[currentTab.id].orEmpty().associateBy { it.extensionId }
                                else emptyMap()
                                val panelItems = installedAddonPanelItems.map { addOn ->
                                    val action = currentTabActions[addOn.id]
                                    addOn.copy(
                                        toolbarAction = action?.let {
                                            InstalledAddonPanelAction(it.label, it.pageAction)
                                        }
                                    )
                                }
                                InstalledAddonsPanel(
                                    addOns = panelItems,
                                    isLoading = installedAddonPanelLoading,
                                    errorMessage = installedAddonPanelError,
                                    warningMessage = installedAddonPanelWarning,
                                    onRefresh = { refreshInstalledAddonPanel() },
                                    onOpenAction = { extensionId ->
                                        val tab = currentTab
                                        val action = geckoTabActionsState.value[tab.id]
                                            .orEmpty()
                                            .firstOrNull { it.extensionId == extensionId }
                                        if (tab.engine != BrowserTabEngine.GECKOVIEW || tab.isIncognito ||
                                            action == null || normalTabExtensionRouter?.clickAction(tab.id, action, tab.url) !=
                                            NormalTabActionDispatchResult.REQUESTED
                                        ) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "This add-on action is unavailable on the active regular tab.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            // Dispatch accepted: close the panel so
                                            // the add-on's popup (or page) opens in
                                            // front instead of behind this sheet,
                                            // and the tap has a visible result. A
                                            // background-only add-on simply runs —
                                            // before this, the panel stayed open
                                            // and the button looked dead (Prince's
                                            // device report, 29 Nov 2026).
                                            showInstalledAddonsPanel = false
                                        }
                                    },
                                    onOpenOptions = { extensionId ->
                                        val tab = currentTab
                                        ExtensionBrowserRuntime.get(applicationContext).webExtensionController.list().accept(
                                            { extensions ->
                                                runOnUiThread {
                                                    val extension = extensions.orEmpty().firstOrNull {
                                                        it.id == extensionId && canExposeExtensionActions(it)
                                                    }
                                                    val metadata = extension?.metaData
                                                    val optionsUrl = metadata?.let {
                                                        ExtensionInstallPolicy.safeExtensionOptionsPageUrl(
                                                            it.baseUrl,
                                                            it.optionsPageUrl
                                                        )
                                                    }
                                                    val baseUrl = metadata?.baseUrl?.takeIf { optionsUrl != null }
                                                    val policyBlocked = extension?.let {
                                                        effectivePolicyBlockers(it).isNotEmpty()
                                                    } ?: true
                                                    if (tabs.getOrNull(activeTabIndex)?.id != tab.id ||
                                                        tab.engine != BrowserTabEngine.GECKOVIEW || tab.isIncognito ||
                                                        extension == null || metadata?.enabled != true || policyBlocked ||
                                                        baseUrl == null || optionsUrl == null
                                                    ) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "This options page is unavailable or blocked by Click's safety policy.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        // No current-tab session is
                                                        // required here: everything
                                                        // needed came from the
                                                        // runtime-level list above,
                                                        // and the options page runs
                                                        // in the NEW tab's own
                                                        // session. An earlier guard
                                                        // refused with "Open options
                                                        // from an active regular
                                                        // Gecko tab" whenever the
                                                        // current tab had no live
                                                        // session attached (e.g.
                                                        // the home tab) — a dead
                                                        // end Prince hit on device
                                                        // (30 Nov 2026).
                                                        showInstalledAddonsPanel = false
                                                        val optionsTab = TabItem(
                                                            url = optionsUrl,
                                                            title = "${metadata?.name.orEmpty().ifBlank { "Add-on" }} Options",
                                                            initialEngine = BrowserTabEngine.GECKOVIEW
                                                        )
                                                        approvedExtensionOptionsBasesByTab[optionsTab.id] = baseUrl
                                                        tabs.add(optionsTab)
                                                        activeTabIndex = tabs.lastIndex
                                                    }
                                                }
                                            },
                                            {
                                                runOnUiThread {
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Couldn't verify this add-on's current options page.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                    },
                                    onToggleEnabled = { extensionId, enable ->
                                        try {
                                            val controller = ExtensionBrowserRuntime.get(applicationContext).webExtensionController
                                            controller.list().accept(
                                                { extensions ->
                                                    val target = extensions.orEmpty()
                                                        .firstOrNull { it.id == extensionId }
                                                    if (target == null ||
                                                        (enable && effectivePolicyBlockers(target).isNotEmpty())
                                                    ) {
                                                        runOnUiThread { refreshInstalledAddonPanel() }
                                                    } else {
                                                        val toggleResult = if (enable) {
                                                            controller.enable(
                                                                target,
                                                                org.mozilla.geckoview.WebExtensionController.EnableSource.USER
                                                            )
                                                        } else {
                                                            controller.disable(
                                                                target,
                                                                org.mozilla.geckoview.WebExtensionController.EnableSource.USER
                                                            )
                                                        }
                                                        toggleResult.accept(
                                                            { runOnUiThread { refreshInstalledAddonPanel() } },
                                                            { runOnUiThread { refreshInstalledAddonPanel() } }
                                                        )
                                                    }
                                                },
                                                { runOnUiThread { refreshInstalledAddonPanel() } }
                                            )
                                        } catch (_: Exception) {
                                            refreshInstalledAddonPanel()
                                        }
                                    },
                                    onOpenStore = {
                                        val tab = currentTab
                                        showInstalledAddonsPanel = false
                                        openExtensionStore(tab)
                                    },
                                    onOpenManager = {
                                        val tab = currentTab
                                        showInstalledAddonsPanel = false
                                        openExtensionManager(tab)
                                    },
                                    currentTabUsesGecko = currentTab.engine == BrowserTabEngine.GECKOVIEW,
                                    currentPageSupportsActions = com.click.browser.extensions.supportsNormalTabExtensionActions(currentTab.url),
                                    onDismiss = { showInstalledAddonsPanel = false }
                                )
                            }

                            if (showSiteInfoPanel) {
                                val siteHost = try {
                                    android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                                } catch (_: Exception) { "" }
                                // No state mutation during composition (Kilo
                                // SUGGESTION, PR #280): the open handler only
                                // sets the flag for a real host, and a blank
                                // host here simply renders nothing.
                                if (siteHost.isNotBlank()) {
                                    com.click.browser.ui.screens.SiteInfoPanel(
                                        host = siteHost,
                                        securityInfo = ConnectionSecurityPolicy.forPage(
                                            currentTab.url, currentTab.connectionSecurity
                                        ),
                                        trackersBlocked = currentTab.trackersBlocked,
                                        protectionOn = com.click.browser.engine.ProtectionRuntime.current.level !=
                                            com.click.browser.engine.ProtectionPolicy.LEVEL_OFF,
                                        protectionLevelLabel = com.click.browser.engine.ProtectionPolicy.levelLabel(
                                            com.click.browser.engine.ProtectionRuntime.current.level
                                        ),
                                        siteProtectionEnabled = !currentTab.trackingProtectionException,
                                        onToggleSiteProtection = { enabled ->
                                            setSiteTrackingProtection(currentTab, enabled)
                                        },
                                        onClearSiteData = {
                                            showSiteInfoPanel = false
                                            clearGeckoSiteData(siteHost)
                                        },
                                        onOpenSiteSettings = {
                                            showSiteInfoPanel = false
                                            showSiteSettings = true
                                        },
                                        onOpenPrivacyGuards = {
                                            showSiteInfoPanel = false
                                            showPrivacyGuards = true
                                        },
                                        onDismiss = { showSiteInfoPanel = false }
                                    )
                                }
                            }
                            val extensionPopup = geckoTabPopupState.value
                            if (currentTab.engine == BrowserTabEngine.GECKOVIEW &&
                                !currentTab.isIncognito && extensionPopup?.ownerTabId == currentTab.id
                            ) {
                                androidx.compose.ui.window.Dialog(
                                    onDismissRequest = {
                                        normalTabExtensionRouter?.closePopup(extensionPopup.session)
                                    }
                                ) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                                        shape = RoundedCornerShape(20.dp),
                                        color = theme.surface,
                                        tonalElevation = 8.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    extensionPopup.title,
                                                    modifier = Modifier.weight(1f),
                                                    color = theme.onSurface,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                IconButton(onClick = {
                                                    normalTabExtensionRouter?.closePopup(extensionPopup.session)
                                                }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Close add-on popup")
                                                }
                                            }
                                            when (extensionPopup.renderState) {
                                                // The GeckoView must exist from LOADING onward:
                                                // a GeckoSession cannot composite (onFirstComposite
                                                // -> READY) until it is attached to a view. Gating
                                                // the view on READY deadlocked every popup into
                                                // the FAILED card after the render timeout.
                                                com.click.browser.extensions.NormalTabExtensionPopupRenderState.LOADING,
                                                com.click.browser.extensions.NormalTabExtensionPopupRenderState.READY -> {
                                                    Box(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                                                        key(extensionPopup.session) {
                                                            AndroidView(
                                                                modifier = Modifier.fillMaxSize(),
                                                                factory = { popupContext ->
                                                                    org.mozilla.geckoview.GeckoView(popupContext).apply {
                                                                        setSession(extensionPopup.session)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                        if (extensionPopup.renderState ==
                                                            com.click.browser.extensions.NormalTabExtensionPopupRenderState.LOADING
                                                        ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .background(theme.surface),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.Center
                                                            ) {
                                                                CircularProgressIndicator()
                                                                Text("Loading add-on action…", modifier = Modifier.padding(start = 12.dp), color = theme.onSurface)
                                                            }
                                                        }
                                                    }
                                                }
                                                com.click.browser.extensions.NormalTabExtensionPopupRenderState.FAILED -> Column(
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(20.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    // Re-read mutable state at click time; the session token only
                                                    // identifies the popup this button was rendered for.
                                                    val expectedPopupSession = extensionPopup.session
                                                    val canRetryPopup = remember(expectedPopupSession) {
                                                        derivedStateOf {
                                                            val popupNow = geckoTabPopupState.value
                                                            val tabNow = tabs.getOrNull(activeTabIndex)
                                                            val actionNow = if (popupNow != null && tabNow != null) {
                                                                geckoTabActionsState.value[tabNow.id].orEmpty()
                                                                    .firstOrNull { it.extensionId == popupNow.extensionId }
                                                            } else null
                                                            popupNow != null && tabNow != null &&
                                                                popupNow.session === expectedPopupSession &&
                                                                com.click.browser.extensions.canRetryNormalTabExtensionPopup(
                                                                    isOwnerSelected = popupNow.ownerTabId == tabNow.id,
                                                                    hasAvailableAction = actionNow != null && normalTabExtensionRouter != null,
                                                                    currentUrl = tabNow.url,
                                                                    isPopupFailed = popupNow.renderState ==
                                                                        com.click.browser.extensions.NormalTabExtensionPopupRenderState.FAILED
                                                                )
                                                        }
                                                    }
                                                    Text("This add-on popup stopped loading or did not render. Your webpage is still open.", color = theme.onSurface)
                                                    androidx.compose.material3.TextButton(
                                                        enabled = canRetryPopup.value,
                                                        onClick = {
                                                            // Read State.value now rather than capturing the last
                                                            // composition snapshot; the popup may have changed before
                                                            // this event reaches the handler.
                                                            val popupAtClick = geckoTabPopupState.value
                                                            val tabAtClick = tabs.getOrNull(activeTabIndex)
                                                            val routerAtClick = normalTabExtensionRouter
                                                            val actionAtClick = if (popupAtClick != null && tabAtClick != null) {
                                                                geckoTabActionsState.value[tabAtClick.id].orEmpty()
                                                                    .firstOrNull { it.extensionId == popupAtClick.extensionId }
                                                            } else null
                                                            val canRetryNow = popupAtClick != null && tabAtClick != null &&
                                                                popupAtClick.session === expectedPopupSession &&
                                                                com.click.browser.extensions.canRetryNormalTabExtensionPopup(
                                                                    isOwnerSelected = popupAtClick.ownerTabId == tabAtClick.id,
                                                                    hasAvailableAction = actionAtClick != null && routerAtClick != null,
                                                                    currentUrl = tabAtClick.url,
                                                                    isPopupFailed = popupAtClick.renderState ==
                                                                        com.click.browser.extensions.NormalTabExtensionPopupRenderState.FAILED
                                                                )
                                                            if (!canRetryNow || actionAtClick == null || routerAtClick == null || popupAtClick == null || tabAtClick == null) {
                                                                Toast.makeText(
                                                                    this@MainActivity,
                                                                    "This add-on popup can no longer be retried. Your webpage is still open.",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            } else if (
                                                                routerAtClick.clickAction(tabAtClick.id, actionAtClick, tabAtClick.url) !=
                                                                com.click.browser.extensions.NormalTabActionDispatchResult.REQUESTED
                                                            ) {
                                                                Toast.makeText(
                                                                    this@MainActivity,
                                                                    "This add-on action could not be retried. Your webpage is still open.",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                            // On REQUESTED there is deliberately nothing
                                                            // else to do here: GeckoView answers the click
                                                            // asynchronously and the router builds a FRESH
                                                            // popup session, disposing this failed popup's
                                                            // state itself. Closing the old popup here
                                                            // raced that callback and could dismiss the
                                                            // brand-new popup instead of the failed one.
                                                        }
                                                    ) { Text("Try again") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // DevTools bottom sheet (Developer mode): dismissible,
                            // partially-expanded by default so the website stays
                            // visible above it. Opened via the top-right corner
                            // icon, the drawer DevTools entries, or the FAB menu.
                            if (showDevToolsSheet && activeMode == BrowserMode.DEVELOPER) {
                                val devToolsSheetState = rememberModalBottomSheetState(
                                    skipPartiallyExpanded = false
                                )
                                ModalBottomSheet(
                                    onDismissRequest = { closeDevToolsPanel() },
                                    sheetState = devToolsSheetState,
                                    dragHandle = { BottomSheetDefaults.DragHandle() },
                                    containerColor = DevToolsPalette.canvas
                                ) {
                                    DevToolsPanel(
                                        logs = logs,
                                        networkRequests = networkRequests,
                                        domSnapshot = devToolsDomSnapshot,
                                        selectedNodePath = devToolsSelectedNodePath,
                                        selectedStyles = devToolsSelectedStyles,
                                        sourcesList = sourcesList,
                                        renderedDomMarkup = devToolsRenderedDomMarkup,
                                        renderedDomLoading = devToolsRenderedDomLoading,
                                        pageSessionKey = "${currentTab.id}|${currentTab.url}|$devToolsSessionGeneration",
                                        pageMessagesCaptureConsented = devToolsConsoleMessagesConsent,
                                        selectedTab = devToolsTab,
                                        onTabSelected = { selectedTab ->
                                            if (devToolsTab != selectedTab) {
                                                invalidateDevToolsSession()
                                                devToolsConsoleMessagesConsent = false
                                                devToolsCaptureEnabled = false
                                                devToolsConsoleCaptureEnabled = false
                                                devToolsTargetWebView = null
                                                devToolsLogs.clear()
                                                devToolsNetwork.clear()
                                                devToolsSources.clear()
                                                devToolsDomSnapshot = null
                                                devToolsSelectedNodePath = null
                                                devToolsSelectedStyles = null
                                                devToolsDeviceInfo = null
                                                devToolsTab = selectedTab
                                            }
                                        },
                                        onPageMessagesCaptureConsentChanged = { enabled ->
                                            if (devToolsTargetIsGecko) {
                                                val canCapture = enabled && canInspectGeckoDevToolsPage(expectedTab = 1)
                                                if (!canCapture) devToolsConsoleCaptureGeneration += 1
                                                devToolsConsoleMessagesConsent = canCapture
                                                devToolsConsoleCaptureEnabled = canCapture
                                                if (canCapture) {
                                                    // Seed the panel with the bridge's
                                                    // buffered messages from this page.
                                                    currentGeckoDevToolsSession()?.let { session ->
                                                        com.click.browser.engine.DevToolsBridge.fetchConsoleHistory(session) { entries ->
                                                            if (devToolsConsoleCaptureEnabled &&
                                                                canInspectGeckoDevToolsPage(expectedTab = 1)
                                                            ) {
                                                                val existing = devToolsLogs
                                                                    .map { it.timestamp to it.message }
                                                                    .toSet()
                                                                entries.filter {
                                                                    (it.timestamp to it.message) !in existing
                                                                }.forEach { devToolsLogs.add(it) }
                                                                while (devToolsLogs.size > 500) {
                                                                    devToolsLogs.removeAt(0)
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    devToolsLogs.clear()
                                                    if (enabled) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "The webpage is no longer ready. Reopen DevTools after it finishes loading.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            } else {
                                                val canCapture = enabled && canInspectDevToolsPage(expectedTab = 1)
                                                if (!canCapture) devToolsConsoleCaptureGeneration += 1
                                                devToolsConsoleMessagesConsent = canCapture
                                                devToolsConsoleCaptureEnabled = canCapture
                                                if (!canCapture) {
                                                    devToolsLogs.clear()
                                                    if (enabled) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "The webpage is no longer ready. Reopen DevTools after it finishes loading.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        },
                                        onClearLogs = { logs.clear() },
                                        onClearNetwork = { networkRequests.clear() },
                                        onRefreshPageSnapshot = { refreshDevToolsPageSnapshot() },
                                        onSelectNode = { path -> selectDevToolsNode(path) },
                                        onRunConsoleCommand = { command, onResult ->
                                            runDevToolsConsoleCommand(command, onResult)
                                        },
                                        deviceInfo = devToolsDeviceInfo,
                                        onRefreshDeviceInfo = { refreshDevToolsDeviceInfo() },
                                        onRefreshSources = { refreshDevToolsSources() },
                                        onInspectRenderedDom = { inspectDevToolsRenderedDom() },
                                        onClearRenderedDom = {
                                            devToolsRenderedDomMarkup = null
                                            devToolsRenderedDomLoading = false
                                        },
                                        engineName = if (devToolsTargetIsGecko) "GeckoView" else "WebView",
                                        networkUnavailableNote = if (devToolsTargetIsGecko) {
                                            "Network request logging is not available on GeckoView tabs: " +
                                                "the engine does not expose a per-request stream to the app. " +
                                                "Elements, Console, Sources and Device work normally."
                                        } else null
                                    )
                                }
                            }

                            }

                            @Composable
                            fun BrowserSheetsPrompts() {
                            // click:// internal pages (chrome://-style) full-screen overlay.
                            if (showClickPage != null) {
                                ClickPageHost(
                                    pageKey = showClickPage!!,
                                    theme = theme,
                                    flags = flagsUi,
                                    versionName = BuildConfig.VERSION_NAME,
                                    versionCode = BuildConfig.VERSION_CODE,
                                    onFlagToggle = { meta, value ->
                                        scope.launch {
                                            dataStore.edit { prefs -> prefs[meta.key] = value }
                                            liveFlags = meta.set(liveFlags, value)
                                            flagsUi = liveFlags
                                            if (meta == ExperimentalFlags.Meta.BLOCK_SCREENSHOTS) {
                                                applyScreenshotFlag()
                                            }
                                            // Re-apply to all live WebViews right away.
                                            liveWebViews.forEach { wv ->
                                                try { applyExperimentalFlags(wv) } catch (_: Exception) { }
                                            }
                                            if (meta == ExperimentalFlags.Meta.DESKTOP_DEFAULT) {
                                                liveBrowserSessions.forEach { session ->
                                                    val tab = tabs.firstOrNull { it.browserSession === session }
                                                        ?: return@forEach
                                                    session.setWideLayout(wideLayoutEnabledForUrl(tab.url))
                                                }
                                                currentTab.browserSession?.reload()
                                            }
                                        }
                                    },
                                    onStringFlag = { key, value ->
                                        scope.launch {
                                            dataStore.edit { prefs -> prefs[key] = value }
                                            liveFlags = liveFlags.copy(customHomepage = value)
                                            flagsUi = liveFlags
                                            liveWebViews.forEach { wv ->
                                                try { applyExperimentalFlags(wv) } catch (_: Exception) { }
                                            }
                                        }
                                    },
                                    onOpenPage = { key ->
                                        when (ClickInternalPages.securityPageDestination(key)) {
                                            ClickInternalPages.SecurityPageDestination.CLICK_VPN -> {
                                                showClickPage = null
                                                showVpn = true
                                            }
                                            ClickInternalPages.SecurityPageDestination.V9_SHIELD -> {
                                                showClickPage = null
                                                showV9Shield = true
                                            }
                                            null -> when (key) {
                                                "settings" -> { showClickPage = null; showSettings = true }
                                                "history" -> { showClickPage = null; showHistory = true }
                                                "downloads" -> { showClickPage = null; showDownloads = true }
                                                "bookmarks" -> { showClickPage = null; showBookmarks = true }
                                                "newtab" -> {
                                                    showClickPage = null
                                                    tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                                                    activeTabIndex = tabs.size - 1
                                                }
                                                "cookies" -> { showClickPage = null; showCookieManager = true }
                                                else -> showClickPage = key
                                            }
                                        }
                                    },
                                    onClose = { showClickPage = null },
                                    onPlayGame = { gameId ->
                                        showClickPage = null
                                        showGamePlayer = gameId
                                    }
                                )
                            }

                            // Games: full-screen offline mini-game player.
                            if (showGamePlayer != null) {
                                GamePlayerScreen(
                                    gameId = showGamePlayer!!,
                                    theme = theme,
                                    onClose = { showGamePlayer = null }
                                )
                            }

                            // Confirm-exit dialog (flag).
                            if (showExitConfirm) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showExitConfirm = false },
                                    title = { androidx.compose.material3.Text("Exit Click Browser?") },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = { finish() }) {
                                            androidx.compose.material3.Text("Exit")
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = { showExitConfirm = false }) {
                                            androidx.compose.material3.Text("Stay")
                                        }
                                    }
                                )
                            }

                            if (showLocationSettings) {
                                LocationSettingsSheet(
                                    theme = theme,
                                    onClose = { showLocationSettings = false }
                                )
                            }


                            // External links arriving while the app is already
                            // running (onNewIntent): open each in a new
                            // foreground tab.
                            LaunchedEffect(Unit) {
                                pendingExternalUrl.collect { url ->
                                    if (url != null) {
                                        tabs.add(TabItem(url = url, title = "New Tab"))
                                        activeTabIndex = tabs.size - 1
                                        pendingExternalUrl.value = null
                                    }
                                }
                            }

                            // One-time default-browser prompt follows the first-run tour.
                            LaunchedEffect(onboardingReady, showOnboarding) {
                                if (onboardingReady && !showOnboarding) {
                                    isDefaultBrowserState.value =
                                        DefaultBrowserHelper.isDefaultBrowser(this@MainActivity)
                                    val shown =
                                        dataStore.data.first()[AppSettings.DEFAULT_BROWSER_PROMPT_SHOWN] == true
                                    if (!shown && !isDefaultBrowserState.value) {
                                        showDefaultBrowserPrompt = true
                                    }
                                }
                            }

                            if (showDefaultBrowserPrompt) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { dismissDefaultBrowserPrompt() },
                                    title = {
                                        androidx.compose.material3.Text("Make Click your default browser?")
                                    },
                                    text = {
                                        androidx.compose.material3.Text(
                                            "Links you tap in other apps will open right here in Click."
                                        )
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            dismissDefaultBrowserPrompt()
                                            requestDefaultBrowser()
                                        }) {
                                            androidx.compose.material3.Text("Set as default")
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            dismissDefaultBrowserPrompt()
                                        }) {
                                            androidx.compose.material3.Text("Not now")
                                        }
                                    }
                                )
                            }

                            // ---- Notifications: ask on open when still off ----
                            // Prince (13 Nov): "Notifications Click khulte
                            // user se karwao, taa ke user yes kare aur
                            // notifications milein." Shown after the
                            // default-browser prompt so the two never stack.
                            // "Not now" is remembered for a week; the prompt
                            // only returns while notifications are still off.
                            var showNotificationPrompt by remember { mutableStateOf(false) }
                            val notificationPromptLauncher =
                                androidx.activity.compose.rememberLauncherForActivityResult(
                                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                                ) { showNotificationPrompt = false }
                            fun dismissNotificationPrompt() {
                                showNotificationPrompt = false
                                scope.launch {
                                    dataStore.edit { prefs ->
                                        prefs[AppSettings.NOTIFICATION_PROMPT_DISMISSED_MS] =
                                            System.currentTimeMillis()
                                    }
                                }
                            }
                            LaunchedEffect(onboardingReady, showOnboarding, showDefaultBrowserPrompt) {
                                if (onboardingReady && !showOnboarding && !showDefaultBrowserPrompt) {
                                    // Respect the in-app master toggle: a user
                                    // who turned download notifications OFF in
                                    // Settings is never prompted (Kilo, PR #215).
                                    val userOptedIn =
                                        com.click.browser.engine.ClickDownloadNotifications
                                            .userEnabled(this@MainActivity)
                                    val notificationsReady =
                                        com.click.browser.engine.ClickDownloadNotifications
                                            .hasRuntimePermission(this@MainActivity) &&
                                            androidx.core.app.NotificationManagerCompat
                                                .from(this@MainActivity).areNotificationsEnabled()
                                    if (userOptedIn && !notificationsReady) {
                                        val dismissedMs = try {
                                            dataStore.data.first()[AppSettings.NOTIFICATION_PROMPT_DISMISSED_MS] ?: 0L
                                        } catch (_: Exception) {
                                            0L
                                        }
                                        val weekMs = 7L * 24 * 60 * 60 * 1000
                                        if (dismissedMs == 0L ||
                                            System.currentTimeMillis() - dismissedMs > weekMs
                                        ) {
                                            showNotificationPrompt = true
                                        }
                                    }
                                }
                            }
                            // Composition is gated on the other prompts too:
                            // the effect above only *sets* the flag while they
                            // are hidden, but the default-browser prompt can
                            // appear afterwards — never stack two dialogs
                            // (Kilo, PR #215). The flag survives, so this
                            // prompt shows once the other one is gone.
                            if (showNotificationPrompt && !showDefaultBrowserPrompt && !showOnboarding) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { dismissNotificationPrompt() },
                                    title = {
                                        androidx.compose.material3.Text("Turn on notifications?")
                                    },
                                    text = {
                                        androidx.compose.material3.Text(
                                            "Click uses notifications to show download progress, " +
                                                "finished downloads and app updates. Without them, " +
                                                "downloads finish silently and you cannot see their status."
                                        )
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            showNotificationPrompt = false
                                            if (android.os.Build.VERSION.SDK_INT >=
                                                android.os.Build.VERSION_CODES.TIRAMISU &&
                                                !com.click.browser.engine.ClickDownloadNotifications
                                                    .hasRuntimePermission(this@MainActivity)
                                            ) {
                                                notificationPromptLauncher.launch(
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                )
                                            } else {
                                                // Runtime permission is not the
                                                // blocker (older Android, or the
                                                // app switch is off): deep-link
                                                // to Click's notification settings.
                                                val settingsIntent = android.content.Intent(
                                                    android.provider.Settings
                                                        .ACTION_APP_NOTIFICATION_SETTINGS
                                                ).apply {
                                                    putExtra(
                                                        android.provider.Settings.EXTRA_APP_PACKAGE,
                                                        packageName
                                                    )
                                                }
                                                runCatching { startActivity(settingsIntent) }
                                            }
                                        }) {
                                            androidx.compose.material3.Text("Allow notifications")
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(
                                            onClick = { dismissNotificationPrompt() }
                                        ) {
                                            androidx.compose.material3.Text("Not now")
                                        }
                                    }
                                )
                            }

                            // ---- Search-engine picker (address-bar badge) ----
                            // Prince (13 Nov): tapping the search-engine icon
                            // in the address bar must show ALL engines; the
                            // pick switches this mode's default engine and
                            // the badge updates with it.
                            if (showSearchEnginePicker) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showSearchEnginePicker = false },
                                    title = {
                                        androidx.compose.material3.Text("Search engine")
                                    },
                                    text = {
                                        androidx.compose.foundation.layout.Column(
                                            modifier = Modifier.verticalScroll(rememberScrollState())
                                        ) {
                                            ModePersonalization.allSearchEngines.forEach { engine ->
                                                androidx.compose.foundation.layout.Row(
                                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            showSearchEnginePicker = false
                                                            currentSearchEngineSetting = engine
                                                            scope.launch {
                                                                ModePersonalization.setSearchEngine(
                                                                    this@MainActivity,
                                                                    activeMode,
                                                                    engine
                                                                )
                                                            }
                                                        }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    androidx.compose.material3.RadioButton(
                                                        selected = engine == currentSearchEngineSetting,
                                                        onClick = null
                                                    )
                                                    androidx.compose.material3.Text(
                                                        engine,
                                                        modifier = Modifier.padding(start = 8.dp)
                                                    )
                                                }
                                            }
                                            // User-added custom engines: selectable,
                                            // and removable right here.
                                            customSearchEngines.forEach { custom ->
                                                androidx.compose.foundation.layout.Row(
                                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            showSearchEnginePicker = false
                                                            currentSearchEngineSetting = custom.name
                                                            scope.launch {
                                                                ModePersonalization.setSearchEngine(
                                                                    this@MainActivity,
                                                                    activeMode,
                                                                    custom.name
                                                                )
                                                            }
                                                        }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    androidx.compose.material3.RadioButton(
                                                        selected = custom.name == currentSearchEngineSetting,
                                                        onClick = null
                                                    )
                                                    androidx.compose.material3.Text(
                                                        custom.name,
                                                        modifier = Modifier.padding(start = 8.dp).weight(1f)
                                                    )
                                                    androidx.compose.material3.IconButton(
                                                        onClick = {
                                                            scope.launch {
                                                                com.click.browser.engine.CustomSearchEngines.remove(
                                                                    this@MainActivity, activeMode, custom.name
                                                                )
                                                                if (currentSearchEngineSetting == custom.name) {
                                                                    val fallback = ModePersonalization.defaultSearchEngine(activeMode)
                                                                    currentSearchEngineSetting = fallback
                                                                    ModePersonalization.setSearchEngine(
                                                                        this@MainActivity, activeMode, fallback
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    ) {
                                                        androidx.compose.material3.Icon(
                                                            androidx.compose.material.icons.Icons.Default.Delete,
                                                            contentDescription = "Remove ${custom.name}"
                                                        )
                                                    }
                                                }
                                            }
                                            androidx.compose.material3.TextButton(
                                                onClick = {
                                                    customEngineError = null
                                                    showAddCustomEngine = true
                                                }
                                            ) {
                                                androidx.compose.material3.Text("Add custom engine")
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(
                                            onClick = { showSearchEnginePicker = false }
                                        ) {
                                            androidx.compose.material3.Text("Close")
                                        }
                                    }
                                )
                            }

                            }

                            // ---- Add custom search engine ----
                            if (showAddCustomEngine) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showAddCustomEngine = false },
                                    title = { androidx.compose.material3.Text("Add custom engine") },
                                    text = {
                                        androidx.compose.foundation.layout.Column {
                                            androidx.compose.material3.OutlinedTextField(
                                                value = customEngineNameInput,
                                                onValueChange = { customEngineNameInput = it },
                                                label = { androidx.compose.material3.Text("Name") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            androidx.compose.material3.OutlinedTextField(
                                                value = customEngineTemplateInput,
                                                onValueChange = { customEngineTemplateInput = it },
                                                label = { androidx.compose.material3.Text("Search URL") },
                                                placeholder = { androidx.compose.material3.Text("https://example.com/search?q=%s") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            androidx.compose.material3.Text(
                                                "Use %s where the search words go.",
                                                fontSize = 11.sp,
                                                color = theme.onSurface.copy(alpha = 0.6f)
                                            )
                                            customEngineError?.let { err ->
                                                androidx.compose.material3.Text(
                                                    err,
                                                    fontSize = 12.sp,
                                                    color = androidx.compose.material3.MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(
                                            onClick = {
                                                val candidate = com.click.browser.engine.CustomSearchEngine(
                                                    customEngineNameInput.trim(),
                                                    customEngineTemplateInput.trim()
                                                )
                                                val error = com.click.browser.engine.CustomSearchEngines.validate(
                                                    candidate.name, candidate.template, customSearchEngines
                                                )
                                                if (error != null) {
                                                    customEngineError = error
                                                } else {
                                                    showAddCustomEngine = false
                                                    customEngineNameInput = ""
                                                    customEngineTemplateInput = ""
                                                    currentSearchEngineSetting = candidate.name
                                                    scope.launch {
                                                        com.click.browser.engine.CustomSearchEngines.add(
                                                            this@MainActivity, activeMode, candidate
                                                        )
                                                        ModePersonalization.setSearchEngine(
                                                            this@MainActivity, activeMode, candidate.name
                                                        )
                                                    }
                                                }
                                            }
                                        ) { androidx.compose.material3.Text("Add") }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(
                                            onClick = { showAddCustomEngine = false }
                                        ) { androidx.compose.material3.Text("Cancel") }
                                    }
                                )
                            }

                            @Composable
                            fun BrowserSheetsSettings() {
                            if (showSettings) {
                                SettingsScreen(
                                    theme = theme,
                                    lightThemeVariant = lightThemeVariant,
                                    onLightThemeVariantChange = { variant ->
                                        lightThemeVariant = variant
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.LIGHT_THEME_VARIANT] = variant.id
                                            }
                                        }
                                    },
                                    autoRotateThemes = autoRotateThemes,
                                    onToggleAutoRotateThemes = { enabled ->
                                        autoRotateThemes = enabled
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.AUTO_ROTATE_THEMES] = enabled
                                            }
                                        }
                                    },
                                    themeMode = themeMode,
                                    onThemeModeChange = { mode ->
                                        val normalized = ThemeController.normalize(mode)
                                        themeMode = normalized
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.THEME_MODE] = normalized
                                                prefs[AppSettings.APPEARANCE_MODE] = normalized
                                                prefs[AppSettings.UI_DARK_MODE] =
                                                    normalized == ThemeController.MODE_DARK
                                            }
                                        }
                                    },
                                    wallpaperUri = wallpaperUri,
                                    onWallpaperChange = { uri ->
                                        wallpaperUri = uri
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                if (uri == null) prefs.remove(AppSettings.WALLPAPER_URI)
                                                else prefs[AppSettings.WALLPAPER_URI] = uri
                                            }
                                        }
                                    },
                                    activeMode = activeMode,
                                    onModeChange = { mode ->
                                        // Mode switch needs restart — ask first via dialog.
                                        if (activeMode != mode) {
                                            pendingModeSwitch = mode
                                        } else {
                                            Toast.makeText(this@MainActivity, "Already in ${mode.display().title}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    currentSearchEngineSetting = currentSearchEngineSetting,
                                    customSearchEngines = customSearchEngines,
                                    onSearchEngineChange = { engine ->
                                        val offered = ModePersonalization.searchEngines(activeMode) +
                                            customSearchEngines.map { it.name }
                                        if (engine in offered) {
                                            currentSearchEngineSetting = engine
                                            scope.launch {
                                                ModePersonalization.setSearchEngine(this@MainActivity, activeMode, engine)
                                            }
                                        }
                                    },
                                    addressBarPosition = if (flagsUi.bottomAddressBar) "bottom" else "top",
                                    onAddressBarPositionChange = { pos ->
                                        val bottom = pos == "bottom"
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[ExperimentalFlags.K_BOTTOM_ADDRESS_BAR] = bottom
                                            }
                                            liveFlags = liveFlags.copy(bottomAddressBar = bottom)
                                            flagsUi = liveFlags
                                        }
                                    },
                                    onCustomizeMenu = { showSettings = false; showMenuCustomize = true },
                                    // Default browser: live status + the same
                                    // system flow as the first-launch prompt.
                                    isDefaultBrowser = isDefaultBrowser,
                                    onSetDefaultBrowser = { requestDefaultBrowser() },
                                    // Brave-style sections: Protection and
                                    // Privacy & Safety are dedicated screens.
                                    protectionLevel = protectionLevel,
                                    onOpenProtection = { showSettings = false; showProtectionSettings = true },
                                    onOpenPrivacySafety = { showSettings = false; showPrivacySafety = true },
                                    // Passwords & Autofill section (Vivaldi parity,
                                    // Prince 3 Dec 2026): these screens existed but
                                    // were buried two levels deep — now top-level.
                                    onOpenPasswordManager = { showSettings = false; requestPasswordManagerAccess() },
                                    onOpenPaymentMethods = { showSettings = false; showPaymentMethods = true },
                                    onOpenAddresses = { showSettings = false; showAddresses = true },
                                    onOpenPrivacySecurity = { showSettings = false; showPrivacySecurity = true },
                                    // Tabs + Start Page pages (hoisted state).
                                    tabSwitcherLayout = tabSwitcherLayout,
                                    onTabSwitcherLayoutChange = { setTabSwitcherLayout(it) },
                                    restoreTabsOnStartup = restoreTabsOnStartup,
                                    onRestoreTabsOnStartupChange = { setRestoreTabsOnStartup(it) },
                                    homeNewsFeedEnabled = homeNewsFeedEnabled,
                                    onHomeNewsFeedEnabledChange = { setHomeNewsFeedEnabled(it) },
                                    customHomepage = flagsUi.customHomepage,
                                    onCustomHomepageChange = { value ->
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[ExperimentalFlags.K_CUSTOM_HOMEPAGE] = value
                                            }
                                            liveFlags = liveFlags.copy(customHomepage = value)
                                            flagsUi = liveFlags
                                        }
                                    },
                                    onOpenSiteSettingsHub = { showSettings = false; showSiteSettingsList = true },
                                    onOpenPrivacyGuards = { showSettings = false; showPrivacyGuards = true },
                                    onOpenSecureDns = { showSettings = false; showV9Shield = true },
                                    onOpenAdvancedSecurity = { showSettings = false; showAdvancedSecurity = true },
                                    onOpenUserscripts = { showSettings = false; showUserscripts = true },
                                    onOpenExtensionsFromSettings = { showSettings = false; requestExtensionsForTab(currentTab) },
                                    dataSaver = dataSaverEnabled,
                                    onToggleDataSaver = { dataSaverEnabled = it },
                                    currentTabEngine = currentTab.engine,
                                    backgroundAudioEnabled = backgroundAudioEnabled,
                                    onToggleBackgroundAudio = { v ->
                                        backgroundAudioEnabled = v
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.BACKGROUND_AUDIO_ENABLED] = v
                                            }
                                        }
                                    },
                                    // Background news notifications (opt-in).
                                    newsNotificationsEnabled = newsNotificationsEnabled,
                                    onToggleNewsNotifications = { setNewsNotificationsEnabled(it) },
                                    newsTopics = newsTopics,
                                    onNewsTopicsChange = { topics ->
                                        newsTopics = topics
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.NEWS_NOTIFICATION_TOPICS] = topics
                                            }
                                        }
                                    },
                                    globalTextScale = globalTextScale,
                                    onGlobalTextScaleChange = { v ->
                                        val clamped = com.click.browser.engine.TextScaleStore.clamp(v)
                                        globalTextScale = clamped
                                        liveGlobalTextScale = clamped
                                        scope.launch {
                                            com.click.browser.engine.TextScaleStore.setGlobal(this@MainActivity, clamped)
                                        }
                                    },
                                    animationsEnabled = flagsUi.tabAnimations,
                                    onToggleAnimations = { enabled ->
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[ExperimentalFlags.K_TAB_ANIMATIONS] = enabled
                                            }
                                            liveFlags = liveFlags.copy(tabAnimations = enabled)
                                            flagsUi = liveFlags
                                        }
                                    },
                                    advanceIntroEnabled = advanceIntroEnabled,
                                    onToggleAdvanceIntro = { v ->
                                        advanceIntroEnabled = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.ADVANCE_INTRO_ENABLED] = v } }
                                    },
                                    sharpViewEnabled = sharpViewEnabled,
                                    onToggleSharpView = { v ->
                                        sharpViewEnabled = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.SHARP_VIEW_ENABLED] = v } }
                                        // Applies on next page load; reload now so the
                                        // user sees the change immediately.
                                        currentTab.browserSession?.reload()
                                    },
                                    onOpenTabGroups = { showSettings = false; showTabGroups = true },
                                    onOpenAccessibility = { showSettings = false; showAccessibility = true },
                                    onOpenLanguage = { showSettings = false; showLanguage = true },
                                    onOpenDownloadSettings = { showSettings = false; showDownloadSettings = true },
                                    onOpenReports = { showSettings = false; showReports = true },
                                    onOpenCatLog = { showSettings = false; showClickDiagnostics = true },
                                    aiApiKey = aiApiKey,
                                    builtInKeyActive = BuildConfig.GROQ_API_KEY_OBF.isNotBlank(),
                                    onAiApiKeyChange = { v ->
                                        aiApiKey = v
                                        // Auto-detect provider from the key prefix.
                                        if (v.isNotBlank()) aiProvider = AppSettings.detectProvider(v)
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.AI_API_KEY] = v
                                                prefs[AppSettings.AI_PROVIDER] = aiProvider
                                            }
                                        }
                                    },
                                    aiProvider = aiProvider,
                                    onAiProviderChange = { v ->
                                        aiProvider = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.AI_PROVIDER] = v } }
                                    },
                                    aiModel = aiModel,
                                    onAiModelChange = { v ->
                                        aiModel = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.AI_MODEL] = v } }
                                    },
                                    onOpenPrivacyPolicy = { showSettings = false; showPrivacyPolicy = true },
                                    onOpenLicenses = { showSettings = false; showLicenses = true },
                                    onOpenHelpFeedback = { showSettings = false; showHelp = true },
                                    onClose = { showSettings = false }
                                )
                            }

                            }

                            @Composable
                            fun BrowserSheetsSettingsScreens() {
                            // Tool details overlays for Premium modules
                            if (showMusicDetails) {
                                InteractiveMusicPlayerDialog(onClose = { showMusicDetails = false })
                            }
                            if (showVideoDetails) {
                                InteractiveVideoPlayerDialog(onClose = { showVideoDetails = false })
                            }
                            if (showPdfDetails) {
                                InteractivePdfReaderDialog(onClose = { showPdfDetails = false })
                            }
                            if (showImageDetails) {
                                InteractiveImageGalleryDialog(onClose = { showImageDetails = false })
                            }
                            if (showQuickTogglesDialog) {
                                val quickToggleAdBlock = com.click.browser.engine.QuickTogglesAvailabilityPolicy.adBlockState(
                                    engine = currentTab.engine,
                                    globalEnabled = adBlockerEnabled,
                                    siteOverride = siteSettings.forHost(hostOfUrl(currentTab.url))?.adBlock
                                )
                                QuickTogglesDialog(
                                    engine = currentTab.engine,
                                    isPrivate = currentTab.isIncognito,
                                    adblock = quickToggleAdBlock.checked,
                                    adblockToggleEnabled = quickToggleAdBlock.toggleEnabled,
                                    adblockSiteOverrideActive = quickToggleAdBlock.siteOverrideActive,
                                    onToggleAdblock = { enabled ->
                                        adBlockerEnabled = enabled
                                        liveAdBlockerEnabled = enabled
                                        if (currentTab.url.isNotBlank() && currentTab.url != "about:blank") {
                                            currentTab.browserSession?.reload()
                                        }
                                    },
                                    javaScriptEnabled = javaScriptEnabledGlobal,
                                    onToggleJavaScript = { enabled ->
                                        javaScriptEnabledGlobal = enabled
                                        (liveWebViews + listOfNotNull(currentTab.webView)).distinct().forEach { webView ->
                                            runCatching { webView.settings.javaScriptEnabled = enabled }
                                        }
                                        if (currentTab.url.isNotBlank() && currentTab.url != "about:blank") {
                                            currentTab.browserSession?.reload()
                                        }
                                    },
                                    dataSaverEnabled = dataSaverEnabled,
                                    onToggleDataSaver = { enabled ->
                                        dataSaverEnabled = enabled
                                        liveDataSaver = enabled
                                        (liveWebViews + listOfNotNull(currentTab.webView)).distinct().forEach { webView ->
                                            runCatching {
                                                applyPrivacyToggles(webView, liveHttpsMode, liveNightMode, enabled)
                                            }
                                        }
                                        if (currentTab.url.isNotBlank() && currentTab.url != "about:blank") {
                                            currentTab.browserSession?.reload()
                                        }
                                    },
                                    httpsMode = httpsMode,
                                    onCycleHttpsMode = {
                                        val nextMode = when (httpsMode) {
                                            "off" -> "standard"
                                            "standard" -> "strict"
                                            else -> "off"
                                        }
                                        httpsMode = nextMode
                                        liveHttpsMode = nextMode
                                        scope.launch {
                                            dataStore.edit { prefs -> prefs[AppSettings.HTTPS_MODE] = nextMode }
                                        }
                                    },
                                    onOpenExtensionBrowser = {
                                        showQuickTogglesDialog = false
                                        requestExtensionsForTab(currentTab)
                                    },
                                    onOpenSiteSettings = {
                                        if (!currentTab.isIncognito && currentTab.url.startsWith("http")) {
                                            showQuickTogglesDialog = false
                                            showSiteSettings = true
                                        }
                                    },
                                    onClose = { showQuickTogglesDialog = false }
                                )
                            }
                            externalAppPrompt?.let { prompt ->
                                AlertDialog(
                                    onDismissRequest = { externalAppPrompt = null },
                                    title = { Text("Open in ${prompt.appLabel}?") },
                                    text = {
                                        Text(
                                            "This website wants to continue in the " +
                                                "${prompt.appLabel} app. Open it to carry on " +
                                                "there, or stay here in Click."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            externalAppPrompt = null
                                            val launched = runCatching {
                                                this@MainActivity.startActivity(prompt.intent)
                                            }.isSuccess
                                            if (!launched) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "${prompt.appLabel} could not be opened.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }) { Text("Open") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { externalAppPrompt = null }) {
                                            Text("Stay here")
                                        }
                                    }
                                )
                            }
                            if (showPostInstallGeckoSwitchConfirmation) {
                                AlertDialog(
                                    onDismissRequest = {
                                        showPostInstallGeckoSwitchConfirmation = false
                                        pendingGeckoSwitchTabId = null
                                        pendingInstalledExtensionName = null
                                    },
                                    title = { Text("Use ${pendingInstalledExtensionName ?: "the installed add-on"} in this tab?") },
                                    text = {
                                        Text(
                                            "The add-on is installed. To use it on this page, Click must reload this same tab in GeckoView. WebView cookies, sign-ins, page history and in-memory page state do not transfer; you may need to sign in again. You can keep this page in WebView instead."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val tabId = pendingGeckoSwitchTabId
                                            pendingGeckoSwitchTabId = null
                                            pendingInstalledExtensionName = null
                                            showPostInstallGeckoSwitchConfirmation = false
                                            val tab = tabs.firstOrNull { it.id == tabId }
                                            if (tab == null || tab.id != currentTab.id || tab.isIncognito || tab.engine != BrowserTabEngine.WEBVIEW) {
                                                Toast.makeText(this@MainActivity, "The original tab is no longer selected. The add-on remains installed; no page was switched.", Toast.LENGTH_LONG).show()
                                                return@TextButton
                                            }
                                            val url = (tab.browserSession as? WebViewBrowserTabSession)?.webView?.url
                                                ?.takeIf { it.isNotBlank() } ?: tab.url
                                            if (!isSupportedGeckoTabUrl(url)) {
                                                Toast.makeText(this@MainActivity, "This page cannot be reopened in GeckoView. The add-on remains installed.", Toast.LENGTH_LONG).show()
                                            } else if (replaceTabEngine(tab, BrowserTabEngine.GECKOVIEW)) {
                                                Toast.makeText(this@MainActivity, "Reloading this same tab in GeckoView. WebView state was not transferred.", Toast.LENGTH_LONG).show()
                                            }
                                        }) { Text("Reload this tab in GeckoView") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            showPostInstallGeckoSwitchConfirmation = false
                                            pendingGeckoSwitchTabId = null
                                            pendingInstalledExtensionName = null
                                        }) { Text("Keep WebView") }
                                    }
                                )
                            }
                            if (showPrivacyPolicy) {
                                PrivacyPolicyDialog(onClose = { showPrivacyPolicy = false })
                            }
                            if (showLicenses) {
                                com.click.browser.ui.screens.OpenSourceLicensesScreen(
                                    theme = theme,
                                    onClose = { showLicenses = false }
                                )
                            }
                            if (showAboutApp) {
                                AboutAppDialog(onClose = { showAboutApp = false })
                            }
                            // V9 Shield screen (DNS protection + resolver + profile identities).
                            if (showV9Shield) {
                                V9ShieldScreen(onClose = { showV9Shield = false })
                            }
                            // Click VPN screen (full IP tunnel via sing-box).
                            if (showVpn) {
                                com.click.browser.ui.screens.VpnScreen(
                                    onClose = { showVpn = false })
                            }
                            // Help & Feedback (FAQ + email to Prince).
                            if (showHelp) {
                                com.click.browser.ui.screens.HelpFeedbackScreen(
                                    theme = theme,
                                    onClose = { showHelp = false }
                                )
                            }
                            // Password manager: saved-logins list.
                            if (showPasswordManager && com.click.browser.engine.PasswordAccessPolicy.canOpenVault(
                                    deviceAuthenticationAvailable =
                                        com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity),
                                    deviceAuthenticated = passwordManagerAuthenticated
                                )
                            ) {
                                com.click.browser.ui.screens.PasswordManagerScreen(
                                    theme = theme,
                                    onClose = {
                                        showPasswordManager = false
                                        passwordManagerAuthenticatedFlow.value = false
                                    }
                                )
                            }
                            // Privacy & Security overview and account/password hub.
                            if (showPrivacySecurity) {
                                com.click.browser.ui.screens.PrivacySecurityScreen(
                                    theme = theme,
                                    currentUrl = currentTab.url,
                                    connectionSecurity = currentTab.connectionSecurity,
                                    adBlockStatusLabel = adBlockStatus.label,
                                    adBlockStatusActive = adBlockStatus.active,
                                    dnsProtectionActive = shieldActive,
                                    isPrivateTab = currentTab.isIncognito,
                                    currentSiteControlsAvailable = !currentTab.isIncognito ||
                                        currentTab.engine == BrowserTabEngine.GECKOVIEW,
                                    onOpenPaymentMethods = { showPaymentMethods = true },
                                    onOpenPasswords = { requestPasswordManagerAccess() },
                                    onOpenCurrentSiteSettings = { showSiteSettings = true },
                                    onOpenAllSiteSettings = {
                                        siteSettingsReturnToAdvancedSecurity = false
                                        showSiteSettingsList = true
                                    },
                                    onOpenCookieManager = { showCookieManager = true },
                                    onOpenV9Shield = { showV9Shield = true },
                                    onOpenPrivacyGuards = { showPrivacyGuards = true },
                                    onOpenAdvancedSecurity = { showAdvancedSecurity = true },
                                    onClearAllCurrentModeData = ::performCurrentModeDataClear,
                                    onClose = { showPrivacySecurity = false }
                                )
                            }
                            if (showAdvancedSecurity) {
                                com.click.browser.ui.screens.AdvancedSecurityScreen(
                                    theme = theme,
                                    onOpenSiteSettings = {
                                        siteSettingsReturnToAdvancedSecurity = true
                                        showAdvancedSecurity = false
                                        showSiteSettingsList = true
                                    },
                                    onClose = { showAdvancedSecurity = false },
                                    onFixApplied = { checkId ->
                                        when (checkId) {
                                            "https" -> httpsMode = "standard"
                                            "strip_params" -> stripTrackingParams = true
                                        }
                                    },
                                    secureDnsProvider = secureDnsProvider,
                                    secureDnsCustomUri = secureDnsCustomUri,
                                    onSecureDnsChange = { provider, uri ->
                                        secureDnsProvider = provider
                                        secureDnsCustomUri = uri
                                        applySecureDnsSettings()
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.SECURE_DNS_PROVIDER] = provider
                                                prefs[AppSettings.SECURE_DNS_CUSTOM_URI] = uri
                                            }
                                        }
                                    },
                                    trackersBlockedTotal = trackersBlockedTotal,
                                    trackersBlockedToday = trackersBlockedToday
                                )
                            }
                            // Protection (Settings → Protection): protection
                            // level, fingerprinting, third-party cookies,
                            // HTTPS mode and the JavaScript switch — all wired
                            // to ProtectionRuntime / the live mirrors.
                            if (showProtectionSettings) {
                                com.click.browser.ui.screens.ProtectionSettingsScreen(
                                    theme = theme,
                                    protectionLevel = protectionLevel,
                                    onProtectionLevelChange = { level ->
                                        protectionLevel =
                                            com.click.browser.engine.ProtectionPolicy.normalizeLevel(level)
                                        applyProtectionSettings()
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.PROTECTION_LEVEL] = protectionLevel
                                            }
                                        }
                                    },
                                    fingerprintingProtection = fingerprintingProtection,
                                    onToggleFingerprintingProtection = { v ->
                                        fingerprintingProtection = v
                                        applyProtectionSettings()
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.FINGERPRINTING_PROTECTION] = v
                                            }
                                        }
                                    },
                                    blockThirdPartyCookies = blockThirdPartyCookies,
                                    onToggleBlockThirdPartyCookies = { v ->
                                        blockThirdPartyCookies = v
                                        applyProtectionSettings()
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.BLOCK_THIRD_PARTY_COOKIES] = v
                                            }
                                        }
                                    },
                                    httpsMode = httpsMode,
                                    onHttpsModeChange = { mode ->
                                        httpsMode = AppSettings.normalizeMode(mode)
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.HTTPS_MODE] = httpsMode } }
                                    },
                                    httpsStrictExceptions = httpsStrictExceptions,
                                    onAddHttpsException = { host ->
                                        val clean = host.trim().lowercase().removePrefix("http://").removePrefix("https://").substringBefore("/")
                                        if (clean.isNotEmpty() && !httpsStrictExceptions.contains(clean)) {
                                            httpsStrictExceptions = httpsStrictExceptions + clean
                                            scope.launch {
                                                dataStore.edit { prefs ->
                                                    prefs[AppSettings.HTTPS_STRICT_EXCEPTIONS] =
                                                        AppSettings.hostsToJson(httpsStrictExceptions)
                                                }
                                            }
                                        }
                                    },
                                    onRemoveHttpsException = { host ->
                                        httpsStrictExceptions = httpsStrictExceptions - host
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.HTTPS_STRICT_EXCEPTIONS] =
                                                    AppSettings.hostsToJson(httpsStrictExceptions)
                                            }
                                        }
                                    },
                                    jsEnabled = javaScriptEnabledGlobal,
                                    onToggleJs = { javaScriptEnabledGlobal = it },
                                    currentTabEngine = currentTab.engine,
                                    trackersBlockedToday = trackersBlockedToday,
                                    trackersBlockedTotal = trackersBlockedTotal,
                                    onClose = { showProtectionSettings = false }
                                )
                            }
                            // Privacy & Safety (Settings → Privacy & Safety):
                            // Safe Browsing, tracking signals, clear-on-exit,
                            // clear browsing data and links into the existing
                            // privacy/security screens.
                            if (showPrivacySafety) {
                                com.click.browser.ui.screens.PrivacySafetySettingsScreen(
                                    theme = theme,
                                    activeMode = activeMode,
                                    safeBrowsingEnabled = safeBrowsingEnabled,
                                    onToggleSafeBrowsing = { v ->
                                        safeBrowsingEnabled = v
                                        applyProtectionSettings()
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.SAFE_BROWSING_ENABLED] = v
                                            }
                                        }
                                    },
                                    dntEnabled = dntEnabled,
                                    onToggleDnt = { v ->
                                        dntEnabled = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.DNT_ENABLED] = v } }
                                    },
                                    historyRecordingEnabled = historyRecordingEnabled,
                                    onToggleHistoryRecording = { v ->
                                        historyRecordingEnabled = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.HISTORY_RECORDING_ENABLED] = v } }
                                    },
                                    remoteSuggestionsEnabled = remoteSuggestionsEnabled,
                                    onToggleRemoteSuggestions = { v ->
                                        remoteSuggestionsEnabled = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.REMOTE_SUGGESTIONS_ENABLED] = v } }
                                    },
                                    stripTrackingParams = stripTrackingParams,
                                    onToggleStripTrackingParams = { v ->
                                        stripTrackingParams = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.STRIP_TRACKING_PARAMS] = v } }
                                    },
                                    forgetfulBrowsing = forgetfulBrowsing,
                                    onToggleForgetfulBrowsing = { v ->
                                        forgetfulBrowsing = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.FORGETFUL_BROWSING] = v } }
                                    },
                                    forgetfulExceptions = forgetfulExceptions,
                                    onForgetfulExceptionsChange = { v ->
                                        forgetfulExceptions = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.FORGETFUL_BROWSING_EXCEPTIONS] = v } }
                                    },
                                    biometricLockEnabled = biometricLockEnabled,
                                    onToggleBiometricLock = { v ->
                                        if (v && !com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
                                            // Graceful fallback: no biometric/PIN enrolled —
                                            // explain instead of enabling a dead toggle.
                                            Toast.makeText(
                                                this@MainActivity,
                                                com.click.browser.engine.PrivateTabLock.unavailableReason(this@MainActivity),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            biometricLockEnabled = v
                                            liveBiometricLockEnabled = v
                                            scope.launch {
                                                dataStore.edit { prefs ->
                                                    prefs[AppSettings.BIOMETRIC_TAB_LOCK] = v
                                                }
                                            }
                                            if (v) Toast.makeText(
                                                this@MainActivity,
                                                if (hasStrongBiometric) "Private tabs will lock behind biometrics"
                                                else "Private tabs will lock behind your device PIN",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    biometricStatusText = if (com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity))
                                        if (hasStrongBiometric) "Re-lock private tabs behind fingerprint/face when the app backgrounds"
                                        else "Re-lock private tabs behind your device PIN when the app backgrounds"
                                    else com.click.browser.engine.PrivateTabLock.unavailableReason(this@MainActivity),
                                    appLockEnabled = appLockEnabled,
                                    onToggleAppLock = { v ->
                                        if (v && !com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                com.click.browser.engine.PrivateTabLock.unavailableReason(this@MainActivity),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            appLockEnabled = v
                                            liveAppLockEnabled = v
                                            scope.launch {
                                                dataStore.edit { prefs ->
                                                    prefs[AppSettings.APP_LOCK_ENABLED] = v
                                                }
                                            }
                                            if (v) Toast.makeText(
                                                this@MainActivity,
                                                if (hasStrongBiometric) "Click will lock behind biometrics"
                                                else "Click will lock behind your device PIN",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    appLockStatusText = if (com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity))
                                        if (hasStrongBiometric) "Lock the whole app behind fingerprint/face when it starts or backgrounds"
                                        else "Lock the whole app behind your device PIN when it starts or backgrounds"
                                    else com.click.browser.engine.PrivateTabLock.unavailableReason(this@MainActivity),
                                    locationSummary = LocationGuard.websitesWillSee(),
                                    onOpenLocationSettings = { showLocationSettings = true },
                                    clearOnExitEnabled = clearOnExitEnabled,
                                    onToggleClearOnExit = { v ->
                                        clearOnExitEnabled = v
                                        clearOnExitCached = v
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.CLEAR_ON_EXIT] = v } }
                                    },
                                    onClearHistoryForMode = { mode ->
                                        discardPendingTabUndoForMode(mode)
                                        scope.launch {
                                            RecentlyClosedTabs.clearHistoryAndRecentlyClosedForMode(mode) { historyMode ->
                                                repository.clearHistoryFor(historyMode)
                                            }
                                            val historyScope = mode.display().title
                                            Toast.makeText(
                                                this@MainActivity,
                                                "$historyScope history and recently closed tabs cleared",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onClearCookies = {
                                        // CookieManager is pinned to the current engine's data
                                        // directory — this clears the CURRENT mode's cookies only.
                                        if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Gecko per-category cookie clearing is unavailable; use Clear all current mode data.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            CookieStore.clearAll {
                                                Toast.makeText(this@MainActivity, "Cookies cleared (current profile)", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onClearCache = {
                                        if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Gecko per-category cache clearing is unavailable; use Clear all current mode data.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            currentTab.webView?.clearCache(true)
                                            Toast.makeText(this@MainActivity, "Cache cleared (current profile)", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onClearAllCurrentMode = ::performCurrentModeDataClear,
                                    onOpenCookieManager = { showPrivacySafety = false; showCookieManager = true },
                                    onOpenSiteSettings = {
                                        siteSettingsReturnToAdvancedSecurity = false
                                        showPrivacySafety = false
                                        showSiteSettingsList = true
                                    },
                                    onOpenPrivacySecurity = { showPrivacySafety = false; showPrivacySecurity = true },
                                    onOpenAdvancedSecurity = { showPrivacySafety = false; showAdvancedSecurity = true },
                                    onOpenV9Shield = { showPrivacySafety = false; showV9Shield = true },
                                    onOpenPrivacyGuards = { showPrivacySafety = false; showPrivacyGuards = true },
                                    onClose = { showPrivacySafety = false }
                                )
                            }
                            if (showPaymentMethods) {
                                com.click.browser.ui.screens.PaymentMethodsScreen(
                                    theme = theme,
                                    onClose = { showPaymentMethods = false }
                                )
                            }
                            if (showAddresses) {
                                com.click.browser.ui.screens.AddressesScreen(
                                    theme = theme,
                                    onClose = { showAddresses = false }
                                )
                            }
                            // Cookie manager: per-site cookie list.
                            if (showCookieManager) {
                                com.click.browser.ui.screens.CookieManagerScreen(
                                    theme = theme,
                                    repository = repository,
                                    onClose = { showCookieManager = false }
                                )
                            }
                            // Userscripts manager: install / toggle / delete scripts.
                            if (showUserscripts) {
                                com.click.browser.ui.screens.UserscriptsScreen(
                                    theme = theme,
                                    onClose = { showUserscripts = false }
                                )
                            }
                            // Site settings hub: Chrome-style categories; its
                            // "All sites" row opens the all-sites reset list.
                            if (showSiteSettingsList) {
                                com.click.browser.ui.screens.SiteSettingsHubScreen(
                                    theme = theme,
                                    repository = repository,
                                    javaScriptEnabled = javaScriptEnabledGlobal,
                                    onJavaScriptChange = { enabled ->
                                        javaScriptEnabledGlobal = enabled
                                    },
                                    desktopSiteDefault = desktopSiteDefaultEnabled,
                                    onDesktopSiteDefaultChange = { enabled ->
                                        desktopSiteDefaultEnabled = enabled
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.DESKTOP_SITE_DEFAULT] = enabled
                                            }
                                        }
                                    },
                                    siteDataEnabled = onDeviceSiteDataEnabled,
                                    onSiteDataEnabledChange = { enabled ->
                                        onDeviceSiteDataEnabled = enabled
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.ON_DEVICE_SITE_DATA] = enabled
                                            }
                                        }
                                    },
                                    autoRemovePermissions = autoRemovePermissionsEnabled,
                                    onAutoRemovePermissionsChange = { enabled ->
                                        autoRemovePermissionsEnabled = enabled
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.AUTO_REMOVE_PERMISSIONS] = enabled
                                            }
                                        }
                                    },
                                    onClose = {
                                        showSiteSettingsList = false
                                        if (siteSettingsReturnToAdvancedSecurity) {
                                            siteSettingsReturnToAdvancedSecurity = false
                                            showAdvancedSecurity = true
                                        }
                                    }
                                )
                            }
                            // Settings suite: tab groups, accessibility, language, downloads, reports.
                            if (showTabGroups) {
                                com.click.browser.ui.screens.TabGroupsScreen(
                                    theme = theme,
                                    liveTabs = tabs.map { it.id to it.title },
                                    onClose = { showTabGroups = false }
                                )
                            }
                            if (showAccessibility) {
                                com.click.browser.ui.screens.AccessibilityScreen(
                                    theme = theme,
                                    currentTabEngine = currentTab.engine,
                                    onClose = { showAccessibility = false }
                                )
                            }
                            if (showLanguage) {
                                com.click.browser.ui.screens.LanguageScreen(
                                    theme = theme,
                                    onClose = { showLanguage = false }
                                )
                            }
                            if (showDownloadSettings) {
                                com.click.browser.ui.screens.DownloadSettingsScreen(
                                    theme = theme,
                                    onClose = { showDownloadSettings = false }
                                )
                            }
                            if (showReports) {
                                com.click.browser.ui.screens.ReportsScreen(
                                    theme = theme,
                                    onClose = { showReports = false }
                                )
                            }
                            if (showClickDiagnostics) {
                                com.click.browser.ui.screens.ClickDiagnosticsScreen(
                                    theme = theme,
                                    onClose = { showClickDiagnostics = false }
                                )
                            }
                            // Per-site settings sheet (lock icon in the address bar).
                            // Mode-switch confirmation: mode changes need a process
                            // restart (WebView data dir pinned at boot). The user
                            // confirms, then we save + restart. Cancel = stay.
                            pendingModeSwitch?.let { targetMode ->
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = {
                                        com.click.browser.engine.ClickDiagnosticsLog.record(
                                            this@MainActivity,
                                            com.click.browser.engine.ClickCatLogCode.MODE_SWITCH_CANCELLED,
                                            V9Engine.bootMode,
                                            targetMode
                                        )
                                        pendingModeSwitch = null
                                    },
                                    title = {
                                        androidx.compose.material3.Text("Switch to ${targetMode.display().title}?")
                                    },
                                    text = {
                                        val sessionDisclosure = if (liveFlags.clearOnExit) {
                                            "Clear data on exit is on: the saved-tab snapshot is cleared; " +
                                                "cache/cookie/site-storage cleanup may not run " +
                                                "during the forced restart."
                                        } else {
                                            "Eligible regular tabs are saved and restored for this profile."
                                        }
                                        val historyDisclosure = if (liveFlags.clearHistoryOnExit) {
                                            "Clear history on exit is on; history and Recently Closed cleanup " +
                                                "may not run during the forced restart."
                                        } else {
                                            ""
                                        }
                                        val profileDisclosure =
                                            "Simple, Developer, and Power share app data " +
                                                "(bookmarks, history, downloads, passwords, and preferences). " +
                                                "Advance has a separate store that starts empty; " +
                                                "app data is not copied across."
                                        val engineDisclosure =
                                            "Each mode keeps its own separate website data and cookies, " +
                                                "so a sign-in in one mode does not carry across to another."
                                        val switchDisclosure = listOf(
                                            "Switching restarts Click.",
                                            engineDisclosure,
                                            profileDisclosure,
                                            "Device-wide V9 Shield/VPN, DNS, and AI settings stay shared.",
                                            sessionDisclosure,
                                            historyDisclosure,
                                            "Private and internal tabs are never included in tab restore. Continue?"
                                        ).filter { it.isNotBlank() }.joinToString(" ")
                                        Column(
                                            modifier = Modifier
                                                .heightIn(max = 260.dp)
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            androidx.compose.material3.Text(switchDisclosure)
                                        }
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            val mode = targetMode
                                            pendingModeSwitch = null
                                            scope.launch {
                                                v9SwitchMode(mode, currentTab.webView, forceDesktopMode)
                                            }
                                        }) {
                                            androidx.compose.material3.Text("Restart")
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            com.click.browser.engine.ClickDiagnosticsLog.record(
                                                this@MainActivity,
                                                com.click.browser.engine.ClickCatLogCode.MODE_SWITCH_CANCELLED,
                                                V9Engine.bootMode,
                                                targetMode
                                            )
                                            pendingModeSwitch = null
                                        }) {
                                            androidx.compose.material3.Text("Cancel")
                                        }
                                    }
                                )
                            }
                            }

                            @Composable
                            fun BrowserSheetsSiteSettings() {
                            if (showSiteSettings) {
                                val siteHost = try {
                                    android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                                } catch (_: Exception) { "" }
                                val siteMicrophoneOrigin = canonicalWebsiteMicrophoneOrigin(currentTab.url)
                                val siteMicrophoneDecision = siteMicrophoneOrigin?.let { origin ->
                                    if (currentTab.isIncognito) {
                                        currentTab.privateWebsiteMicrophonePermissions[origin]
                                    } else {
                                        websiteMicrophonePermissions[origin]
                                    }
                                }
                                val androidMicrophoneGranted = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    android.Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val siteMicrophoneStatusLabel = when {
                                    siteMicrophoneOrigin == null -> "Blocked on insecure pages"
                                    else -> when (websiteMicrophoneStatus(
                                        siteMicrophoneDecision,
                                        androidMicrophoneGranted
                                    )) {
                                        WebsiteMicrophoneStatus.ASK -> "Ask on request"
                                        WebsiteMicrophoneStatus.ALLOWED -> "Allowed"
                                        WebsiteMicrophoneStatus.BLOCKED_FOR_SITE -> "Blocked for this site"
                                        WebsiteMicrophoneStatus.ANDROID_PERMISSION_REQUIRED ->
                                            "Android permission required"
                                    }
                                }
                                // Camera + location share the microphone origin key
                                // space (canonical https origin of the current page).
                                val siteCameraDecision = siteMicrophoneOrigin?.let { origin ->
                                    if (currentTab.isIncognito) {
                                        currentTab.privateWebsiteCameraPermissions[origin]
                                    } else {
                                        websiteCameraPermissions[origin]
                                    }
                                }
                                val androidCameraGranted = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    android.Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                val siteCameraStatusLabel = when {
                                    siteMicrophoneOrigin == null -> "Blocked on insecure pages"
                                    else -> when (websitePermissionStatus(
                                        WebsitePermissionCapability.CAMERA,
                                        siteCameraAllowed = siteCameraDecision,
                                        androidPermissionGranted = androidCameraGranted
                                    )) {
                                        WebsitePermissionStatus.ASK -> "Ask on request"
                                        WebsitePermissionStatus.ALLOWED -> "Allowed"
                                        WebsitePermissionStatus.BLOCKED_FOR_SITE -> "Blocked for this site"
                                        WebsitePermissionStatus.ANDROID_PERMISSION_REQUIRED ->
                                            "Android permission required"
                                        else -> "Blocked on insecure pages"
                                    }
                                }
                                val siteLocationDecision = siteMicrophoneOrigin?.let { origin ->
                                    if (currentTab.isIncognito) {
                                        currentTab.privateWebsiteLocationPermissions[origin]
                                    } else {
                                        websiteLocationPermissions[origin]
                                    }
                                }
                                val androidLocationGranted = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    android.Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                val siteLocationStatusLabel = when {
                                    siteMicrophoneOrigin == null -> "Blocked on insecure pages"
                                    else -> when (websitePermissionStatus(
                                        WebsitePermissionCapability.LOCATION,
                                        siteLocationAllowed = siteLocationDecision,
                                        androidPermissionGranted = androidLocationGranted
                                    )) {
                                        WebsitePermissionStatus.ASK -> "Ask on request"
                                        WebsitePermissionStatus.ALLOWED -> "Allowed"
                                        WebsitePermissionStatus.BLOCKED_FOR_SITE -> "Blocked for this site"
                                        WebsitePermissionStatus.ANDROID_PERMISSION_REQUIRED ->
                                            "Android permission required"
                                        else -> "Blocked on insecure pages"
                                    }
                                }
                                if (currentTab.engine == BrowserTabEngine.GECKOVIEW) {
                                    AlertDialog(
                                        onDismissRequest = { showSiteSettings = false },
                                        title = { Text(siteHost.ifBlank { "Site information" }) },
                                        text = {
                                            Column(
                                                modifier = Modifier
                                                    .heightIn(max = 360.dp)
                                                    .verticalScroll(rememberScrollState())
                                            ) {
                                                Text("Website permissions")
                                                Spacer(Modifier.height(6.dp))
                                                Text("Camera: not available in GeckoView tabs")
                                                Text("Microphone: $siteMicrophoneStatusLabel")
                                                Text("Location: not available in GeckoView tabs")
                                                Text("Website notifications: blocked / unsupported")
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    if (currentTab.isIncognito) {
                                                        "A secure site must request the microphone. Click asks first, then Android may ask for RECORD_AUDIO. This choice lasts only in this private tab."
                                                    } else {
                                                        "A secure site must request the microphone. Click asks first, then Android may ask for RECORD_AUDIO. The site choice is saved only in this browser profile."
                                                    }
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    "This screen cannot read individual cookies. Clear site data removes data owned by this exact host across Gecko profiles; data from third-party hosts may remain. Normal Gecko tabs are closed and reopened before clearing so they cannot repopulate data during the operation."
                                                )
                                                if (siteMicrophoneOrigin != null && siteMicrophoneDecision != null) {
                                                    TextButton(onClick = {
                                                        if (currentTab.isIncognito) {
                                                            currentTab.privateWebsiteMicrophonePermissions.remove(siteMicrophoneOrigin)
                                                        } else {
                                                            scope.launch {
                                                                repository.clearWebsiteMicrophonePermission(siteMicrophoneOrigin)
                                                            }
                                                        }
                                                    }) { Text("Reset microphone choice") }
                                                }
                                                if (siteMicrophoneDecision == true && !androidMicrophoneGranted) {
                                                    TextButton(onClick = { permissionHandler.openWebsiteMicrophoneAndroidSettings() }) {
                                                        Text("Open Click's Android settings")
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(
                                                enabled = siteHost.isNotBlank() && !clearSiteDataInProgress,
                                                onClick = { showClearSiteDataConfirm = true }
                                            ) { Text("Clear site data") }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showSiteSettings = false }) { Text("Done") }
                                        }
                                    )
                                } else if (siteHost.isNotEmpty()) {
                                    // Shields: live cookie count for this host.
                                    var siteCookieCount by remember(siteHost) { mutableStateOf(0) }
                                    LaunchedEffect(siteHost) {
                                        siteCookieCount = try {
                                            com.click.browser.engine.CookieStore
                                                .cookiesForHost(siteHost).size
                                        } catch (_: Exception) { 0 }
                                    }
                                    val siteCurrent =
                                        siteSettings.forHost(siteHost)
                                            ?: com.click.browser.engine.SiteSettings()
                                    val siteDesktop = DesktopLayoutPolicy.enabledForHost(
                                        siteHost, desktopOverrides, activeMode,
                                        forceDesktopMode, effectiveDesktopDefault
                                    )
                                    val siteAdBlockCapability = ModeCapabilityRegistry.availability(
                                        feature = FeatureId.ADBLOCK,
                                        mode = activeMode,
                                        engine = currentTab.engine
                                    )
                                    com.click.browser.ui.screens.SiteSettingsSheet(
                                        theme = theme,
                                        host = siteHost,
                                        connectionSecurity = ConnectionSecurityPolicy.forPage(
                                            currentTab.url, currentTab.connectionSecurity
                                        ),
                                        current = siteCurrent,
                                        desktopMode = siteDesktop,
                                        globalJavaScript = javaScriptEnabledGlobal,
                                        globalAdBlock = adBlockerEnabled,
                                        adBlockStatusLabel = adBlockStatus.label,
                                        siteAdBlockOverrideVisible = siteAdBlockCapability.visible,
                                        siteAdBlockOverrideEnabled = siteAdBlockCapability.enabled,
                                        siteAdBlockUnavailableExplanation = siteAdBlockCapability.explanation,
                                        globalThirdPartyCookies = !liveFlags.blockThirdPartyCookies,
                                        onSettingsChange = { next ->
                                            scope.launch {
                                                repository.setSiteSettings(siteHost, next)
                                            }
                                        },
                                        onDesktopModeChange = { desktop ->
                                            scope.launch {
                                                persistDesktopOverride(siteHost, desktop)
                                                val nextWideLayout = DesktopLayoutPolicy.enabledForHost(
                                                    siteHost, liveDesktopOverrides, activeMode,
                                                    forceDesktopMode, effectiveDesktopDefault
                                                )
                                                applyWideLayoutToTab(currentTab, nextWideLayout)
                                            }
                                        },
                                        onApplyToWebView = { next ->
                                            currentTab.webView?.let { wv ->
                                                applyPerSiteSettings(wv, currentTab.url, next)
                                            }
                                        },
                                        onReload = { currentTab.browserSession?.reload() },
                                        onDismiss = { showSiteSettings = false },
                                        // Protection status and site data for the active host.
                                        cookieCount = siteCookieCount,
                                        historyScopeDescription = V9Engine.bootMode.display().title + " history",
                                        otherHistoryScopeDescription = "another mode's history",
                                        onClearHistoryForHost = { targetHost ->
                                            repository.clearHistoryForHost(targetHost)
                                        },
                                        onManageCookies = {
                                            showSiteSettings = false
                                            showCookieManager = true
                                        },
                                        onOpenHistory = {
                                            showSiteSettings = false
                                            showHistory = true
                                        },
                                        microphonePermissionStatusLabel = siteMicrophoneStatusLabel,
                                        microphonePermissionExplanation = if (currentTab.isIncognito) {
                                            "This choice lasts only in this private tab. Android permission is still required after you allow the site."
                                        } else {
                                            "Click asks before a secure site can use the microphone; Android permission is also required."
                                        },
                                        canResetMicrophonePermission =
                                            siteMicrophoneOrigin != null && siteMicrophoneDecision != null,
                                        showMicrophoneAndroidSettings =
                                            siteMicrophoneDecision == true && !androidMicrophoneGranted,
                                        onResetMicrophonePermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteMicrophonePermissions.remove(siteMicrophoneOrigin)
                                                } else {
                                                    scope.launch {
                                                        repository.clearWebsiteMicrophonePermission(siteMicrophoneOrigin)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenMicrophoneAndroidSettings = {
                                            permissionHandler.openWebsiteMicrophoneAndroidSettings()
                                        },
                                        cameraPermissionStatusLabel = siteCameraStatusLabel,
                                        cameraPermissionExplanation = when {
                                            siteMicrophoneOrigin == null ->
                                                "Only secure (HTTPS) sites can request the camera."
                                            currentTab.isIncognito ->
                                                "This choice lasts only in this private tab. Android permission is still required after you allow the site."
                                            else ->
                                                "Click asks before a secure site can use the camera; Android permission is also required."
                                        },
                                        cameraDecision = siteCameraDecision,
                                        cameraControlsEnabled = siteMicrophoneOrigin != null,
                                        showCameraAndroidSettings =
                                            siteCameraDecision == true && !androidCameraGranted,
                                        onAllowCameraPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteCameraPermissions[siteMicrophoneOrigin] = true
                                                } else {
                                                    scope.launch {
                                                        repository.setWebsiteCameraPermission(siteMicrophoneOrigin, true)
                                                    }
                                                }
                                            }
                                        },
                                        onBlockCameraPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteCameraPermissions[siteMicrophoneOrigin] = false
                                                } else {
                                                    scope.launch {
                                                        repository.setWebsiteCameraPermission(siteMicrophoneOrigin, false)
                                                    }
                                                }
                                            }
                                        },
                                        onResetCameraPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteCameraPermissions.remove(siteMicrophoneOrigin)
                                                } else {
                                                    scope.launch {
                                                        repository.clearWebsiteCameraPermission(siteMicrophoneOrigin)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenCameraAndroidSettings = {
                                            permissionHandler.openWebsiteMicrophoneAndroidSettings()
                                        },
                                        locationPermissionStatusLabel = siteLocationStatusLabel,
                                        locationPermissionExplanation = when {
                                            siteMicrophoneOrigin == null ->
                                                "Only secure (HTTPS) sites can request your location."
                                            currentTab.isIncognito ->
                                                "This choice lasts only in this private tab. Android permission is still required after you allow the site."
                                            else ->
                                                "Click asks before a secure site can see your location; Android permission is also required."
                                        },
                                        locationDecision = siteLocationDecision,
                                        locationControlsEnabled = siteMicrophoneOrigin != null,
                                        showLocationAndroidSettings =
                                            siteLocationDecision == true && !androidLocationGranted,
                                        onAllowLocationPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteLocationPermissions[siteMicrophoneOrigin] = true
                                                } else {
                                                    scope.launch {
                                                        repository.setWebsiteLocationPermission(siteMicrophoneOrigin, true)
                                                    }
                                                }
                                            }
                                        },
                                        onBlockLocationPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteLocationPermissions[siteMicrophoneOrigin] = false
                                                } else {
                                                    scope.launch {
                                                        repository.setWebsiteLocationPermission(siteMicrophoneOrigin, false)
                                                    }
                                                }
                                            }
                                        },
                                        onResetLocationPermission = {
                                            if (siteMicrophoneOrigin != null) {
                                                if (currentTab.isIncognito) {
                                                    currentTab.privateWebsiteLocationPermissions.remove(siteMicrophoneOrigin)
                                                } else {
                                                    scope.launch {
                                                        repository.clearWebsiteLocationPermission(siteMicrophoneOrigin)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenLocationAndroidSettings = {
                                            permissionHandler.openWebsiteMicrophoneAndroidSettings()
                                        }
                                    )
                                } else {
                                    showSiteSettings = false
                                }
                            }
                            }

                            @Composable
                            fun BoxScope.BrowserSheetsDialogs() {
                            WebsitePermissionDialogs(permissionHandler)
                            if (showClearSiteDataConfirm) {
                                AlertDialog(
                                    onDismissRequest = { if (!clearSiteDataInProgress) showClearSiteDataConfirm = false },
                                    title = { Text("Clear site data?") },
                                    text = {
                                        Text(
                                            "This clears cookies, DOM storage, caches, and site permissions owned by the exact host across Gecko profiles. It closes and reopens normal Gecko tabs. It does not clear history, private WebView tab data, or data owned by third-party hosts."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(
                                            enabled = !clearSiteDataInProgress,
                                            onClick = {
                                                val host = runCatching { android.net.Uri.parse(currentTab.url).host.orEmpty() }.getOrDefault("")
                                                clearGeckoSiteData(host)
                                            }
                                        ) { Text(if (clearSiteDataInProgress) "Clearing…" else "Clear") }
                                    },
                                    dismissButton = {
                                        TextButton(
                                            enabled = !clearSiteDataInProgress,
                                            onClick = { showClearSiteDataConfirm = false }
                                        ) { Text("Cancel") }
                                    }
                                )
                            }

                            // V9: Power Mode signature moment — full-screen 5s
                            // Markhor intro after a Power profile boot. Tap to skip.
                            if (showHackIntro) {
                                HackIntroOverlay(onDone = { showHackIntro = false })
                            }
                            // V9: Advance Mode signature moment — full-screen 5s
                            // teal intro after an Advance engine boot. Tap to skip.
                            if (showAdvanceIntro) {
                                AdvanceIntroOverlay(onDone = { showAdvanceIntro = false })
                            }
                            // "About Advance Mode" specifications sheet.
                            if (showAdvanceSpecs) {
                                AdvanceSpecsSheet(
                                    onClose = { showAdvanceSpecs = false },
                                    onEnterAdvance = {
                                        showAdvanceSpecs = false
                                        scope.launch { drawerState.close() }
                                        // Mode switch needs restart — ask first via dialog.
                                        if (activeMode != BrowserMode.ADVANCED) {
                                            pendingModeSwitch = BrowserMode.ADVANCED
                                        } else {
                                            Toast.makeText(this@MainActivity, "Already in Advance Mode", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                            // ---- Built-in engines ----
                            // Safe Browsing interstitial (premium-styled, theme-aware).
                            val sbHit = safeBrowsingHit
                            if (sbHit != null) {
                                com.click.browser.ui.screens.SafeBrowsingWarningScreen(
                                    hit = sbHit,
                                    theme = theme,
                                    onBackToSafety = {
                                        com.click.browser.engine.SafeBrowsingManager.backToSafety()
                                    },
                                    onProceedAnyway = {
                                        com.click.browser.engine.SafeBrowsingManager.proceedAnyway()
                                    }
                                )
                            }
                            // On-device ML Kit translation sheet.
                            if (showTranslateSheet) {
                                val selectedTranslation = pendingSelectedTextTranslation
                                com.click.browser.ui.screens.TranslateSheet(
                                    theme = theme,
                                    webView = if (selectedTranslation == null) currentTab.webView else null,
                                    pageUrl = if (selectedTranslation == null) currentTab.url else "",
                                    onDismiss = {
                                        showTranslateSheet = false
                                        pendingSelectedTextTranslation = null
                                    },
                                    initialText = selectedTranslation?.selection?.text.orEmpty(),
                                    selectedTextOnly = selectedTranslation != null,
                                    selectionSessionIdentity = selectedTranslation?.selectionId.orEmpty(),
                                    selectionWasTruncated = selectedTranslation?.selection?.wasTruncated == true,
                                    geckoPageTranslateAvailable = selectedTranslation == null &&
                                        (currentTab.browserSession as? GeckoBrowserTabSession) != null &&
                                        currentTab.url.startsWith("http"),
                                    onTranslateGeckoPage = { target ->
                                        (currentTab.browserSession as? GeckoBrowserTabSession)
                                            ?.translateActivePage(target)
                                    },
                                    onRestoreGeckoPage = {
                                        (currentTab.browserSession as? GeckoBrowserTabSession)
                                            ?.restoreOriginalPage()
                                    }
                                )
                            }
                            // Long-press context menu (links + images). Every action
                            // is real: new tab / copy / share / DownloadManager
                            // save to Downloads/ClickBrowser. Works in all modes.
                            if (showLongPressMenu && (longPressLinkUrl != null || longPressImageUrl != null)) {
                                com.click.browser.ui.screens.LongPressMenuSheet(
                                    theme = theme,
                                    linkUrl = longPressLinkUrl,
                                    imageUrl = longPressImageUrl,
                                    onOpenInNewTab = { url ->
                                        tabs.add(TabItem(url = url, title = "New Tab"))
                                        activeTabIndex = tabs.size - 1
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    onCopyLink = { url ->
                                        copyLongPressText(url, "Link copied")
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    onShareLink = { url ->
                                        shareLongPressText(url, "Share link via")
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    onSaveImage = { url ->
                                        saveLongPressImage(url)
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    onCopyImageUrl = { url ->
                                        copyLongPressText(url, "Image URL copied")
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    onShareImage = { url ->
                                        shareLongPressText(url, "Share image via")
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    },
                                    // Only offer for direct media file links — never for
                                    // streaming-service pages (Playlist refuses those).
                                    onAddToPlaylist = longPressLinkUrl
                                        ?.takeIf { PlaylistManager.looksLikeDirectMedia(it) }
                                        ?.let { _ ->
                                            { url: String ->
                                                showLongPressMenu = false
                                                longPressLinkUrl = null
                                                longPressImageUrl = null
                                                playlistSeedUrl = url
                                                showPlaylist = true
                                            }
                                        },
                                    // Direct file links only (zip/pdf/mp3/apk/…):
                                    // download the linked file itself into Click's
                                    // download manager. Streaming-service hosts are
                                    // excluded inside DirectDownloadPolicy.
                                    onDownloadLink = longPressLinkUrl
                                        ?.takeIf {
                                            com.click.browser.engine.DirectDownloadPolicy
                                                .looksLikeDirectFileUrl(it)
                                        }
                                        ?.let { _ ->
                                            { url: String ->
                                                showLongPressMenu = false
                                                longPressLinkUrl = null
                                                longPressImageUrl = null
                                                val fileName = android.webkit.URLUtil.guessFileName(
                                                    url, null, null
                                                )
                                                scope.launch {
                                                    enqueueAndRecordDownload(url, fileName)
                                                }
                                            }
                                        },
                                    onDismiss = {
                                        showLongPressMenu = false
                                        longPressLinkUrl = null
                                        longPressImageUrl = null
                                    }
                                )
                            }
                            // PDF: offer in-app viewing when a PDF link is tapped.
                            val offerUrl = pdfOfferUrl
                            if (offerUrl != null && viewingPdfFile == null) {
                                com.click.browser.ui.screens.PdfOfferSheet(
                                    theme = theme,
                                    pdfUrl = offerUrl,
                                    downloading = pdfDownloading,
                                    onViewInClick = {
                                        pdfDownloading = true
                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            val file = downloadPdfToCache(offerUrl)
                                            withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                pdfDownloading = false
                                                if (file != null) {
                                                    viewingPdfFile = file
                                                } else {
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Couldn't download the PDF.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    pdfOfferUrl = null
                                                }
                                            }
                                        }
                                    },
                                    onDownload = {
                                        // Real download via DownloadHelper — honors the user's
                                        // download-location setting (phone / app-private / custom).
                                        val fileName = offerUrl.substringAfterLast("/").take(64).ifBlank { "document.pdf" }
                                        scope.launch {
                                            enqueueAndRecordDownload(offerUrl, fileName)
                                        }
                                        pdfOfferUrl = null
                                    },
                                    onOpenExternal = {
                                        try {
                                            startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(offerUrl)
                                                )
                                            )
                                        } catch (e: Exception) {
                                            Toast.makeText(this@MainActivity, "No app can open this PDF.", Toast.LENGTH_SHORT).show()
                                        }
                                        pdfOfferUrl = null
                                    },
                                    onDismiss = { pdfOfferUrl = null }
                                )
                            }
                            // Direct media file: offer download or open when a
                            // media link is tapped in a Gecko tab.
                            val mediaOffer = directMediaOffer
                            if (mediaOffer != null) {
                                com.click.browser.ui.screens.DirectMediaOfferSheet(
                                    theme = theme,
                                    offer = mediaOffer,
                                    onDownload = {
                                        directMediaOffer = null
                                        scope.launch {
                                            enqueueAndRecordDownload(mediaOffer.url, mediaOffer.fileName)
                                        }
                                    },
                                    onOpen = {
                                        directMediaOffer = null
                                        directMediaBypassUrl = mediaOffer.url
                                        val offerTab = tabs.firstOrNull { it.id == mediaOffer.tabId }
                                        val offerSession = offerTab?.browserSession
                                        if (offerTab != null && offerSession != null) {
                                            offerSession.loadUrl(mediaOffer.url)
                                        } else if (offerTab?.webView != null) {
                                            // WebView tab (1.8.9 B8): load in place; the
                                            // bypass above lets this one navigation through.
                                            offerTab.webView?.loadUrl(mediaOffer.url)
                                        } else {
                                            tabs.add(TabItem(url = mediaOffer.url, title = "New Tab"))
                                            activeTabIndex = tabs.lastIndex
                                        }
                                    },
                                    onDismiss = { directMediaOffer = null }
                                )
                            }
                            // A held onion offer belongs to the tab it was held on —
                            // switching tabs dismisses the sheet instead of showing
                            // it over another page. Trade-off, chosen deliberately:
                            // switching back does NOT restore the sheet — the
                            // user re-taps the link. A stale Tor sheet over the
                            // wrong page would be worse.
                            LaunchedEffect(currentTab.id) { onionOfferUrl = null }
                            // .onion navigation held (1.8.9 B10): offer the Tor route.
                            val onionUrl = onionOfferUrl
                            if (onionUrl != null) {
                                var torBrowserInstalled by remember(onionUrl) { mutableStateOf(false) }
                                var orbotInstalled by remember(onionUrl) { mutableStateOf(false) }
                                var installChecksDone by remember(onionUrl) { mutableStateOf(false) }
                                // Package lookups are Binder IPC — run them in an
                                // effect, not during composition. The sheet waits
                                // for them so the buttons never flash a wrong
                                // "not installed" state on the first frame.
                                LaunchedEffect(onionUrl) {
                                    torBrowserInstalled = try { packageManager.getPackageInfo("org.torproject.torbrowser", 0); true } catch (_: Exception) { false }
                                    orbotInstalled = try { packageManager.getPackageInfo("org.torproject.android", 0); true } catch (_: Exception) { false }
                                    installChecksDone = true
                                }
                                if (installChecksDone) {
                                com.click.browser.ui.screens.OnionOfferSheet(
                                    theme = theme,
                                    url = onionUrl,
                                    torBrowserInstalled = torBrowserInstalled,
                                    orbotInstalled = orbotInstalled,
                                    onOpenTorBrowser = {
                                        onionOfferUrl = null
                                        try {
                                            startActivity(
                                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(onionUrl))
                                                    .setPackage("org.torproject.torbrowser")
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        } catch (e: Exception) {
                                            Toast.makeText(this@MainActivity, "Couldn't open Tor Browser.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onOpenOrbot = {
                                        onionOfferUrl = null
                                        copyLongPressText(onionUrl, "Onion link copied — paste it in Orbot.")
                                        try {
                                            packageManager.getLaunchIntentForPackage("org.torproject.android")?.let { startActivity(it) }
                                        } catch (e: Exception) {
                                            Toast.makeText(this@MainActivity, "Couldn't open Orbot.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onGetTorApp = {
                                        onionOfferUrl = null
                                        try {
                                            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=org.torproject.android")))
                                        } catch (e: Exception) {
                                            try {
                                                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=org.torproject.android")))
                                            } catch (_: Exception) { }
                                        }
                                    },
                                    onCopyLink = {
                                        onionOfferUrl = null
                                        copyLongPressText(onionUrl, "Onion link copied.")
                                    },
                                    onDismiss = { onionOfferUrl = null }
                                )
                                }
                            }
                            // Full-screen in-app PDF viewer.
                            val pdfFile = viewingPdfFile
                            if (pdfFile != null) {
                                com.click.browser.ui.screens.PdfViewerScreen(
                                    pdfFile = pdfFile,
                                    theme = theme,
                                    onClose = {
                                        viewingPdfFile = null
                                        pdfOfferUrl = null
                                        try { pdfFile.delete() } catch (_: Exception) { }
                                    }
                                )
                            }
                            // Password manager: "Save password?" offer dialog.
                            val pwOffer = pendingPasswordSave
                            val geckoPwOffer = pendingGeckoPasswordSave
                            val pwSave = pwOffer?.credential ?: geckoPwOffer?.credential
                            if (showPasswordSaveDialog && pwSave != null) {
                                fun dismissGeckoOffer() {
                                    geckoPwOffer?.let { offer ->
                                        runCatching { offer.completion.complete(offer.request.dismiss()) }
                                    }
                                }
                                AlertDialog(
                                    onDismissRequest = {
                                        showPasswordSaveDialog = false
                                        pendingPasswordSave = null
                                        pendingGeckoPasswordSave = null
                                        dismissGeckoOffer()
                                    },
                                    title = { Text("Save password?") },
                                    text = {
                                        Text(
                                            "Save the login for ${pwSave.origin.removePrefix("https://")} " +
                                                (if (pwSave.username.isNotBlank()) "(${pwSave.username}) " else "") +
                                                "in Click's encrypted password manager? Authenticate to confirm; device authentication is also required to view or fill saved logins."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showPasswordSaveDialog = false
                                            pendingPasswordSave = null
                                            pendingGeckoPasswordSave = null
                                            scope.launch {
                                                val managerEnabled = try {
                                                    com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity)
                                                } catch (_: Exception) { false }
                                                if (!managerEnabled) {
                                                    dismissGeckoOffer()
                                                    Toast.makeText(this@MainActivity, "Password manager is off; password not saved.", Toast.LENGTH_SHORT).show()
                                                    return@launch
                                                }
                                                if (!com.click.browser.engine.PrivateTabLock.canLock(this@MainActivity)) {
                                                    dismissGeckoOffer()
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Set up a device lock before saving passwords in Click's vault.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    return@launch
                                                }
                                                val promptStarted = promptPasswordAction(
                                                    title = "Confirm password save",
                                                    subtitle = "Authenticate before updating Click's saved-password vault",
                                                    onCancelled = { dismissGeckoOffer() }
                                                ) {
                                                    scope.launch {
                                                        val stillEnabled = try {
                                                            com.click.browser.engine.PasswordManager.isEnabled(this@MainActivity)
                                                        } catch (_: Exception) { false }
                                                        if (!stillEnabled) {
                                                            dismissGeckoOffer()
                                                            Toast.makeText(this@MainActivity, "Password manager is off; password not saved.", Toast.LENGTH_SHORT).show()
                                                            return@launch
                                                        }
                                                        if (pwOffer != null) {
                                                            val saveTab = tabs.firstOrNull { it.id == pwOffer.tabId }
                                                            val offerStillValid = saveTab != null &&
                                                                currentTab.id == pwOffer.tabId &&
                                                                tabs.indexOf(saveTab) == activeTabIndex &&
                                                                !saveTab.isIncognito &&
                                                                com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                    pwOffer.sourceOrigin,
                                                                    saveTab.webView?.url.orEmpty()
                                                                )
                                                            val saved = if (offerStillValid) {
                                                                try {
                                                                    com.click.browser.engine.PasswordManager.saveForOrigin(
                                                                        this@MainActivity,
                                                                        pwSave.origin,
                                                                        pwSave.username,
                                                                        pwSave.password
                                                                    )
                                                                    true
                                                                } catch (_: Exception) { false }
                                                            } else false
                                                            val notice = when {
                                                                !offerStillValid -> "Page changed; password not saved."
                                                                saved -> "Password saved (encrypted)."
                                                                else -> "Could not save password."
                                                            }
                                                            Toast.makeText(this@MainActivity, notice, Toast.LENGTH_SHORT).show()
                                                        } else if (geckoPwOffer != null) {
                                                            val saveTab = tabs.firstOrNull { it.id == geckoPwOffer.tabId }
                                                            val liveSession = saveTab?.browserSession as? GeckoBrowserTabSession
                                                            val originValid = com.click.browser.engine.PasswordOriginPolicy.secureOrigin(
                                                                pwSave.origin, isMainFrame = true
                                                            ) == pwSave.origin
                                                            val pageStillMatches = saveTab != null &&
                                                                com.click.browser.engine.PasswordOriginPolicy.isSameSecureOrigin(
                                                                    pwSave.origin, saveTab.url
                                                                )
                                                            val offerStillValid = saveTab != null && originValid && pageStillMatches &&
                                                                currentTab.id == geckoPwOffer.tabId &&
                                                                tabs.indexOf(saveTab) == activeTabIndex &&
                                                                saveTab.engine == BrowserTabEngine.GECKOVIEW &&
                                                                !saveTab.isIncognito && liveSession?.session === geckoPwOffer.session
                                                            if (!offerStillValid) {
                                                                dismissGeckoOffer()
                                                                Toast.makeText(this@MainActivity, "Page changed; password not saved.", Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                try {
                                                                    com.click.browser.engine.PasswordManager.saveForOrigin(
                                                                        this@MainActivity,
                                                                        pwSave.origin,
                                                                        pwSave.username,
                                                                        pwSave.password
                                                                    )
                                                                    geckoPwOffer.completion.complete(
                                                                        geckoPwOffer.request.confirm(geckoPwOffer.option)
                                                                    )
                                                                    Toast.makeText(this@MainActivity, "Password saved (encrypted).", Toast.LENGTH_SHORT).show()
                                                                } catch (_: Exception) {
                                                                    dismissGeckoOffer()
                                                                    Toast.makeText(this@MainActivity, "Could not save password.", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (!promptStarted) {
                                                    dismissGeckoOffer()
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Authentication could not be started; password not saved.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }) {
                                            Text("Save")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            showPasswordSaveDialog = false
                                            pendingPasswordSave = null
                                            pendingGeckoPasswordSave = null
                                            dismissGeckoOffer()
                                        }) {
                                            Text("Not now")
                                        }
                                    }
                                )
                            }
                            if (showTamperDialog) {
                                // Warning for repackaged/modified copies.
                                // Dismissible (back press / outside tap / Dismiss), but AI chat
                                // stays disabled while tamperBlocked is true (Kilo review).
                                AlertDialog(
                                    onDismissRequest = { showTamperDialog = false },
                                    title = { Text("Warning") },
                                    text = {
                                        Text("Warning: this copy of Click Browser appears modified or repackaged. AI features are disabled for your safety.")
                                    },
                                    confirmButton = {
                                        TextButton(onClick = { showTamperDialog = false }) {
                                            Text("Understood")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showTamperDialog = false }) {
                                            Text("Dismiss")
                                        }
                                    }
                                )
                            }
                            var aiChatExpanded by remember { mutableStateOf(false) }
                            // Ask AI panel free-drag offset (Prince, 2026-11-10): the
                            // panel can be dragged anywhere by its title bar; the
                            // offset resets whenever the panel closes.
                            var aiPanelDragX by remember { mutableStateOf(0f) }
                            var aiPanelDragY by remember { mutableStateOf(0f) }
                            LaunchedEffect(showAiChat) {
                                if (!showAiChat) {
                                    aiPanelDragX = 0f
                                    aiPanelDragY = 0f
                                }
                            }
                            val aiChatPanelShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            // AI chat panel — one-shot slide/spring entrance (battery-safe:
                            // no continuous animation).
                            androidx.compose.animation.AnimatedVisibility(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .offset {
                                        IntOffset(
                                            aiPanelDragX.roundToInt(),
                                            aiPanelDragY.roundToInt()
                                        )
                                    }
                                    .fillMaxWidth()
                                    .animateContentSize()
                                    .fillMaxHeight(AiChatPanelLayoutPolicy.heightFraction(aiChatExpanded))
                                    .shadow(12.dp, aiChatPanelShape)
                                    .clip(aiChatPanelShape),
                                visible = showAiChat && !tamperBlocked,
                                enter = androidx.compose.animation.slideInVertically(
                                    initialOffsetY = { it },
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioLowBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                                    )
                                ) + androidx.compose.animation.fadeIn(),
                                exit = androidx.compose.animation.slideOutVertically(
                                    targetOffsetY = { it },
                                    animationSpec = androidx.compose.animation.core.tween(220)
                                ) + androidx.compose.animation.fadeOut(
                                    animationSpec = androidx.compose.animation.core.tween(180)
                                )
                            ) {
                            if (showAiChat && !tamperBlocked) {
                                // Key resolution: the user's own Settings key wins; otherwise fall
                                // back to the built-in Groq key (XOR-obfuscated in BuildConfig,
                                // decoded at runtime — see KeyObfuscator).
                                val effectiveAiKey = aiApiKey.ifBlank {
                                    KeyObfuscator.decode(BuildConfig.GROQ_API_KEY_OBF)
                                }
                                val usingBuiltInKey = aiApiKey.isBlank() &&
                                    BuildConfig.GROQ_API_KEY_OBF.isNotBlank()
                                val aiComparisonTabOptions = tabs.mapNotNull { tab ->
                                    val webView = tab.webView ?: return@mapNotNull null
                                    val tabUrl = webView.url?.takeIf { it.isNotBlank() } ?: tab.url
                                    if (
                                        AiTabComparisonPolicy.isEligible(
                                            isPrivateTab = tab.isIncognito,
                                            engine = tab.engine,
                                            hasLoadedContent = tab.hasCommittedContent && !tab.isPageLoading && webView.progress >= 100,
                                            pageUrl = tabUrl
                                        )
                                    ) {
                                        AiTabComparisonOption(id = tab.id, title = tab.title, url = tabUrl)
                                    } else {
                                        null
                                    }
                                }
                                AiChatScreen(
                                    apiKey = effectiveAiKey,
                                    providerId = if (usingBuiltInKey) "groq" else aiProvider,
                                    model = aiModel,
                                    secureDns = secureDnsEnabled,
                                    usingBuiltInKey = usingBuiltInKey,
                                    isExpanded = aiChatExpanded,
                                    onToggleExpanded = { aiChatExpanded = !aiChatExpanded },
                                    onPanelDrag = { dragX, dragY ->
                                        aiPanelDragX = (aiPanelDragX + dragX).coerceIn(-600f, 600f)
                                        aiPanelDragY = (aiPanelDragY + dragY).coerceIn(-1200f, 400f)
                                    },
                                    pageTitle = currentTab.title,
                                    pageUrl = currentTab.url,
                                    pageContextIdentity = currentTab.id,
                                    selectedText = pendingAiSelectedText?.selection,
                                    selectedTextSessionIdentity = pendingAiSelectedText?.selectionId.orEmpty(),
                                    canSharePageContext = pendingAiSelectedText == null &&
                                        com.click.browser.engine.AiPageContextPolicy.canOfferPageContext(
                                        isPrivateTab = currentTab.isIncognito,
                                        isWebViewSupported = currentTab.engine == BrowserTabEngine.WEBVIEW && currentTab.webView != null,
                                        pageUrl = currentTab.url
                                    ),
                                    onCancelSelectedText = {
                                        pendingAiSelectedText = null
                                        showAiChat = false
                                    },
                                    onRequestPageContext = { onCaptured ->
                                        val requestedTabId = currentTab.id
                                        val requestedUrl = currentTab.url
                                        val requestedWebView = currentTab.webView
                                        val mayCapture = pendingAiSelectedText == null &&
                                            com.click.browser.engine.AiPageContextPolicy.canOfferPageContext(
                                            isPrivateTab = currentTab.isIncognito,
                                            isWebViewSupported = currentTab.engine == BrowserTabEngine.WEBVIEW && requestedWebView != null,
                                            pageUrl = requestedUrl
                                        )
                                        if (!mayCapture || requestedWebView == null) {
                                            onCaptured("")
                                        } else {
                                            requestedWebView.evaluateJavascript(
                                                "(function(){try{return (document.body&&document.body.innerText||'').replace(/\\s+/g,' ').trim().slice(0,3000);}catch(e){return '';}})()"
                                            ) { raw ->
                                                val samePageStillActive = currentTab.id == requestedTabId &&
                                                    currentTab.url == requestedUrl &&
                                                    pendingAiSelectedText == null &&
                                                    !currentTab.isIncognito &&
                                                    currentTab.engine == BrowserTabEngine.WEBVIEW
                                                if (!samePageStillActive) {
                                                    onCaptured("")
                                                } else {
                                                    val excerpt = try {
                                                        if (raw != null && raw != "null") {
                                                            org.json.JSONTokener(raw).nextValue().toString()
                                                        } else {
                                                            ""
                                                        }
                                                    } catch (_: Exception) {
                                                        ""
                                                    }
                                                    onCaptured(excerpt.take(com.click.browser.engine.AiPageContextPolicy.MAX_EXCERPT_CHARS))
                                                }
                                            }
                                        }
                                    },
                                    comparisonTabs = aiComparisonTabOptions,
                                    onRequestTabComparisonContext = { requestedTabs, onCaptured ->
                                        if (pendingAiSelectedText != null) {
                                            onCaptured(null)
                                            null
                                        } else {
                                            val captureTargets = requestedTabs.mapNotNull { option ->
                                                val tab = tabs.firstOrNull { it.id == option.id }
                                                val webView = tab?.webView
                                                val actualUrl = webView?.url?.takeIf { it.isNotBlank() } ?: tab?.url.orEmpty()
                                                if (
                                                    tab != null && webView != null &&
                                                    tab.title == option.title && actualUrl == option.url &&
                                                    AiTabComparisonPolicy.isEligible(
                                                        isPrivateTab = tab.isIncognito,
                                                        engine = tab.engine,
                                                        hasLoadedContent = tab.hasCommittedContent && !tab.isPageLoading && webView.progress >= 100,
                                                        pageUrl = actualUrl
                                                    )
                                                ) {
                                                    Triple(option, tab, webView)
                                                } else {
                                                    null
                                                }
                                            }
                                            if (captureTargets.size != requestedTabs.size) {
                                                onCaptured(null)
                                                null
                                            } else {
                                                val handler = android.os.Handler(android.os.Looper.getMainLooper())
                                                val capturedTextById = mutableMapOf<String, String>()
                                                var finished = false
                                                val timeout = Runnable {
                                                    if (!finished) {
                                                        finished = true
                                                        onCaptured(null)
                                                    }
                                                }
                                                fun finishCapture(result: Map<String, String>?) {
                                                    if (finished) return
                                                    finished = true
                                                    handler.removeCallbacks(timeout)
                                                    onCaptured(result)
                                                }
                                                fun captureAt(index: Int) {
                                                    if (finished) return
                                                    if (index >= captureTargets.size) {
                                                        finishCapture(capturedTextById.toMap())
                                                        return
                                                    }
                                                    val (option, expectedTab, expectedWebView) = captureTargets[index]
                                                    runCatching {
                                                        expectedWebView.evaluateJavascript(
                                                            AiTabComparisonPolicy.VISIBLE_TEXT_SCRIPT
                                                        ) response@{ raw ->
                                                            if (finished) return@response
                                                            val liveTab = tabs.firstOrNull { it.id == option.id }
                                                            val liveWebView = liveTab?.webView
                                                            val liveUrl = liveWebView?.url?.takeIf { it.isNotBlank() }
                                                                ?: liveTab?.url.orEmpty()
                                                            val stillMatches = liveTab === expectedTab &&
                                                                liveWebView === expectedWebView &&
                                                                pendingAiSelectedText == null &&
                                                                liveTab?.title == option.title && liveUrl == option.url &&
                                                                liveTab?.let {
                                                                    AiTabComparisonPolicy.isEligible(
                                                                        isPrivateTab = it.isIncognito,
                                                                        engine = it.engine,
                                                                        hasLoadedContent = it.hasCommittedContent && !it.isPageLoading && expectedWebView.progress >= 100,
                                                                        pageUrl = liveUrl
                                                                    )
                                                                } == true
                                                            if (!stillMatches) {
                                                                finishCapture(null)
                                                                return@response
                                                            }
                                                            val visibleText = try {
                                                                if (raw != null && raw != "null") {
                                                                    org.json.JSONTokener(raw).nextValue().toString()
                                                                } else {
                                                                    ""
                                                                }
                                                            } catch (_: Exception) {
                                                                ""
                                                            }
                                                            if (visibleText.isBlank()) {
                                                                finishCapture(null)
                                                            } else {
                                                                capturedTextById[option.id] = visibleText.take(
                                                                    AiTabComparisonPolicy.MAX_EXCERPT_CHARS_PER_TAB
                                                                )
                                                                captureAt(index + 1)
                                                            }
                                                        }
                                                    }.onFailure {
                                                        finishCapture(null)
                                                    }
                                                }
                                                handler.postDelayed(timeout, 12_000L)
                                                captureAt(0)
                                                val cancelCapture: () -> Unit = {
                                                    if (!finished) {
                                                        finished = true
                                                        handler.removeCallbacks(timeout)
                                                    }
                                                }
                                                cancelCapture
                                            }
                                        }
                                    },
                                    onOpenUrl = { targetUri ->
                                        pendingAiSelectedText = null
                                        showAiChat = false
                                        val destination = cleanTrackingUrl(formatUrl(targetUri, currentSearchEngineSetting))
                                        currentTab.url = destination
                                        currentTab.browserSession?.loadUrl(destination)
                                    },
                                    onReportMessage = { text ->
                                        // In-app reporting (Play AI-Generated Content policy):
                                        // persist the flagged response on-device, then confirm.
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[AppSettings.AI_REPORTS_JSON] =
                                                    AppSettings.appendReport(prefs[AppSettings.AI_REPORTS_JSON], text)
                                            }
                                        }
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Thanks — report recorded.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onOpenSettings = {
                                        pendingAiSelectedText = null
                                        showAiChat = false
                                        showSettings = true
                                    },
                                    onClose = {
                                        pendingAiSelectedText = null
                                        showAiChat = false
                                    }
                                )
                            }
                            } // AnimatedVisibility (AI chat slide/spring)
                            }

                            @Composable
                            fun BrowserSheetsMenus() {
                            if (showPrivacyGuards) {
                                PrivacyGuardsScreen(
                                    dntEnabled = dntEnabled,
                                    onToggleDnt = { value ->
                                        dntEnabled = value
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.DNT_ENABLED] = value } }
                                    },
                                    gpcEnabled = gpcEnabled,
                                    onToggleGpc = { value ->
                                        gpcEnabled = value
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.GPC_ENABLED] = value } }
                                    },
                                    secureDns = secureDnsEnabled,
                                    onToggleSecureDns = { value ->
                                        secureDnsEnabled = value
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.SECURE_DNS_ENABLED] = value } }
                                    },
                                    webrtcBlocked = webrtcBlocked,
                                    onToggleWebrtcBlocked = { value ->
                                        webrtcBlocked = value
                                        scope.launch { dataStore.edit { prefs -> prefs[AppSettings.WEBRTC_BLOCKED] = value } }
                                    },
                                    webrtcRunning = webrtcTestRunning,
                                    webrtcResult = webrtcResult,
                                    onRunWebrtcTest = { runWebrtcLeakTest() },
                                    onClose = { showPrivacyGuards = false }
                                )
                            }

                            // Find in Page overlay
                            if (showFindInPageDialog) {
                                val captureGeckoFind: (org.mozilla.geckoview.GeckoResult<org.mozilla.geckoview.GeckoSession.FinderResult>) -> Unit = { pending ->
                                    val generation = findGeneration
                                    pending.accept(
                                        { result ->
                                            // Drop results that land after the
                                            // query changed or the dialog closed.
                                            if (generation == findGeneration && showFindInPageDialog) {
                                                findSearchPending = false
                                                findMatchCurrent = result?.current ?: 0
                                                findMatchTotal = result?.total ?: 0
                                            }
                                        },
                                        {
                                            // A failed find (e.g. session closed)
                                            // must not leave the previous query's
                                            // counts on screen.
                                            if (generation == findGeneration && showFindInPageDialog) {
                                                findSearchPending = false
                                                findMatchCurrent = 0
                                                findMatchTotal = 0
                                            }
                                        }
                                    )
                                }
                                // WebView reports match counts via a find
                                // listener (0-based ordinal -> store 1-based).
                                // Keyed on the WebView/session identity itself
                                // so the listener re-attaches when the live
                                // WebView appears or is replaced under the
                                // same tab id, and is cleared from the exact
                                // instance it was set on.
                                val findWebView = currentTab.webView
                                val findSession = currentTab.browserSession
                                // Keyed on findGeneration as well, so a query
                                // change swaps in a listener bound to the new
                                // generation (and disposes the old one).
                                androidx.compose.runtime.DisposableEffect(currentTab.id, findWebView, findSession, findGeneration) {
                                    val generation = findGeneration
                                    if (findSession !is GeckoBrowserTabSession) {
                                        findWebView?.setFindListener { activeOrdinal, totalMatches, isDoneCounting ->
                                            // While counting is in progress the
                                            // totals are not final (reported as
                                            // -1); only publish completed counts
                                            // that belong to the current search —
                                            // a queued callback from the previous
                                            // query must not resurrect its counts.
                                            if (isDoneCounting && generation == findGeneration) {
                                                findSearchPending = false
                                                findMatchCurrent = activeOrdinal + 1
                                                findMatchTotal = totalMatches
                                            }
                                        }
                                    }
                                    onDispose { findWebView?.setFindListener(null) }
                                }
                                val clearFindMatches: () -> Unit = {
                                    val geckoSession = currentTab.browserSession as? GeckoBrowserTabSession
                                    if (geckoSession != null) geckoSession.session.finder.clear()
                                    else currentTab.webView?.clearMatches()
                                }
                                val dismissFindInPage: () -> Unit = {
                                    findGeneration++
                                    findSearchPending = false
                                    findMatchCurrent = 0
                                    findMatchTotal = 0
                                    FindInPagePolicy.dismiss(
                                        clearMatches = clearFindMatches,
                                        hideDialog = { showFindInPageDialog = false }
                                    )
                                }
                                AlertDialog(
                                    onDismissRequest = dismissFindInPage,
                                    title = { Text("Find in Page") },
                                    text = {
                                        Column {
                                        OutlinedTextField(
                                            value = findQuery,
                                            onValueChange = { query ->
                                                findQuery = query
                                                when (val action = FindInPagePolicy.actionForQuery(query)) {
                                                    FindInPageAction.Clear -> {
                                                        findGeneration++
                                                        findSearchPending = false
                                                        findMatchCurrent = 0
                                                        findMatchTotal = 0
                                                        clearFindMatches()
                                                    }
                                                    is FindInPageAction.Search -> {
                                                        // Reset counts up front so the
                                                        // label never shows the previous
                                                        // query's position (or a premature
                                                        // "No results") while this search
                                                        // is still running.
                                                        findGeneration++
                                                        findMatchCurrent = 0
                                                        findMatchTotal = 0
                                                        val geckoSession = currentTab.browserSession as? GeckoBrowserTabSession
                                                        if (geckoSession != null) {
                                                            findSearchPending = true
                                                            geckoSession.session.finder.setDisplayFlags(
                                                                org.mozilla.geckoview.GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
                                                            )
                                                            captureGeckoFind(
                                                                geckoSession.session.finder.find(
                                                                    action.query,
                                                                    org.mozilla.geckoview.GeckoSession.FINDER_FIND_FORWARD
                                                                )
                                                            )
                                                        } else if (currentTab.webView != null) {
                                                            findSearchPending = true
                                                            currentTab.webView?.findAllAsync(action.query)
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("Find text...") }
                                        )
                                        if (findQuery.isNotBlank()) {
                                            Text(
                                                FindInPagePolicy.statusLabel(findMatchCurrent, findMatchTotal, findSearchPending),
                                                fontSize = 12.sp,
                                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                modifier = Modifier.padding(top = 6.dp)
                                            )
                                        }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val geckoSession = currentTab.browserSession as? GeckoBrowserTabSession
                                            if (geckoSession != null) captureGeckoFind(
                                                geckoSession.session.finder.find(
                                                    null, org.mozilla.geckoview.GeckoSession.FINDER_FIND_BACKWARDS
                                                )
                                            ) else currentTab.webView?.findNext(false)
                                        }) {
                                            Text("Prev")
                                        }
                                    },
                                    dismissButton = {
                                        Row {
                                            TextButton(onClick = {
                                                val geckoSession = currentTab.browserSession as? GeckoBrowserTabSession
                                                if (geckoSession != null) captureGeckoFind(
                                                    geckoSession.session.finder.find(
                                                        null, org.mozilla.geckoview.GeckoSession.FINDER_FIND_FORWARD
                                                    )
                                                ) else currentTab.webView?.findNext(true)
                                            }) {
                                                Text("Next")
                                            }
                                            TextButton(onClick = dismissFindInPage) {
                                                Text("Close")
                                            }
                                        }
                                    }
                                )
                            }

                            // Chrome/Mises-style browser menu (bottom sheet). Every item
                            // works — New tab, New private tab, Tabs switcher,
                            // History, Delete browsing data, Downloads, Bookmarks,
                            // Recent tabs, Share,
                            // Find in page, Translate, Wide layout, Reload/Stop, Settings.
                            if (showBrowserMenu) {
                                // Real working-extension count for the
                                // menu row (IronFox shows it too): load
                                // once if we have never listed add-ons.
                                LaunchedEffect(Unit) {
                                    if (!installedAddonPanelLoaded &&
                                        !installedAddonPanelLoading
                                    ) {
                                        loadInstalledAddonPanelItems()
                                    }
                                }
                                val menuPageHost = try {
                                    android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                                } catch (_: Exception) { "" }
                                val menuDesktopForSite = DesktopLayoutPolicy.enabledForHost(
                                    menuPageHost, desktopOverrides, activeMode,
                                    forceDesktopMode, effectiveDesktopDefault
                                )
                                BrowserMenuSheet(
                                    theme = theme,
                                    mode = activeMode,
                                    isDesktopForSite = menuDesktopForSite,
                                    hasCurrentPage = currentTab.url.isNotBlank() && currentTab.url != "about:blank",
                                    isPageLoading = currentTab.isPageLoading,
                                    canReload = canReloadCurrentTab(),
                                    onReload = { showBrowserMenu = false; reloadCurrentTab() },
                                    onStopLoading = { showBrowserMenu = false; stopCurrentTabLoading() },
                                    onHome = {
                                        showBrowserMenu = false
                                        selectOrCreateHomeTab()
                                    },
                                    onOpenFeaturesDrawer = {
                                        showBrowserMenu = false
                                        scope.launch { drawerState.open() }
                                    },
                                    onNewTab = {
                                        showBrowserMenu = false
                                        tabs.add(TabItem(url = homeUrl(), title = "New Tab"))
                                        activeTabIndex = tabs.size - 1
                                    },
                                    onNewPrivateTab = {
                                        showBrowserMenu = false
                                        tabs.add(TabItem(url = "about:blank", title = "Private Tab", isIncognito = true))
                                        activeTabIndex = tabs.size - 1
                                        Toast.makeText(this@MainActivity, "Private tab opened — history is not recorded.", Toast.LENGTH_SHORT).show()
                                    },
                                    onOpenTabSwitcher = {
                                        showBrowserMenu = false
                                        showTabsManager = true
                                    },
                                    onHistory = { showBrowserMenu = false; showHistory = true },
                                    onDeleteBrowsingData = {
                                        showBrowserMenu = false
                                        showDeleteBrowsingConfirm = true
                                    },
                                    onDownloads = {
                                        showBrowserMenu = false
                                        showDownloads = true
                                    },
                                    onPlaylist = {
                                        showBrowserMenu = false
                                        playlistSeedUrl = null
                                        showPlaylist = true
                                    },
                                    onStreamPlayer = {
                                        showBrowserMenu = false
                                        showStreamPlayer = true
                                    },
                                    onBookmarks = { showBrowserMenu = false; showBookmarks = true },
                                    onAddBookmark = {
                                        showBrowserMenu = false
                                        val bookmark = com.click.browser.data.BookmarkAddPolicy.prepare(
                                            currentTab.title,
                                            currentTab.url
                                        )
                                        if (bookmark == null) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Open a valid web page before adding a bookmark.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            scope.launch {
                                                val added = repository.addBookmark(bookmark)
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    if (added) "Bookmark added." else "Already bookmarked.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onGames = { showBrowserMenu = false; showClickPage = "games" },
                                    onRecentTabs = { showBrowserMenu = false; showRecentTabs = true },
                                    onShare = {
                                        showBrowserMenu = false
                                        val url = currentTab.url
                                        if (url == "about:blank") {
                                            Toast.makeText(this@MainActivity, "Nothing to share yet.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, currentTab.title)
                                                putExtra(Intent.EXTRA_TEXT, "${currentTab.title}\n$url")
                                            }
                                            startActivity(Intent.createChooser(share, "Share page via"))
                                        }
                                    },
                                    onOpenInApp = {
                                        showBrowserMenu = false
                                        this@MainActivity.openPageInExternalApp(currentTab.url)
                                    },
                                    onUserscripts = { showBrowserMenu = false; showUserscripts = true },
                                    onExtensions = { showBrowserMenu = false; requestExtensionsForTab(currentTab) },
                                    onFindInPage = {
                                        showBrowserMenu = false
                                        findQuery = ""
                                        showFindInPageDialog = true
                                    },
                                    onTranslate = {
                                        showBrowserMenu = false
                                        val url = currentTab.url
                                        if (url == "about:blank" || !url.startsWith("http")) {
                                            Toast.makeText(this@MainActivity, "Open a page first to translate it.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            // On-device ML Kit translation sheet.
                                            showTranslateSheet = true
                                        }
                                    },
                                    onToggleDesktopSite = {
                                        showBrowserMenu = false
                                        scope.launch {
                                            if (menuPageHost.isEmpty() || currentTab.url == "about:blank") {
                                                Toast.makeText(this@MainActivity, "Open a page first.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                persistDesktopOverride(menuPageHost, !menuDesktopForSite)
                                                val nextWideLayout = DesktopLayoutPolicy.enabledForHost(
                                                    menuPageHost, liveDesktopOverrides, activeMode,
                                                    forceDesktopMode, effectiveDesktopDefault
                                                )
                                                applyWideLayoutToTab(currentTab, nextWideLayout)
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    if (nextWideLayout) "Wide layout enabled for $menuPageHost"
                                                    else "Mobile layout restored for $menuPageHost",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onSiteSettings = {
                                        showBrowserMenu = false
                                        if (currentTab.url == "about:blank" || !currentTab.url.startsWith("http")) {
                                            Toast.makeText(this@MainActivity, "Open a page first to change its site settings.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            showSiteSettings = true
                                        }
                                    },
                                    onSettings = { showBrowserMenu = false; showSettings = true },
                                    onVpn = { showBrowserMenu = false; showVpn = true },
                                    visibleItems = MenuCustomization.effectiveVisibleItems(menuOrder, menuHidden),
                                    onCustomizeMenu = { showBrowserMenu = false; showMenuCustomize = true },
                                    canGoBack = currentTab.canGoBack,
                                    canGoForward = currentTab.canGoForward,
                                    onBack = {
                                        showBrowserMenu = false
                                        currentTab.browserSession.goBackIfPossible()
                                    },
                                    onForward = {
                                        showBrowserMenu = false
                                        currentTab.browserSession.goForwardIfPossible()
                                    },
                                    extensionsWorkingCount = if (installedAddonPanelLoaded) installedAddonPanelItems.count { it.isWorking } else null,
                                    extensionsApplicable = !currentTab.isIncognito && currentTab.engine == BrowserTabEngine.GECKOVIEW,
                                    onQuit = {
                                        showBrowserMenu = false
                                        // Flush session before exit: the debounced saver may not have run yet. finishAffinity: onDestroy sees isFinishing, so "Clear data on exit" is honoured on Quit too.
                                        scope.launch {
                                            if (!liveFlags.clearOnExit && !clearOnExitCached) runCatching { SessionRestore.saveSession(this@MainActivity, V9Engine.bootMode, liveRestoreTabs, liveRestoreActiveIndex) }
                                            finishAffinity()
                                        }
                                    },
                                    onDismiss = { showBrowserMenu = false }
                                )
                            }

                            // "Customize menu" sheet (reorder + hide menu items).
                            if (showMenuCustomize) {
                                MenuCustomizeSheet(
                                    theme = theme,
                                    initialOrder = menuOrder,
                                    initialHidden = menuHidden,
                                    onSave = { order, hidden ->
                                        menuOrder = order
                                        menuHidden = hidden
                                        scope.launch {
                                            dataStore.edit { prefs ->
                                                prefs[MenuCustomization.MENU_ORDER_JSON] =
                                                    MenuCustomization.orderToJson(order)
                                                prefs[MenuCustomization.MENU_HIDDEN_JSON] =
                                                    MenuCustomization.hiddenToJson(hidden)
                                            }
                                        }
                                    },
                                    onDismiss = { showMenuCustomize = false }
                                )
                            }

                            // Recent tabs (recently closed, re-openable)
                            if (showRecentTabs) {
                                RecentTabsScreen(
                                    closedTabs = RecentlyClosedTabs.list(activeMode),
                                    theme = theme,
                                    onReopen = { ct ->
                                        reopenClosedTab(ct)
                                        showRecentTabs = false
                                    },
                                    onRemove = { ct -> RecentlyClosedTabs.remove(ct) },
                                    onClearAll = { RecentlyClosedTabs.clear(activeMode) },
                                    onClose = { showRecentTabs = false }
                                )
                            }

                            // Delete browsing data — confirmation first, then close all sessions before clearing.
                            if (showDeleteBrowsingConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showDeleteBrowsingConfirm = false },
                                    title = { Text("Delete browsing data?") },
                                    text = {
                                        Text(
                                            "This closes all open tabs (including private tabs), clears Click history and recently closed tabs for the current mode profile (each mode has its own separate profile), and clears the current mode's session snapshot. It waits for WebView cookie removal and requests WebView cache/DOM-storage deletion. GeckoView's mode-specific purge is requested after its sessions close; GeckoView 153 exposes no completion result for this context-scoped API, so Click cannot verify that backend purge finished. A fresh blank tab will open."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val modeToClear = activeMode
                                            discardPendingTabUndoForMode(modeToClear)
                                            scope.launch {
                                                normalTabExtensionRouter?.closePopup()
                                                tabs.forEach { tab ->
                                                    val webView = tab.webView
                                                    if (webView != null) {
                                                        runCatching { webView.stopLoading() }
                                                        runCatching { webView.clearHistory() }
                                                        runCatching { webView.clearCache(true) }
                                                        liveWebViews.remove(webView)
                                                    }
                                                    val session = tab.browserSession
                                                    if (session != null) {
                                                        runCatching { session.stopLoading() }
                                                        runCatching { session.detachFromParent() }
                                                        liveBrowserSessions.remove(session)
                                                        runCatching { session.destroy() }
                                                        tab.attachBrowserSession(null)
                                                    } else {
                                                        runCatching { webView?.destroy() }
                                                    }
                                                    tab.takePendingGeckoSession()?.let { pending -> runCatching { pending.close() } }
                                                }
                                                tabs.clear()
                                                requestGeckoModeDataClear(modeToClear)
                                                RecentlyClosedTabs.clearHistoryAndRecentlyClosedForMode(modeToClear) { historyMode ->
                                                    repository.clearHistoryFor(historyMode)
                                                }
                                                com.click.browser.engine.SessionRestore.clearSession(this@MainActivity, modeToClear)
                                                kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { continuation ->
                                                    android.webkit.CookieManager.getInstance().removeAllCookies { removed ->
                                                        if (continuation.isActive) {
                                                            continuation.resumeWith(Result.success(removed))
                                                        }
                                                    }
                                                }
                                                android.webkit.CookieManager.getInstance().flush()
                                                android.webkit.WebStorage.getInstance().deleteAllData()
                                                geckoTabActionsState.value = emptyMap()
                                                geckoTabPopupState.value = null
                                                tabs.add(TabItem(url = "about:blank", title = "New Tab"))
                                                activeTabIndex = 0
                                                showDeleteBrowsingConfirm = false
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "History and recently closed tabs cleared; WebView cookies cleared; DOM storage/cache deletion requested. Gecko profile purge requested; GeckoView 153 exposes no completion result.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }) {
                                            Text("Close tabs and clear")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showDeleteBrowsingConfirm = false }) { Text("Cancel") }
                                    }
                                )
                            }

                            // Text scaling (accessibility): live slider + optional
                            }

                            @Composable
                            fun BrowserSheetsOverlays() {
                            // per-site persistence. Applies instantly to the
                            // current tab via WebView textZoom.
                            if (showTextScaleSheet) {
                                val sheetHost = try {
                                    android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                                } catch (_: Exception) { "" }
                                val hostOverride = sheetHost.isNotEmpty() && hostTextScales.containsKey(sheetHost)
                                com.click.browser.ui.screens.TextScaleSheet(
                                    theme = theme,
                                    host = sheetHost,
                                    currentScale = sheetScale,
                                    globalScale = globalTextScale,
                                    hostHasOverride = hostOverride,
                                    onScaleChange = { v ->
                                        val clamped = com.click.browser.engine.TextScaleStore.clamp(v)
                                        sheetScale = clamped
                                        currentTab.webView?.settings?.textZoom = clamped
                                    },
                                    onSaveForSite = { save ->
                                        scope.launch {
                                            if (sheetHost.isNotEmpty()) {
                                                if (save) {
                                                    com.click.browser.engine.TextScaleStore.setHostScale(
                                                        this@MainActivity, sheetHost, sheetScale
                                                    )
                                                    hostTextScales = hostTextScales + (sheetHost to sheetScale)
                                                } else {
                                                    com.click.browser.engine.TextScaleStore.clearHostScale(
                                                        this@MainActivity, sheetHost
                                                    )
                                                    hostTextScales = hostTextScales - sheetHost
                                                }
                                                liveHostTextScales = hostTextScales
                                            }
                                        }
                                    },
                                    onResetGlobal = {
                                        scope.launch {
                                            if (sheetHost.isNotEmpty()) {
                                                com.click.browser.engine.TextScaleStore.clearHostScale(
                                                    this@MainActivity, sheetHost
                                                )
                                                hostTextScales = hostTextScales - sheetHost
                                                liveHostTextScales = hostTextScales
                                            }
                                            sheetScale = globalTextScale
                                            currentTab.webView?.settings?.textZoom = globalTextScale
                                        }
                                    },
                                    onDismiss = { showTextScaleSheet = false },
                                    unavailableMessage = com.click.browser.engine.BrowserSettingCapabilityPolicy
                                        .availability(
                                            com.click.browser.engine.BrowserSetting.TEXT_SIZE,
                                            currentTab.engine
                                        )
                                        .takeIf { availability -> !availability.enabled }
                                        ?.description
                                )
                            }

                            // Biometric private-tab lock overlay — above
                            // everything except the cold-start splash. Auto-
                            // prompts for authentication when it appears.
                            if (privateLocked) {
                                LaunchedEffect(Unit) { promptUnlockPrivateTabs() }
                                com.click.browser.ui.screens.PrivateTabLockOverlay(
                                    theme = theme,
                                    useBiometricLabel = hasStrongBiometric,
                                    onUnlock = { promptUnlockPrivateTabs() }
                                )
                            }

                            // App lock overlay (1.8.9 C2) — above everything,
                            // including the private-tab lock. Auto-prompts.
                            if (appLocked) {
                                LaunchedEffect(Unit) { promptUnlockApp() }
                                com.click.browser.ui.screens.AppLockOverlay(
                                    theme = theme,
                                    useBiometricLabel = hasStrongBiometric,
                                    onUnlock = { promptUnlockApp() }
                                )
                            }

                            // QR scanner (1.8.9 C6): a scan routes exactly like
                            // typed address-bar input (URL opens, text searches).
                            if (showQrScanner) {
                                com.click.browser.ui.screens.QrScannerScreen(
                                    onScanned = { value ->
                                        showQrScanner = false
                                        pendingKeyboardDismissTabId = currentTab.id.takeIf {
                                            currentTab.engine == BrowserTabEngine.WEBVIEW
                                        }
                                        dismissBrowserKeyboard()
                                        val destination = cleanTrackingUrl(formatUrl(value, currentSearchEngineSetting))
                                        currentTab.url = destination
                                        currentTab.browserSession?.loadUrl(destination)
                                    },
                                    onClose = { showQrScanner = false }
                                )
                            }

                            // First launch: feature cards replace the every-launch intro.
                            if (onboardingReady && showOnboarding && !privateLocked) {
                                FirstRunOnboarding(onFinished = { finishFirstRunOnboarding() })
                            }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = browseBottomNavInset)
                            ) {

                                // Prince's top-bar rule (13 Nov): in ALL four
                                // modes the top carries ONLY the thin
                                // address-bar strip — no tab strip, no
                                // bookmarks bar, no extra header (see
                                // BrowseTopBarBlock). On the home dashboard
                                // the strip is the dashboard's own leading
                                // search bar, so the browse omnibox stays
                                // hidden there (showOverlays) instead of
                                // stacking a second bar above it; while
                                // browsing, only the omnibox strip shows.
                                // Simple mode ALWAYS keeps the bar at the top
                                // (Prince's rule) — the bottom-bar preference
                                // is ignored there.
                                if (!videoFullscreenActive &&
                                    (!(flagsUi.bottomAddressBar && activeMode != BrowserMode.SIMPLE) || showOverlays)
                                ) {
                                    BrowseTopBarBlock(showAddressBar = !showOverlays)
                                }

                                // Download box under the toolbar while any
                                // Click-engine or response download is active
                                // (larger card, timing, auto-hides after ~10s).
                                if (!immersiveMode) {
                                    DownloadActivityIndicator(
                                        mode = activeMode,
                                        theme = theme,
                                        onOpenDownloads = { showDownloads = true }
                                    )
                                }

                                // 4. MAIN CONTENT CONTAINER (WIDGET-STYLE DASHBOARD OR WEBVIEW)
                                // Nested-scroll: drives the toolbar auto-hide on page scroll.
                                // Ambient gradient backdrop (Prince, 15 Nov 2026):
                                // Click's own full-page wash behind the content —
                                // visible on the dashboard and behind the loading /
                                // error states of a web page. Gated on no committed
                                // content so no animation loop runs invisibly under
                                // a fully painted site (the site keeps its own design).
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .nestedScroll(toolbarScrollConnection)
                                        .then(
                                            if (!currentTab.hasCommittedContent) {
                                                Modifier.ambientGradientBackground(theme)
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    // Private tabs are about:blank too, but they
                                    // must NEVER show the normal dashboard
                                    // (news/history/recent tabs/profile would
                                    // leak into the private surface — Prince's
                                    // 16 Dec 2026 screenshot). Route by
                                    // homeSurfaceFor so incognito gets its own
                                    // clearly-private home.
                                    when (homeSurfaceFor(currentTab.url, currentTab.isIncognito)) {
                                        HomeSurface.PRIVATE_HOME -> key(currentTab.id) { PrivateTabHomeScreen(
                                            theme = theme,
                                            onNavigate = { input ->
                                                pendingKeyboardDismissTabId = currentTab.id.takeIf {
                                                    currentTab.engine == BrowserTabEngine.WEBVIEW
                                                }
                                                dismissBrowserKeyboard()
                                                val destination = cleanTrackingUrl(formatUrl(input, currentSearchEngineSetting))
                                                currentTab.url = destination
                                                currentTab.browserSession?.loadUrl(destination)
                                            }
                                        ) }
                                        HomeSurface.NORMAL_HOME -> HomeDashboardContent()
                                        HomeSurface.WEB_PAGE -> WebPageContent()
                                    }

                                // 7. DevTools lives in a dismissible bottom sheet now
                                // (see overlay screens below) — the website is never
                                // covered by a fixed panel.
                            }

                            // Auto page-translate bar (Prince, 2 Dec 2026):
                            // GeckoView's on-device engine detects the page
                            // language — this bar offers one-tap translation
                            // into the saved target language (default
                            // English, per Prince's choice), and translates
                            // on its own when "Auto-translate web pages" is
                            // on in the Translate sheet. Translation happens
                            // on the device; no page text leaves the phone.
                            val activeGeckoTabSession =
                                currentTab.browserSession as? GeckoBrowserTabSession
                            var activeTranslateState by remember {
                                mutableStateOf(PageTranslateState())
                            }
                            LaunchedEffect(currentTab.id, activeGeckoTabSession) {
                                activeTranslateState = PageTranslateState()
                                activeGeckoTabSession?.pageTranslateState?.collect {
                                    activeTranslateState = it
                                }
                            }
                            val translatePrefs by dataStore.data.map { prefs ->
                                (prefs[AppSettings.TRANSLATE_TARGET]
                                    ?.takeIf { it.isNotBlank() } ?: "en") to
                                    (prefs[AppSettings.TRANSLATE_AUTO] == true)
                            }.collectAsState(initial = "en" to false)
                            val translateTargetLang = translatePrefs.first
                            val translateAutoEnabled = translatePrefs.second
                            LaunchedEffect(
                                activeTranslateState.detectedLanguageTag,
                                translateTargetLang,
                                translateAutoEnabled,
                                currentTab.id
                            ) {
                                if (translateAutoEnabled &&
                                    !activeTranslateState.isTranslated &&
                                    !activeTranslateState.isBusy &&
                                    pageTranslateOfferTag(
                                        activeTranslateState.detectedLanguageTag,
                                        translateTargetLang
                                    ) != null
                                ) {
                                    activeGeckoTabSession?.translateActivePage(
                                        translateTargetLang
                                    )
                                }
                            }
                            var translateBarDismissedKey by remember {
                                mutableStateOf<String?>(null)
                            }
                            val translateBarKey = "${currentTab.id}|${currentTab.url}"
                            if (!showOverlays && !immersiveMode && !videoFullscreenActive &&
                                activeGeckoTabSession != null &&
                                currentTab.url.startsWith("http") &&
                                translateBarDismissedKey != translateBarKey
                            ) {
                                com.click.browser.ui.screens.TranslateOfferBar(
                                    theme = theme,
                                    state = activeTranslateState,
                                    targetLanguageTag = translateTargetLang,
                                    onTranslate = {
                                        activeGeckoTabSession.translateActivePage(
                                            translateTargetLang
                                        )
                                    },
                                    onRestore = {
                                        activeGeckoTabSession.restoreOriginalPage()
                                    },
                                    onDismiss = {
                                        translateBarDismissedKey = translateBarKey
                                    }
                                )
                            }

                            // Browsing bottom bar (Prince, 30 Nov 2026 —
                            // Mises-style bottom options): Home · Bookmark ·
                            // Search · Extensions · Tabs · Menu while a page
                            // is open. This supersedes the 14 Nov full-screen
                            // web rule for bottom chrome, on Prince's direct
                            // instruction. Skipped on the home dashboard (its
                            // own ClickBottomNav shows there), in immersive /
                            // fullscreen video, and when the opt-in bottom
                            // address bar already puts the chrome at the
                            // bottom edge.
                            val bottomBarBookmarks by repository.bookmarksFlow
                                .collectAsState(initial = emptyList())
                            if (!showOverlays && !immersiveMode && !videoFullscreenActive &&
                                !(flagsUi.bottomAddressBar && activeMode != BrowserMode.SIMPLE)
                            ) {
                                MisesBottomBar(
                                    theme = theme,
                                    isBookmarked = bottomBarBookmarks.any { it.url == currentTab.url },
                                    tabCount = tabs.size,
                                    onHome = {
                                        val home = homeUrl()
                                        currentTab.geckoNavigationFailure = null
                                        currentTab.url = home
                                        currentTab.browserSession?.loadUrl(home)
                                    },
                                    onBookmark = {
                                        if (bottomBarBookmarks.any { it.url == currentTab.url }) {
                                            scope.launch {
                                                repository.deleteBookmark(currentTab.url)
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Bookmark removed.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        } else {
                                            val bookmark = com.click.browser.data.BookmarkAddPolicy.prepare(
                                                currentTab.title,
                                                currentTab.url
                                            )
                                            if (bookmark == null) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Open a valid web page before adding a bookmark.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                scope.launch {
                                                    repository.addBookmark(bookmark)
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        "Bookmark added.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    onSearch = {
                                        toolbarVisible = true
                                        addressBarFocusRequest++
                                    },
                                    // Features button in the browsing bottom
                                    // bar (Prince, 2026-12-03 — his pick of
                                    // the three placements): one tap on a web
                                    // page opens the features drawer, beside
                                    // the restored side swipe.
                                    onFeatures = { scope.launch { drawerState.open() } },
                                    onExtensions = { requestExtensionsForTab(currentTab) },
                                    onTabs = { showTabsManager = true },
                                    onMenu = { showBrowserMenu = true }
                                )
                            }
                            }

                            // Premium bottom nav (Phase 1): Home · Tabs (count badge) · big glowing
                            // AI center · Bookmarks · Private · Menu. Theme follows the selected palette
                            // and per-mode light/dark choice.
                            if (showOverlays && !immersiveMode && !videoFullscreenActive) {
                                ClickBottomNav(
                                    theme = theme,
                                    tabCount = tabs.size,
                                    onHome = { selectOrCreateHomeTab() },
                                    onTabs = { showTabsManager = true },
                                    onAi = { if (tamperBlocked) showTamperDialog = true else showAiChat = true },
                                    onBookmarks = { showBookmarks = true },
                                    onPrivateTab = { handleFeature(FeatureId.PRIVATE_TAB) },
                                    isPrivateActive = currentTab.isIncognito,
                                    onMenu = { showBrowserMenu = true },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }

                            // SURFACE 2 — Browsing bottom nav: Menu · Home · Tabs · More.
                            // Back/forward stay in the address bar to avoid duplicate controls.
                            // (No center AI tab here — AI lives in the floating pill.)
                            // Polish: one-shot theme crossfade (battery-safe).
                            // Bottom-address-bar option: the address bar renders
                            // below the page instead of at the top. (Never in
                            // Simple mode — its bar stays at the top.)
                            if (flagsUi.bottomAddressBar && activeMode != BrowserMode.SIMPLE && showBrowseBottomChrome) {
                                // No bottom nav row to clear any more (14 Nov
                                // full-screen web rule), so the optional bottom
                                // address bar sits directly at the bottom edge.
                                Box(
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                ) {
                                    BrowseTopBarBlock()
                                }
                            }
                            // (Browsing bottom bar: the Mises-style bar in
                            // the main Column above, added 30 Nov 2026 on
                            // Prince's instruction — it supersedes the
                            // 14 Nov full-screen web rule for bottom chrome.)

                            val featureMenuPageHost = try {
                                android.net.Uri.parse(currentTab.url).host?.lowercase().orEmpty()
                            } catch (_: Exception) { "" }
                            val featureMenuWideLayout = DesktopLayoutPolicy.enabledForHost(
                                featureMenuPageHost, desktopOverrides, activeMode,
                                forceDesktopMode, effectiveDesktopDefault
                            )
                            // Keep the feature FAB on the home surface; hide it on loaded sites
                            // so it does not cover page content. Home remains in the 3-dot menu.
                            // Full-screen web rule (14 Nov 2026): the floating
                            // feature-menu button is a home-surface control; on
                            // web pages nothing floats over the page any more
                            // (it used to appear there while a page loaded).
                            if (!immersiveMode && !videoFullscreenActive && showOverlays) {
                                FeatureMenuFabOverlay(
                                    theme = theme,
                                    expanded = showFeatureMenu,
                                    activeMode = activeMode,
                                    activeEngine = currentTab.engine,
                                    hasLoadedPage = currentTabHasLoadedWebPage(),
                                    desktopLayoutEnabled = featureMenuWideLayout,
                                    onToggle = { showFeatureMenu = !showFeatureMenu },
                                    onDismiss = { showFeatureMenu = false },
                                    onModeChange = { mode ->
                                        showFeatureMenu = false
                                        // Mode switch needs restart — ask first via dialog.
                                        if (activeMode != mode) {
                                            pendingModeSwitch = mode
                                        } else {
                                            Toast.makeText(this@MainActivity, "Already in ${mode.display().title}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onFeature = { id -> handleFeature(id) },
                                )
                            }

                            // The "Normal view" exit must stay reachable for the
                            // whole time immersive mode is on: the drawer cannot be
                            // gesture-opened and the bars are hidden, so this chip
                            // (and Back) are the only exits. It is intentionally
                            // NOT hidden while a video is fullscreen — the bars
                            // stay hidden until the video exits, but the user is
                            // never left without a visible way back to normal.
                            if (immersiveMode) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    color = theme.surface.copy(alpha = 0.94f),
                                    border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.45f)),
                                    shadowElevation = 6.dp
                                ) {
                                    TextButton(
                                        onClick = { immersiveMode = false },
                                        colors = ButtonDefaults.textButtonColors(contentColor = theme.primary)
                                    ) {
                                        Text("Normal view")
                                    }
                                }
                            }

                            // Tab-close UNDO snackbar (Premium UI v2) — sits above
                            // the bottom nav / FAB so it never overlaps them.
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                            )

                            // --- Visual tab switcher (Mises/Chrome-style card grid) ---
                            // Replaces the old PremiumTabsManager: thumbnails,
                            // search, per-card close, + button. The top TabStrip
                            // stays as the quick switcher.
                            BrowserSheetsLibrary()
                            BrowserSheetsPrompts()
                            BrowserSheetsSettings()
                            BrowserSheetsSettingsScreens()
                            BrowserSheetsSiteSettings()
                            BrowserSheetsDialogs()
                            BrowserSheetsMenus()
                            BrowserSheetsOverlays()
                        }
                    }
                }
            }
        }
    }

    /**
     * Extracts an http(s) URL from an incoming ACTION_VIEW intent (e.g. a
     * link tapped in another app when Click is the default browser).
     * Returns null for anything else — only web links are ever opened.
     */
    private fun externalViewUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val url = intent.dataString?.trim().orEmpty()
        return url.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        }
    }

    // onNewIntent is defined once near the top of this class (handles both
    // news-notification deep links and external ACTION_VIEW links).

    /** New-tab URL: custom homepage flag or the premium home (about:blank).
     * A scheme-less entry ("example.com") is treated as https — the flag
     * editors accept free text, so normalize at the read point (Kilo, PR #282). */
    private fun homeUrl(): String {
        val custom = liveFlags.customHomepage.trim()
        return when {
            custom.isEmpty() -> "about:blank"
            custom.contains("://") -> custom
            else -> "https://$custom"
        }
    }

    /**
     * Power-mode desktop host preference: rewrites known mobile hosts to their
     * desktop equivalents so sites remain on the selected desktop host.
     * e.g. m.youtube.com -> www.youtube.com, m.facebook.com -> www.facebook.com
     */
    private fun forceDesktopHost(url: String): String {
        var result = url
        val mobileToDesktop = mapOf(
            "m.youtube.com" to "www.youtube.com",
            "youtu.be" to "www.youtube.com", // shorts links open full site
            "m.facebook.com" to "www.facebook.com",
            "m.twitter.com" to "x.com",
            "mobile.twitter.com" to "x.com",
            "m.instagram.com" to "www.instagram.com",
            "m.reddit.com" to "www.reddit.com",
            "old.reddit.com" to "www.reddit.com",
            "m.wikipedia.org" to "en.wikipedia.org",
            "m.amazon.com" to "www.amazon.com",
            "m.ebay.com" to "www.ebay.com"
        )
        for ((mobile, desktop) in mobileToDesktop) {
            if (result.contains("://$mobile/") || result.contains("://$mobile?") ||
                result.endsWith("://$mobile")
            ) {
                result = result.replace("://$mobile", "://$desktop")
                break
            }
        }
        return result
    }

    private fun formatUrl(input: String, searchEngine: String): String =
        formatBrowserInputUrl(input, searchEngine) { engine, query ->
            ModePersonalization.searchUrl(engine, query, customSearchEnginesCached)
        }

    private fun dismissBrowserKeyboard() {
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
        currentFocus?.clearFocus()
    }

    /**
     * Switching modes selects browser-data profiles. Each profile (Simple /
     * Developer / Power / Advance) owns an isolated WebView data directory, so when the
     * selected mode differs from the engine this process booted with, the mode
     * is persisted and the process restarts into the new engine. Advance
     * additionally owns an isolated app-data profile that starts empty —
     * nothing carries over from the other modes.
     *
     * @return true if a restart was triggered (the process is dying).
     */
    private suspend fun v9SwitchMode(
        mode: BrowserMode,
        webView: android.webkit.WebView?,
        forceDesktop: Boolean,
    ): Boolean {
        if (!V9Engine.needsRestart(mode)) {
            val savedMode = modeManager.modeFlow.first()
            if (shouldPersistNoRestartModeSelection(savedMode, mode)) {
                modeManager.setMode(mode)
            }
            com.click.browser.engine.ClickDiagnosticsLog.record(
                this, com.click.browser.engine.ClickCatLogCode.MODE_CHANGED_WITHOUT_RESTART,
                savedMode, mode
            )
            webView?.let {
                modeManager.applySettings(
                    it, mode, forceDesktop,
                    domStorageEnabled = liveOnDeviceSiteDataEnabled
                )
            }
            android.widget.Toast.makeText(
                this, "${mode.display().title} activated", android.widget.Toast.LENGTH_SHORT
            ).show()
            return false
        }
        val toastMsg = if (mode == BrowserMode.ADVANCED) {
            // Honest copy: a fresh isolated space, not a new engine.
            "Entering Click Advance — fresh isolated space, restarting…"
        } else {
            "Switching browser profile — restarting…"
        }
        android.widget.Toast.makeText(
            this, toastMsg, android.widget.Toast.LENGTH_LONG
        ).show()
        // An intentional profile switch saves this profile's own tabs, so
        // returning to it resumes its isolated session. The mirror is refreshed
        // after composition; only its DataStore write is debounced.
        val sourceMode = V9Engine.bootMode
        com.click.browser.engine.ClickDiagnosticsLog.beginModeSwitch(this, sourceMode, mode)
        modeSwitchInProgress = true
        if (liveFlags.clearOnExit) {
            SessionRestore.clearSession(this, sourceMode)
        } else {
            SessionRestore.saveSessionForModeSwitch(
                this, sourceMode, liveRestoreTabs, liveRestoreActiveIndex
            )
        }
        com.click.browser.engine.ClickDiagnosticsLog.record(
            this, com.click.browser.engine.ClickCatLogCode.MODE_SWITCH_SESSION_SAVED,
            sourceMode, mode
        )
        val restarted = V9Engine.restartForEngineSwitch(
            this, modeManager, mode,
            hackIntro = (mode == BrowserMode.HACK),
            advanceIntro = (mode == BrowserMode.ADVANCED) && liveAdvanceIntroEnabled
        )
        if (!restarted) {
            val selectionRestored = runCatching { modeManager.setMode(sourceMode) }.isSuccess
            runCatching { SessionRestore.clearModeSwitchRestore(this, sourceMode) }
            modeSwitchInProgress = false
            com.click.browser.engine.ClickDiagnosticsLog.record(
                this, com.click.browser.engine.ClickCatLogCode.MODE_SWITCH_ROLLED_BACK,
                sourceMode, mode
            )
            if (!selectionRestored) {
                android.util.Log.e("V9Engine", "Could not restore the saved browser mode after a failed profile restart")
            }
            android.widget.Toast.makeText(
                this,
                if (selectionRestored) {
                    "Couldn't restart. Staying in ${sourceMode.display().title}. Try switching again."
                } else {
                    "Couldn't restart the browser profile. Close and reopen Click before switching modes."
                },
                android.widget.Toast.LENGTH_LONG
            ).show()
            return false
        }
        return true // unreachable — the process is killed above
    }

    private fun requestStoragePermissions() {
        // Granular media permissions (used by the real music player / image gallery).
        // NOTE: MANAGE_EXTERNAL_STORAGE was removed — downloads use DownloadManager
        // and no longer need any file permission.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            // Android 13+: request granular media permissions
            val perms = arrayOf(
                android.Manifest.permission.READ_MEDIA_VIDEO,
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_AUDIO
            )
            val needed = perms.filter {
                androidx.core.content.ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (needed.isNotEmpty()) {
                androidx.core.app.ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
            }
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            // Android 6-12: request READ_EXTERNAL_STORAGE for media access
            val perms = arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
            val needed = perms.filter {
                androidx.core.content.ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (needed.isNotEmpty()) {
                androidx.core.app.ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
            }
        }
    }

    private fun importFromPowerCut() {
        // Permission gate: shared-media reads need a runtime grant. Bail out with
        // guidance if it isn't granted yet (the drawer item also requests it first).
        val videoPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU)
            android.Manifest.permission.READ_MEDIA_VIDEO
        else
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(this, videoPermission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestStoragePermissions()
            Toast.makeText(this, "Grant media access, then tap Import again.", Toast.LENGTH_LONG).show()
            return
        }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        scope.launch {
            try {
                // Scoped-storage-friendly scan: find PowerCut exports via MediaStore.
                // Raw File access to shared-storage dirs is blocked on API 30+ without
                // MANAGE_EXTERNAL_STORAGE (deliberately removed), so query by path.
                val foundUris = mutableListOf<Pair<android.net.Uri, String>>()
                val projection = arrayOf(
                    android.provider.MediaStore.Video.Media._ID,
                    android.provider.MediaStore.Video.Media.DISPLAY_NAME
                )
                // RELATIVE_PATH exists on API 29+; DATA is the legacy column below that.
                val pathColumn = if (android.os.Build.VERSION.SDK_INT >= 29)
                    android.provider.MediaStore.Video.Media.RELATIVE_PATH
                else
                    android.provider.MediaStore.Video.Media.DATA
                try {
                    contentResolver.query(
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        projection,
                        "$pathColumn LIKE ?",
                        arrayOf("%PowerCut%"),
                        null
                    )?.use { c ->
                        val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                        val nameCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                        while (c.moveToNext()) {
                            val id = c.getLong(idCol)
                            val uri = android.content.ContentUris.withAppendedId(
                                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                            )
                            foundUris.add(uri to (c.getString(nameCol) ?: "powercut_$id.mp4"))
                        }
                    }
                } catch (_: Exception) { }
                if (foundUris.isNotEmpty()) {
                    val targetDir = java.io.File(getExternalFilesDir(null), "Movies/ClickBrowser/Imported")
                    targetDir.mkdirs()
                    var imported = 0
                    for ((uri, name) in foundUris) {
                        try {
                            val target = java.io.File(targetDir, name)
                            contentResolver.openInputStream(uri)?.use { input ->
                                target.outputStream().use { output -> input.copyTo(output) }
                            }
                            repository.addDownloadItemFor(
                                liveMode,
                                DownloadItem(
                                    fileName = name,
                                    url = "file://${target.absolutePath}",
                                    path = target.absolutePath,
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                            imported++
                        } catch (_: Exception) {}
                    }
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Imported $imported video(s) from PowerCut Editor!", Toast.LENGTH_LONG).show()
                    }
                } else {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "No PowerCut videos found. Export videos from PowerCut Editor first.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
fun DrawerItem(
    label: String,
    icon: ImageVector,
    color: Color,
    subtitle: String? = null,
    onInfoClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    // Current-mode rows pass true: a check marks the active mode.
    selected: Boolean = false,
    onClick: () -> Unit = {}
) {
    // Press-scale driven by the interaction source, so it always resets
    // when the press ends (the old hand-set flag stayed pressed forever).
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "drawer_item_scale")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled
            ) {
                onClick()
            }
            .shadow(4.dp, shape = RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.12f)), shape = RoundedCornerShape(10.dp)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(color.copy(0.15f), shape = RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, color.copy(0.3f)), shape = RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) color else color.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.55f else 0.3f),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Current mode",
                    tint = color,
                    modifier = Modifier.size(18.dp)
                )
            }
            // Optional trailing info button (used by the Advance mode entry
            // to open the "About Advance Mode" specifications sheet).
            if (onInfoClick != null) {
                IconButton(onClick = onInfoClick) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = "About $label",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Unified top bar — fixed at the very top in every mode (Prince's requirement).
 * Styled per the four current browser-profile designs:
 *   Row 1: [hamburger] "Click" wordmark + SMALL stylish mode pill ..... [settings]
 *   Row 2: [back][forward] [ full-width rounded address/search field ] [refresh][bookmark]
 *   Row 3 (Developer mode only): element inspector + device emulator toggles.
 * The large mode button is gone — the profile shows only as the small pill,
 * like the "SIMPLE MODE" pill in the approved Simple design.
 */
/**
 * Slim animated download strip shown under the toolbar while downloads are
 * active (Click's own engine + streamed response downloads). Pulsing icon +
 * live aggregate progress; tap opens the Downloads screen.
 */
@Composable
fun DownloadActivityIndicator(
    mode: BrowserMode,
    theme: com.click.browser.engine.ModeTheme,
    onOpenDownloads: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { com.click.browser.data.ClickDownloadStore(context) }
    val records by remember(mode) { store.flowFor(mode) }.collectAsState(initial = emptyList())
    val responses by com.click.browser.engine.ActiveResponseDownloads.active.collectAsState()
    // The box reports ACTIVE transfers only (Prince, 14 Nov 2026): a queued
    // or paused download is not "downloading" — its notification and the
    // Downloads screen still carry it.
    val runningRecords = records.filter {
        it.state == com.click.browser.engine.ClickDownloadState.RUNNING
    }
    val activeResponses = responses.filter { !it.paused }
    val transferIds = (runningRecords.map { "engine:${it.id}" } +
        activeResponses.map { "response:${it.id}" }).toSet()

    // Show-for-10-seconds rule (Prince, 14 Nov 2026): the box appears when a
    // new transfer starts, stays for ~10 seconds, then hides itself; the
    // download continues in the background behind its notification. A later
    // new (or resumed) transfer re-shows the box for another 10 seconds.
    // (The 13 Nov ease in/out animation below is unchanged.)
    // Measured speed state lives above the transfer-set effect so that
    // effect can reset it (see below).
    var speedSample by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var measuredSpeedBps by remember { mutableStateOf<Double?>(null) }
    var seenTransferIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showToken by remember { mutableStateOf(0) }
    var boxTimedVisible by remember { mutableStateOf(false) }
    LaunchedEffect(transferIds) {
        val fresh = transferIds - seenTransferIds
        seenTransferIds = transferIds
        if (fresh.isNotEmpty()) showToken++
        // Never carry a speed sample across a change in the transfer set:
        // a stale sample would hand the remaining/next download another
        // transfer's rate and produce a wildly wrong ETA until the next
        // sampling window healed it (Kilo review, PR #218).
        speedSample = null
        measuredSpeedBps = null
    }
    // Keyed ONLY on the show token, so a transfer finishing mid-window can
    // never cancel the pending hide: each fresh start re-arms a full 10s.
    LaunchedEffect(showToken) {
        if (showToken > 0) {
            boxTimedVisible = true
            kotlinx.coroutines.delay(10_000)
            boxTimedVisible = false
        }
    }
    val boxVisible = boxTimedVisible && transferIds.isNotEmpty()

    // One-second ticker while the box is up: drives the elapsed clock and
    // the speed sampling below. Timing is computed from real bytes only.
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(boxVisible) {
        while (boxVisible) {
            nowMillis = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }

    val activeCount = runningRecords.size + activeResponses.size
    val knownTotals = (runningRecords.map { it.bytesDownloaded to it.totalBytes } +
        activeResponses.map { it.downloadedBytes to it.totalBytes }).filter { it.second > 0L }
    val aggregateDownloaded = knownTotals.sumOf { it.first }
    val aggregateTotal = knownTotals.sumOf { it.second }
    val aggregate = if (knownTotals.isNotEmpty() && aggregateTotal > 0L) {
        (aggregateDownloaded.toFloat() / aggregateTotal.toFloat()).coerceIn(0f, 1f)
    } else null
    val animatedAggregate by androidx.compose.animation.core.animateFloatAsState(
        targetValue = aggregate ?: 0f,
        animationSpec = androidx.compose.animation.core.tween(400),
        label = "download-box-progress"
    )
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "download-box-pulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(650),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "download-box-pulse-alpha"
    )

    LaunchedEffect(nowMillis) {
        val sample = speedSample
        if (sample == null) {
            speedSample = aggregateDownloaded to nowMillis
        } else if (nowMillis - sample.second >= 2_000L) {
            com.click.browser.engine.downloadSpeedBps(
                bytesMoved = aggregateDownloaded - sample.first,
                elapsedMillis = nowMillis - sample.second
            )?.let { measuredSpeedBps = it }
            speedSample = aggregateDownloaded to nowMillis
        }
    }

    val primaryRecord = runningRecords.firstOrNull()
    val primaryResponse = activeResponses.firstOrNull()
    val primaryName = primaryRecord?.fileName ?: primaryResponse?.fileName ?: "Download"
    // Legacy engine records can carry createdAt = 0 (the store's optLong
    // default); a zero start would render an absurd elapsed, so drop it.
    val primaryStartedAt = (primaryRecord?.createdAt ?: primaryResponse?.startedAtMillis)
        ?.takeIf { it > 0L }
    // ETA covers the known-size transfers only, so it is shown only when
    // EVERY active transfer has a known total — with a streamed
    // (unknown-size) download in flight, "~N left" would silently ignore
    // it; the card then falls back to elapsed time (Kilo review, PR #218).
    val etaSeconds = com.click.browser.engine.downloadEtaSeconds(
        downloadedBytes = aggregateDownloaded,
        totalBytes = if (activeCount > 0 && knownTotals.size == activeCount) aggregateTotal else -1L,
        speedBps = measuredSpeedBps
    )
    val detailsLine = buildList {
        if (knownTotals.isNotEmpty()) {
            add(
                "${com.click.browser.engine.formatDownloadBytes(aggregateDownloaded)} of " +
                    com.click.browser.engine.formatDownloadBytes(aggregateTotal)
            )
        } else {
            val downloaded = primaryRecord?.bytesDownloaded ?: primaryResponse?.downloadedBytes
            if (downloaded != null) {
                add("${com.click.browser.engine.formatDownloadBytes(downloaded)} downloaded")
            }
        }
        if (etaSeconds != null) {
            add("~${com.click.browser.engine.formatDownloadDuration(etaSeconds)} left")
        } else if (primaryStartedAt != null) {
            // Total size unknown (or speed not measured yet): elapsed only,
            // never an invented ETA.
            val elapsed = com.click.browser.engine.downloadElapsedSeconds(primaryStartedAt, nowMillis)
            add("${com.click.browser.engine.formatDownloadDuration(elapsed)} elapsed")
        }
    }.joinToString(" · ")

    androidx.compose.animation.AnimatedVisibility(
        visible = boxVisible,
        enter = androidx.compose.animation.slideInVertically(
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 320,
                easing = androidx.compose.animation.core.EaseOutCubic
            )
        ) { -it } + androidx.compose.animation.fadeIn(
            animationSpec = androidx.compose.animation.core.tween(320)
        ),
        exit = androidx.compose.animation.slideOutVertically(
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 240,
                easing = androidx.compose.animation.core.EaseInCubic
            )
        ) { -it } + androidx.compose.animation.fadeOut(
            animationSpec = androidx.compose.animation.core.tween(240)
        )
    ) {
        // Prince (14 Nov 2026): the old strip was "bohat patla" — this is a
        // real card now: file name, thick progress bar, percent, and honest
        // timing. Tap still opens the Downloads page (unchanged behaviour).
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable { onOpenDownloads() },
            shape = RoundedCornerShape(16.dp),
            color = theme.surface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp, theme.primary.copy(alpha = 0.20f)
            ),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { alpha = pulseAlpha },
                        tint = theme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        primaryName,
                        color = theme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeCount > 1) {
                        Text(
                            "$activeCount active",
                            color = theme.onSurface.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (aggregate != null) {
                        Text(
                            "${(aggregate * 100).toInt()}%",
                            color = theme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (aggregate != null) {
                    LinearProgressIndicator(
                        progress = { animatedAggregate },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = theme.primary,
                        trackColor = theme.surfaceVariant
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = theme.primary,
                        trackColor = theme.surfaceVariant
                    )
                }
                if (detailsLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        detailsLine,
                        color = theme.onSurface.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTopBar(
    activeMode: BrowserMode,
    theme: ModeTheme,
    currentUrl: String,
    connectionSecurity: ConnectionSecurityInfo = ConnectionSecurityPolicy.unknown(currentUrl),
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    onMenuClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBrowserMenuClick: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefresh: () -> Unit,
    onToggleBookmark: () -> Unit,
    onNavigate: (String) -> Unit,
    elementInspectorEnabled: Boolean,
    onToggleInspector: () -> Unit,
    deviceEmulatorMode: String,
    onToggleEmulator: () -> Unit,
    onShieldClick: () -> Unit = {}
) {
    var textInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    val accent = theme.primary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.topBarBg)
            .padding(top = 4.dp, bottom = 6.dp)
    ) {
        // Row 1: hamburger + wordmark + small mode pill + settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMenuClick, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Menu, contentDescription = "Menu", tint = theme.onTopBar)
            }
            Text(
                text = "Click",
                color = theme.onTopBar,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = theme.modePillText,
                    color = accent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            // Chrome-style browser menu (⋮) — hamburger stays the drawer.
            IconButton(onClick = onBrowserMenuClick, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = "Browser menu", tint = theme.onTopBar)
            }
            IconButton(onClick = onSettingsClick, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = theme.onTopBar)
            }
        }

        // Row 2: nav buttons + full-width rounded address/search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, enabled = canGoBack, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.onTopBar.copy(alpha = if (canGoBack) 1f else 0.3f)
                )
            }
            IconButton(onClick = onForward, enabled = canGoForward, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Forward",
                    tint = theme.onTopBar.copy(alpha = if (canGoForward) 1f else 0.3f)
                )
            }
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(fontSize = 13.sp, color = theme.onSurface),
                singleLine = true,
                placeholder = {
                    Text(
                        "Search or enter address",
                        fontSize = 13.sp,
                        color = theme.onSurface.copy(alpha = 0.45f)
                    )
                },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent.copy(alpha = 0.7f),
                    unfocusedBorderColor = accent.copy(alpha = 0.35f),
                    focusedContainerColor = theme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedContainerColor = theme.surfaceVariant.copy(alpha = 0.5f),
                    cursorColor = accent
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onNavigate(textInput) }),
                leadingIcon = {
                    // The indicator reflects matching engine evidence, never HTTPS text alone.
                    val securityStatus = ConnectionSecurityPolicy
                        .forPage(currentUrl, connectionSecurity).status
                    val shieldTint = when (securityStatus) {
                        ConnectionSecurityStatus.SECURE_HTTPS -> Color(0xFF22C55E)
                        ConnectionSecurityStatus.SECURE_WITH_MIXED_CONTENT,
                        ConnectionSecurityStatus.UNENCRYPTED_HTTP -> Color(0xFFF59E0B)
                        ConnectionSecurityStatus.CERTIFICATE_WARNING -> MaterialTheme.colorScheme.error
                        ConnectionSecurityStatus.CHECKING,
                        ConnectionSecurityStatus.UNKNOWN -> theme.onSurface.copy(alpha = 0.5f)
                    }
                    androidx.compose.material3.IconButton(
                        onClick = onShieldClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = "${ConnectionSecurityPolicy.title(securityStatus)} — tap for site settings",
                            tint = shieldTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
            IconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = theme.onTopBar)
            }
            IconButton(onClick = onToggleBookmark, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Bookmark",
                    tint = if (isBookmarked) Color(0xFFFBBF24) else theme.onTopBar
                )
            }
        }

        // Row 3: developer tools (Developer mode only)
        if (activeMode == BrowserMode.DEVELOPER) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onToggleInspector) {
                    Text(
                        if (elementInspectorEnabled) "Inspect ON" else "Inspect OFF",
                        fontSize = 10.sp,
                        color = if (elementInspectorEnabled) Color.Magenta else theme.onTopBar.copy(alpha = 0.7f)
                    )
                }
                TextButton(onClick = onToggleEmulator) {
                    Text(
                        "Emulator: $deviceEmulatorMode",
                        fontSize = 10.sp,
                        color = theme.onTopBar.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PremiumHomeScreen(
    activeMode: BrowserMode,
    theme: ModeTheme,
    wallpaperUri: String?,
    @Suppress("UNUSED_PARAMETER") isIncognito: Boolean,
    onNavigate: (String) -> Unit,
    onSettingsClick: () -> Unit,
    onBookmarksClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onModeChange: (BrowserMode) -> Unit,
    tabs: List<TabItem>,
    onSelectTab: (Int) -> Unit,
    // Dialog callback clicks
    onMusicClick: () -> Unit,
    onVideoClick: () -> Unit,
    onPdfClick: () -> Unit,
    onImagesClick: () -> Unit,
    // Power mode layout control
    forceDesktopMode: Boolean,
    onToggleForceDesktop: () -> Unit,
    // Settings controllers
    adBlockerEnabled: Boolean,
    onToggleAdBlocker: (Boolean) -> Unit,
    forceNightMode: Boolean,
    onToggleNightMode: (Boolean) -> Unit,
    httpsMode: String,
    onHttpsModeChange: (String) -> Unit,
    jsEnabled: Boolean,
    onToggleJs: (Boolean) -> Unit,
    dataSaver: Boolean,
    onToggleDataSaver: (Boolean) -> Unit
) {
    // Settings module expandable state
    var settingsExpanded by remember { mutableStateOf(false) }

    // Custom wallpaper (decoded off the main thread). When set, it replaces
    // the theme background with a dimmed photo.
    val context = LocalContext.current
    var wallpaperBitmap by remember(wallpaperUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(wallpaperUri) {
        wallpaperBitmap = withContext(Dispatchers.IO) {
            try {
                wallpaperUri?.let { uriStr ->
                    context.contentResolver.openInputStream(android.net.Uri.parse(uriStr))?.use { input ->
                        android.graphics.BitmapFactory.decodeStream(input)
                    }
                }
            } catch (_: Exception) { null }
        }
    }

    // Premium Social Shortcuts without text (Google, YouTube, Facebook, Instagram, WhatsApp, TikTok, Telegram, Discord, GitHub, Reddit, Pinterest, Netflix, Spotify, Amazon)
    val socialShortcuts = listOf(
        SocialIconInfo("Google", "https://google.com", Color(0xFF4285F4)),
        SocialIconInfo("YouTube", "https://youtube.com", Color(0xFFFF0000)),
        SocialIconInfo("Facebook", "https://facebook.com", Color(0xFF1877F2)),
        SocialIconInfo("Instagram", "https://instagram.com", Color(0xFFE4405F)),
        SocialIconInfo("WhatsApp", "https://whatsapp.com", Color(0xFF25D366)),
        SocialIconInfo("TikTok", "https://tiktok.com", Color.White),
        SocialIconInfo("Telegram", "https://telegram.org", Color(0xFF0088CC)),
        SocialIconInfo("Discord", "https://discord.com", Color(0xFF5865F2)),
        SocialIconInfo("GitHub", "https://github.com", Color.White),
        SocialIconInfo("Reddit", "https://reddit.com", Color(0xFFFF4500)),
        SocialIconInfo("Pinterest", "https://pinterest.com", Color(0xFFBD081C)),
        SocialIconInfo("Netflix", "https://netflix.com", Color(0xFFE50914)),
        SocialIconInfo("Spotify", "https://spotify.com", Color(0xFF1DB954)),
        SocialIconInfo("Amazon", "https://amazon.com", Color(0xFFFF9900))
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Background: custom wallpaper (dimmed) or the per-mode theme color.
        val wallpaper = wallpaperBitmap
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background.copy(alpha = 0.55f))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Animated Hero Card with AI powered greeting
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(12.dp, shape = RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, Brush.horizontalGradient(listOf(theme.primary, theme.secondary))), shape = RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = theme.surface.copy(alpha = 0.85f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AI greeting",
                            color = theme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Brush.linearGradient(listOf(theme.primary, theme.secondary)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Welcome to the Click Browser ecosystem. Select high performance modes or surf secure.",
                        color = theme.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 2-Column Premium Widget Grid: Music, Video, Download, Image, PDF, Browser (wide)
            Text(
                text = "Premium Widget Grid",
                color = theme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )

            // Since grid scroll is nested inside Column verticalScroll, we can build custom layout flow or Row layouts
            // Let's lay them out in clean modular Rows.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Widget 1: Music player (real on-device audio library)
                WidgetCard(
                    theme = theme,
                    title = "MUSIC PLAYER",
                    value = "Device Music",
                    sub = "Play your audio",
                    icon = Icons.Default.MusicNote,
                    color = Color(0xFFFF5A9E),
                    modifier = Modifier.weight(1f),
                    onClick = onMusicClick
                )
                // Widget 2: Video
                WidgetCard(
                    theme = theme,
                    title = "VIDEO PLAYER",
                    value = "Click Cinema",
                    sub = "Play video files",
                    icon = Icons.Default.PlayCircle,
                    color = Color(0xFF3EE7B0),
                    modifier = Modifier.weight(1f),
                    onClick = onVideoClick
                )
                // Widget 3: Downloads
                WidgetCard(
                    theme = theme,
                    title = "DOWNLOADS",
                    value = "Manage files",
                    sub = "High-speed",
                    icon = Icons.Default.CloudDownload,
                    color = Color(0xFFFFA726),
                    modifier = Modifier.weight(1f),
                    onClick = onDownloadsClick
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Widget 5: Images
                WidgetCard(
                    theme = theme,
                    title = "GALLERY",
                    value = "Image Gallery",
                    sub = "4D preview",
                    icon = Icons.Default.Image,
                    color = Color(0xFFEC4899),
                    modifier = Modifier.weight(1f),
                    onClick = onImagesClick
                )
                // Widget 6: PDF
                WidgetCard(
                    theme = theme,
                    title = "PDF READER",
                    value = "Document PDF",
                    sub = "Scroll & Zoom",
                    icon = Icons.Default.PictureAsPdf,
                    color = Color(0xFFEF5350),
                    modifier = Modifier.weight(1f),
                    onClick = onPdfClick
                )
            }

            // Widget 7: Wide Browser Widget
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clickable { onNavigate("https://google.com") }
                    .shadow(4.dp, shape = RoundedCornerShape(16.dp))
                    .border(1.dp, theme.onBackground.copy(0.1f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = theme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("BROWSER WIDGET", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text("Explore Web Ecosystem", color = theme.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Adblock active", color = theme.onSurface.copy(alpha = 0.7f), fontSize = 11.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Brush.linearGradient(listOf(Color(0xFF7A8BFF), Color(0xFF4FC3FF))), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = Color.White)
                    }
                }
            }

            // Recent Tabs Section (real open tabs)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Recent Tabs",
                    color = theme.onBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                tabs.forEachIndexed { index, tab ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clickable { onSelectTab(index) }
                            .shadow(4.dp, shape = RoundedCornerShape(12.dp)),
                        colors = CardDefaults.cardColors(containerColor = Color(0x11FFFFFF))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    tab.title.ifBlank { "New Tab" },
                                    color = theme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1
                                )
                                Text(
                                    tab.url.take(48),
                                    color = Color.Gray, fontSize = 10.sp, maxLines = 1
                                )
                            }
                            if (tab.isIncognito) {
                                Text("Private", color = Color(0xFFFF9800), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Pinned Websites Section with premium icons only (NO TEXT)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pinned Websites",
                    color = theme.onBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )

                // Horizontal scroll or grid of icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    socialShortcuts.take(7).forEach { item ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(item.color.copy(0.15f))
                                .border(1.dp, item.color.copy(0.3f), RoundedCornerShape(8.dp))
                                .clickable { onNavigate(item.url) },
                            contentAlignment = Alignment.Center
                        ) {
                            val vectorIcon = when (item.label) {
                                "Google" -> Icons.Default.Search
                                "YouTube" -> Icons.Default.PlayArrow
                                "Facebook" -> Icons.Default.Facebook
                                "Instagram" -> Icons.Default.CameraAlt
                                "WhatsApp" -> Icons.Default.Phone
                                "TikTok" -> Icons.Default.MusicNote
                                else -> Icons.Default.Send
                            }
                            Icon(vectorIcon, contentDescription = null, tint = item.color, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // App info card (real installed APK size)
            val context = LocalContext.current
            val apkSizeMb = remember {
                try {
                    val src = context.packageManager.getApplicationInfo(context.packageName, 0).sourceDir
                    java.io.File(src).length() / (1024 * 1024)
                } catch (_: Exception) { -1L }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, shape = RoundedCornerShape(16.dp))
                    .border(1.dp, theme.onBackground.copy(0.1f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = theme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("App Info", fontWeight = FontWeight.Bold, color = theme.onBackground, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (apkSizeMb >= 0) "Installed APK: ~$apkSizeMb MB (${BuildConfig.BUILD_TYPE} build)"
                        else "Click Browser (${BuildConfig.BUILD_TYPE} build)",
                        color = Color.Green, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = onSettingsClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                        Text("Open Settings", fontSize = 11.sp)
                    }
                }
            }

            // Consolidated Settings Module Card (Display, Extensions, Security, Permissions, Advanced, Team Info - expandable)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, shape = RoundedCornerShape(16.dp))
                    .border(1.dp, theme.onBackground.copy(0.1f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = theme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { settingsExpanded = !settingsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Consolidated Settings Module", fontWeight = FontWeight.Bold, color = theme.onBackground, fontSize = 13.sp)
                        Icon(
                            imageVector = if (settingsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = theme.onBackground
                        )
                    }

                    AnimatedVisibility(visible = settingsExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            // adblock
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("🧩 Adblocker Extension Active", color = theme.onBackground, fontSize = 11.sp)
                                Switch(checked = adBlockerEnabled, onCheckedChange = onToggleAdBlocker, modifier = Modifier.scale(0.8f))
                            }
                            // HTTPS mode (tap to cycle Off -> Standard -> Strict)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        onHttpsModeChange(
                                            when (httpsMode) {
                                                "standard" -> "strict"
                                                "strict" -> "off"
                                                else -> "standard"
                                            }
                                        )
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🔒 HTTPS Mode", color = theme.onBackground, fontSize = 11.sp)
                                Text(
                                    httpsMode.replaceFirstChar { it.uppercase() },
                                    color = theme.onBackground, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            // JS
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("⚡ JavaScript Execution Support", color = theme.onBackground, fontSize = 11.sp)
                                Switch(checked = jsEnabled, onCheckedChange = onToggleJs, modifier = Modifier.scale(0.8f))
                            }
                            // data saver
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("📦 Data Saver Mode", color = theme.onBackground, fontSize = 11.sp)
                                Switch(checked = dataSaver, onCheckedChange = onToggleDataSaver, modifier = Modifier.scale(0.8f))
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = theme.onBackground.copy(0.1f))

                            // About credits
                            Text("Team: Team PK AI", fontWeight = FontWeight.Bold, color = Color.Cyan, fontSize = 11.sp)
                            Text("UI Design Built By: Prince Laghari", fontWeight = FontWeight.ExtraBold, color = Color.Green, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Consolidated System & Download Module with Row of website shortcut icons and Minimized Ad Zone banner
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, shape = RoundedCornerShape(16.dp))
                    .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = theme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Consolidated System & Download Module", fontWeight = FontWeight.Bold, color = theme.onBackground, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))

                    // Shortcut list layout flow row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        socialShortcuts.take(7).forEach { item ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(item.color.copy(0.15f))
                                    .border(1.dp, item.color.copy(0.3f), RoundedCornerShape(8.dp))
                                    .clickable { onNavigate(item.url) },
                                contentAlignment = Alignment.Center
                            ) {
                                val vectorIcon = when (item.label) {
                                    "Google" -> Icons.Default.Search
                                    "YouTube" -> Icons.Default.PlayArrow
                                    "Facebook" -> Icons.Default.Facebook
                                    "Instagram" -> Icons.Default.CameraAlt
                                    "WhatsApp" -> Icons.Default.Phone
                                    "TikTok" -> Icons.Default.MusicNote
                                    else -> Icons.Default.Send
                                }
                                Icon(vectorIcon, contentDescription = null, tint = item.color, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(64.dp))
        }
    }
}

@Composable
fun WidgetCard(
    title: String,
    value: String,
    sub: String,
    icon: ImageVector,
    color: Color,
    theme: ModeTheme,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Card(
        modifier = modifier
            .height(130.dp)
            .clickable { onClick() }
            .shadow(4.dp, shape = RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = theme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(color.copy(0.2f), shape = RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Column {
                Text(title, color = theme.onSurface.copy(alpha = 0.6f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(value, color = theme.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = theme.onSurface.copy(alpha = 0.7f), fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun TabNavigationItem(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = Color.LightGray

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isActive) activeColor else inactiveColor,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (isActive) activeColor else inactiveColor,
            fontWeight = FontWeight.Bold
        )
    }
}

data class SocialIconInfo(
    val label: String,
    val url: String,
    val color: Color
)

data class ShortcutWidgetInfo(
    val label: String,
    val url: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
fun DrawerCategoryHeader(title: String) {
    Column(modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.08f))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title.uppercase(),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}
