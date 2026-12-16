package com.click.browser.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ripple
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import com.click.browser.BuildConfig
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.click.browser.data.Bookmark
import com.click.browser.data.HistoryItem
import com.click.browser.data.BrowserRepository
import com.click.browser.data.ClickDownloadStore
import com.click.browser.engine.AppSettings
import com.click.browser.engine.BrowserMode
import com.click.browser.engine.ClickDiagnosticsLog
import com.click.browser.engine.ClickDownloadRecord
import com.click.browser.engine.ClickDownloadState
import com.click.browser.engine.ModeAddressBarStyle
import com.click.browser.engine.ClosedTab
import com.click.browser.engine.dataStore
import com.click.browser.engine.ConnectionSecurityInfo
import com.click.browser.engine.ConnectionSecurityPolicy
import com.click.browser.engine.ConnectionSecurityStatus
import com.click.browser.engine.SearchEngineBrands
import com.click.browser.engine.SearchSuggestion
import com.click.browser.engine.SearchSuggestions
import com.click.browser.engine.ModePersonalization
import com.click.browser.engine.QuickSiteDef
import kotlinx.coroutines.launch
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.NewsArticle
import com.click.browser.engine.NewsCategory
import com.click.browser.engine.NewsFeed
import com.click.browser.engine.NewsImageCache
import com.click.browser.engine.NewsResult
import com.click.browser.engine.NewsStatus
import java.util.Calendar

/**
 * Dashboard sections, composed per mode. Since the 2026-11-12 redesign each
 * mode has its OWN dashboard (Prince's approved mockups), not one shared list
 * with a card swapped in the middle:
 * - Simple: shield, weather, speed dial, continue — nothing else.
 * - Advance: the warm premium stack with weather and the news feed promoted
 *   above Continue browsing.
 * - Power: desktop widgets — compact news, weather, live downloads, recently
 *   closed, speed dial.
 * - Developer: a dark control panel — status strip, quick tools, recent
 *   errors, shield.
 */
internal enum class HomeContentSection {
    DEVELOPER_STATUS,
    PRIVACY_STATUS,
    QUICK_SITES,
    NEWS_WIDGET,
    WEATHER,
    DOWNLOADS,
    CONTINUE_BROWSING,
    MODE_FOCUS,
    TODAY_UPDATE,
    QUICK_ACTIONS,
    DEVELOPER_TOOLS,
    RECENT_ERRORS,
    OPTIONAL_NEWS_FEED
}

/**
 * Returns the dashboard sections rendered for [activeMode] in display order.
 *
 * SIMPLE + ADVANCED were recomposed on 2026-11-28 for Prince's
 * professional-browser round: a UC-style homepage — the search bar (header)
 * leads, then the speed-dial sites grid, Continue browsing, and the news
 * feed as the main scroll content. The shield card, weather, mode-focus,
 * quick-actions and today-update cards left the consumer homepages (the
 * features themselves live on in the drawer, menus and Settings — nothing
 * was removed from the app). DEVELOPER and HACK (Power) keep their
 * tool-focused dashboards.
 */
internal fun homeContentSections(activeMode: BrowserMode): List<HomeContentSection> =
    when (activeMode) {
        BrowserMode.SIMPLE -> listOf(
            HomeContentSection.QUICK_SITES,
            HomeContentSection.CONTINUE_BROWSING,
            HomeContentSection.OPTIONAL_NEWS_FEED
        )
        BrowserMode.ADVANCED -> listOf(
            HomeContentSection.QUICK_SITES,
            HomeContentSection.CONTINUE_BROWSING,
            HomeContentSection.OPTIONAL_NEWS_FEED
        )
        BrowserMode.HACK -> listOf(
            HomeContentSection.NEWS_WIDGET,
            HomeContentSection.WEATHER,
            HomeContentSection.DOWNLOADS,
            HomeContentSection.CONTINUE_BROWSING,
            HomeContentSection.QUICK_SITES
        )
        BrowserMode.DEVELOPER -> listOf(
            HomeContentSection.DEVELOPER_STATUS,
            HomeContentSection.DEVELOPER_TOOLS,
            HomeContentSection.RECENT_ERRORS,
            HomeContentSection.PRIVACY_STATUS
        )
    }

/**
 * Premium home screen — "Click — AI Privacy Browser" identity (Phase 1).
 *
 * Aligned with Prince's approved browser reference:
 *  time-aware greeting and live privacy status · pill search bar
 *  (active search-provider mark, mic) · real quick-site tiles · category pill tabs ·
 *  news cards (hero + list) · 2×2 quick actions.
 *
 * All profiles share Click's warm cream interface while retaining their own
 * browsing data and feature sets.
 */
@Composable
fun ClickHomeScreen(
    theme: ModeTheme,
    activeMode: BrowserMode,
    searchEngine: String,
    adBlockStatusLabel: String,
    adBlockStatusActive: Boolean,
    homeNewsFeedEnabled: Boolean,
    onHomeNewsFeedEnabledChange: (Boolean) -> Unit,
    wallpaperUri: String? = null,
    profileName: String = "",
    profilePhotoUri: String? = null,
    shieldActive: Boolean = false,
    onNavigate: (String) -> Unit,
    onOpenAiChat: () -> Unit,
    onTranslate: () -> Unit,
    onReaderMode: () -> Unit,
    onProfileClick: () -> Unit,
    recentlyClosedTabs: List<ClosedTab> = emptyList(),
    onReopenRecentTab: (ClosedTab) -> Unit = {},
    historyItems: List<HistoryItem> = emptyList(),
    bookmarks: List<Bookmark> = emptyList(),
    onV9ShieldClick: () -> Unit = {},
    onShieldToggle: () -> Unit = {},
    onGamesClick: () -> Unit = {},
    tabCount: Int = 0,
    onOpenDownloads: () -> Unit = {},
    onOpenDevToolsTab: (Int) -> Unit = {},
    onOpenCookieManager: () -> Unit = {},
    onOpenPrivacyGuards: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onSearchEngineClick: () -> Unit = {},
    onQrScanClick: () -> Unit = {},
    remoteSuggestionsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val cardBg = theme.surface
    val cardBorder = theme.onSurface.copy(alpha = 0.08f)

    // Custom wallpaper (decoded off the main thread). When set, it replaces
    // the theme background with a dimmed photo so content stays readable
    // in all four profiles.
    val context = LocalContext.current
    // Live WebRTC guard state for the Developer status strip — the same
    // DataStore key WebRtcGuard syncs from, so the strip never guesses.
    var webrtcBlocked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            context.dataStore.data.collect { prefs ->
                webrtcBlocked = prefs[AppSettings.WEBRTC_BLOCKED] ?: false
            }
        } catch (_: Exception) { }
    }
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

    Box(modifier = modifier.fillMaxSize()) {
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
                    .background(theme.background.copy(alpha = 0.84f))
            )
        } else {
            // No custom wallpaper: Click's own ambient gradient (Prince,
            // 15 Nov 2026 — full-page, very light, slowly drifting like
            // Gemini's). A user wallpaper above still wins untouched.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .ambientGradientBackground(theme)
            )
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            // The home bottom bar overlays this viewport; keep the final cards
            // in the scrollable content area above its tap targets.
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Per-mode dashboard headers (Prince's approved mockups, 2026-11-12):
        // Simple and Advance lead with the search/address bar, then the
        // greeting row. Power leads with the bar plus its bookmarks bar
        // (dashboard body content — the top of the screen itself carries
        // only the thin address-bar strip, per Prince's top-bar rule).
        // Developer leads with the squared bar alone — the status strip is
        // its first dashboard section, and there is no greeting row.
        when (activeMode) {
            BrowserMode.SIMPLE, BrowserMode.ADVANCED -> {
                SmartSearchBar(
                    theme = theme,
                    activeMode = activeMode,
                    searchEngine = searchEngine,
                    onNavigate = onNavigate,
                    onSearchEngineClick = onSearchEngineClick,
                    onQrScanClick = onQrScanClick,
                    historyItems = historyItems,
                    bookmarks = bookmarks,
                    remoteSuggestionsEnabled = remoteSuggestionsEnabled
                )
                HomeTopRow(
                    theme = theme,
                    activeMode = activeMode,
                    adBlockStatusLabel = adBlockStatusLabel,
                    adBlockStatusActive = adBlockStatusActive,
                    neon = false,
                    profileName = profileName,
                    profilePhotoUri = profilePhotoUri,
                    onProfileClick = onProfileClick
                )
            }
            BrowserMode.HACK -> {
                SmartSearchBar(
                    theme = theme,
                    activeMode = activeMode,
                    searchEngine = searchEngine,
                    onNavigate = onNavigate,
                    onSearchEngineClick = onSearchEngineClick,
                    onQrScanClick = onQrScanClick,
                    historyItems = historyItems,
                    bookmarks = bookmarks,
                    remoteSuggestionsEnabled = remoteSuggestionsEnabled
                )
                // No greeting row in Power (Prince's top-bar rule), but the
                // profile icon belongs on every mode's homepage (1.9.3).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ProfileAvatar(
                        theme = theme,
                        profileName = profileName,
                        profilePhotoUri = profilePhotoUri,
                        neon = false,
                        onProfileClick = onProfileClick
                    )
                }
                BookmarksBar(theme = theme, onNavigate = onNavigate)
            }
            BrowserMode.DEVELOPER -> {
                SmartSearchBar(
                    theme = theme,
                    activeMode = activeMode,
                    searchEngine = searchEngine,
                    onNavigate = onNavigate,
                    onSearchEngineClick = onSearchEngineClick,
                    onQrScanClick = onQrScanClick,
                    historyItems = historyItems,
                    bookmarks = bookmarks,
                    remoteSuggestionsEnabled = remoteSuggestionsEnabled
                )
                // Developer has no greeting row either; same profile row.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ProfileAvatar(
                        theme = theme,
                        profileName = profileName,
                        profilePhotoUri = profilePhotoUri,
                        neon = false,
                        onProfileClick = onProfileClick
                    )
                }
            }
        }

        for (section in homeContentSections(activeMode)) {
            when (section) {
                HomeContentSection.DEVELOPER_STATUS -> DeveloperStatusStrip(
                    theme = theme,
                    tabCount = tabCount,
                    webrtcBlocked = webrtcBlocked
                )
                HomeContentSection.PRIVACY_STATUS -> V9ShieldCard(
                    theme = theme,
                    active = shieldActive,
                    neon = false,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onClick = onV9ShieldClick,
                    onToggle = onShieldToggle
                )
                HomeContentSection.QUICK_SITES -> QuickSitesGrid(
                    mode = activeMode,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onSurface = theme.onSurface,
                    onNavigate = onNavigate
                )
                HomeContentSection.NEWS_WIDGET -> PowerNewsWidget(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onNavigate = onNavigate
                )
                HomeContentSection.WEATHER -> WeatherCard(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder
                )
                HomeContentSection.DOWNLOADS -> PowerDownloadsWidget(
                    theme = theme,
                    activeMode = activeMode,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onOpenDownloads = onOpenDownloads
                )
                HomeContentSection.CONTINUE_BROWSING -> ContinueBrowsingSection(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    recentlyClosedTabs = recentlyClosedTabs.take(3),
                    onReopen = onReopenRecentTab
                )
                HomeContentSection.MODE_FOCUS -> if (activeMode == BrowserMode.ADVANCED) {
                    ModeFocusCard(
                        theme = theme,
                        marker = "R",
                        eyebrow = "RESEARCH DESK",
                        headline = "Latest AI/ML papers",
                        detail = "The optional feed below includes recent arXiv research updates.",
                        actionLabel = "Browse recent papers",
                        onClick = { onNavigate("https://arxiv.org/list/cs.AI/recent") }
                    )
                } else {
                    Unit
                }
                HomeContentSection.TODAY_UPDATE -> TodayUpdateCard(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onGamesClick = onGamesClick
                )
                HomeContentSection.QUICK_ACTIONS -> QuickActionsGrid(
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onSurface = theme.onSurface,
                    onOpenAiChat = onOpenAiChat,
                    onTranslate = onTranslate,
                    onReaderMode = onReaderMode
                )
                HomeContentSection.DEVELOPER_TOOLS -> QuickToolsGrid(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onOpenDevToolsTab = onOpenDevToolsTab,
                    onOpenCookieManager = onOpenCookieManager,
                    onOpenPrivacyGuards = onOpenPrivacyGuards,
                    onOpenDiagnostics = onOpenDiagnostics
                )
                HomeContentSection.RECENT_ERRORS -> RecentErrorsCard(
                    theme = theme,
                    cardBg = cardBg,
                    cardBorder = cardBorder
                )
                HomeContentSection.OPTIONAL_NEWS_FEED -> if (homeNewsFeedEnabled) {
                    NewsSection(
                        theme = theme,
                        activeMode = activeMode,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        neon = false,
                        onNavigate = onNavigate,
                        onDismiss = { onHomeNewsFeedEnabledChange(false) }
                    )
                } else {
                    HomeNewsFeedOptInCard(
                        theme = theme,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onEnable = { onHomeNewsFeedEnabledChange(true) }
                    )
                }
            }
        }

        // Bottom-nav clearance comes from the Column's bottom = 96.dp
        // padding above (a second 96.dp spacer here doubled it).
    }
    } // Box: wallpaper background + content
}

/** V9 Shield: DNS-only status card. Its existing toggle behavior is unchanged. */
@Composable
private fun V9ShieldCard(
    theme: ModeTheme,
    active: Boolean,
    neon: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onClick: () -> Unit,
    onToggle: () -> Unit = {}
) {
    val accent = if (active) Color(0xFF22C55E) else theme.primary
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            if (active) Color(0xFF22C55E).copy(alpha = 0.6f) else cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent,
                                if (neon) Color(0xFF22D3EE) else theme.primary.copy(alpha = 0.6f)
                            )
                        ),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("🛡️", fontSize = 26.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "V9 Shield",
                    color = theme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
                Text(
                    if (active) "DNS-only protection on · not a VPN"
                    else "DNS-only protection off · not a VPN",
                    color = if (active) Color(0xFF22C55E) else theme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }
            // The pill toggles DNS protection; the card body opens its settings.
            Box(
                modifier = Modifier
                    .background(
                        if (active) Color(0xFF22C55E) else theme.onSurface.copy(alpha = 0.15f),
                        RoundedCornerShape(50)
                    )
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    if (active) "ON" else "OFF",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

/** Greeting, live ad-block status, and a profile shortcut. */
@Composable
private fun HomeTopRow(
    theme: ModeTheme,
    activeMode: BrowserMode,
    adBlockStatusLabel: String,
    adBlockStatusActive: Boolean,
    neon: Boolean,
    profileName: String = "",
    profilePhotoUri: String? = null,
    onProfileClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                homeGreeting(),
                color = theme.onBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 26.sp
            )
            Text(
                when (activeMode) {
                    BrowserMode.SIMPLE -> "Everyday browsing, kept straightforward."
                    BrowserMode.DEVELOPER -> "Inspect pages and build with developer tools."
                    BrowserMode.HACK -> "Wide pages and focused workflows."
                    BrowserMode.ADVANCED -> "Everyday browsing, kept premium."
                },
                color = theme.onSurface.copy(alpha = 0.72f),
                fontSize = 13.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (adBlockStatusActive) Color(0xFF16A34A) else theme.onSurface.copy(alpha = 0.45f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    adBlockStatusLabel,
                    color = theme.onSurface.copy(alpha = 0.62f),
                    fontSize = 10.sp
                )
            }
        }

        // Profile remains one tap away, in the same position as the approved design.
        ProfileAvatar(
            theme = theme,
            profileName = profileName,
            profilePhotoUri = profilePhotoUri,
            neon = neon,
            onProfileClick = onProfileClick
        )
    }
}

/**
 * The homepage profile icon (all four modes): the user's local profile
 * photo when one is set, else the first letter of their profile name on
 * the mode gradient, else the generic person icon. Local profile only —
 * Click has no account system (Prince's choice, 1.9.3).
 */
@Composable
internal fun ProfileAvatar(
    theme: ModeTheme,
    profileName: String,
    profilePhotoUri: String?,
    neon: Boolean,
    onProfileClick: () -> Unit
) {
    val context = LocalContext.current
    var photoBitmap by remember(profilePhotoUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(profilePhotoUri) {
        photoBitmap = withContext(Dispatchers.IO) {
            profilePhotoUri?.let { decodeProfileAvatarBitmap(context, it) }
        }
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(listOf(theme.primary.copy(alpha = 0.5f), theme.secondary.copy(alpha = 0.5f)))
            )
            .border(1.5.dp, if (neon) theme.glow else theme.primary.copy(alpha = 0.4f), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onProfileClick() },
        contentAlignment = Alignment.Center
    ) {
        val photo = photoBitmap
        val initial = profileName.trim().firstOrNull()?.uppercaseChar()
        when {
            photo != null -> Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = "Profile",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            initial != null -> Text(
                initial.toString(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            else -> Icon(
                Icons.Default.Person,
                contentDescription = "Profile",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Decodes a square, avatar-sized bitmap from a content URI. Call on IO. */
internal fun decodeProfileAvatarBitmap(context: android.content.Context, uriString: String): Bitmap? {
    return try {
        val uri = android.net.Uri.parse(uriString)
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            android.graphics.BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val target = 256
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) {
            sample *= 2
        }
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            android.graphics.BitmapFactory.decodeStream(input, null, options)
        } ?: return null
        val side = minOf(decoded.width, decoded.height)
        val cropped = android.graphics.Bitmap.createBitmap(
            decoded,
            (decoded.width - side) / 2,
            (decoded.height - side) / 2,
            side,
            side
        )
        if (side > target) {
            android.graphics.Bitmap.createScaledBitmap(cropped, target, target, true)
        } else {
            cropped
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun ModeFocusCard(
    theme: ModeTheme,
    marker: String,
    eyebrow: String,
    headline: String,
    detail: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.modeAccent.copy(alpha = 0.32f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(theme.modeAccent, theme.primary))),
                contentAlignment = Alignment.Center
            ) {
                Text(marker, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(eyebrow, color = theme.modeAccent, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                Text(headline, color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(detail, color = theme.onSurface.copy(alpha = 0.68f), fontSize = 11.sp)
                Text(actionLabel, color = theme.modeAccent, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            }
        }
    }
}

/**
 * Live suggestion state for one search/address field: instant local history
 * matches first, then the selected engine's remote phrases after a short
 * debounce. Empty while the field is not actively being edited.
 */
@Composable
private fun rememberSearchSuggestions(
    query: String,
    active: Boolean,
    searchEngine: String,
    historyItems: List<HistoryItem>,
    remoteEnabled: Boolean = true,
    bookmarks: List<Bookmark> = emptyList()
): List<SearchSuggestion> {
    var suggestions by remember { mutableStateOf<List<SearchSuggestion>>(emptyList()) }
    LaunchedEffect(query, active, searchEngine, historyItems, bookmarks, remoteEnabled) {
        if (!active || query.trim().length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val local = SearchSuggestions.localMatches(query, historyItems, bookmarks)
        suggestions = local
        if (!remoteEnabled) return@LaunchedEffect
        delay(250)
        val remote = SearchSuggestions.fetchRemote(searchEngine, query)
        suggestions = SearchSuggestions.merge(local, remote, query)
    }
    return suggestions
}

@Composable
private fun SearchSuggestionList(
    theme: ModeTheme,
    suggestions: List<SearchSuggestion>,
    onPick: (SearchSuggestion) -> Unit
) {
    if (suggestions.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = theme.surface,
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.onSurface.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            suggestions.forEach { suggestion ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(suggestion) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = when {
                            suggestion.fromBookmark -> Icons.Default.Bookmark
                            suggestion.fromHistory -> Icons.Default.History
                            else -> Icons.Default.Search
                        },
                        contentDescription = null,
                        tint = theme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            suggestion.text,
                            color = theme.onSurface,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (suggestion.url != null) {
                            Text(
                                suggestion.url,
                                color = theme.onSurface.copy(alpha = 0.5f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Pill search bar: selected search-provider mark · hint · mic · QR scan.
 * The QR button is real since 1.8.9 C6 (CameraX + ML Kit barcode stack) —
 * it was previously removed as a dead "coming soon" control. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartSearchBar(
    theme: ModeTheme,
    activeMode: BrowserMode,
    searchEngine: String,
    onNavigate: (String) -> Unit,
    onSearchEngineClick: () -> Unit = {},
    onQrScanClick: () -> Unit = {},
    historyItems: List<HistoryItem> = emptyList(),
    bookmarks: List<Bookmark> = emptyList(),
    remoteSuggestionsEnabled: Boolean = true
) {
    var query by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val submit = {
        if (query.isNotBlank()) {
            val submittedQuery = query.trim()
            query = ""
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            onNavigate(submittedQuery)
        }
    }
    var fieldFocused by remember { mutableStateOf(false) }
    val suggestions = rememberSearchSuggestions(query, fieldFocused, searchEngine, historyItems, remoteSuggestionsEnabled, bookmarks)
    val pickSuggestion: (SearchSuggestion) -> Unit = { suggestion ->
        query = ""
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onNavigate(suggestion.url ?: suggestion.text)
    }
    // The bar's silhouette follows the mode (ModeTheme.addressBarStyle):
    // Simple gets an extra-tall pill (large touch target), Power a desktop
    // rectangle, Developer a squared technical bar, Advance the premium pill.
    val barShape = when (theme.addressBarStyle) {
        ModeAddressBarStyle.PILL_LARGE -> RoundedCornerShape(32.dp)
        ModeAddressBarStyle.DESKTOP -> RoundedCornerShape(12.dp)
        ModeAddressBarStyle.TECHNICAL -> RoundedCornerShape(10.dp)
        ModeAddressBarStyle.STANDARD -> RoundedCornerShape(28.dp)
    }
    val barVerticalPadding = if (theme.addressBarStyle == ModeAddressBarStyle.PILL_LARGE) 10.dp else 4.dp
    Column {
    Surface(
        shape = barShape,
        color = theme.surface,
        // Premium 3D bar (Prince, 2026-12-03): a light-catching gradient
        // edge, a real drop shadow and a gloss sheen inside — the flat
        // outline read as a wireframe next to the browsers he compares with.
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.38f),
                    theme.onSurface.copy(alpha = 0.12f),
                    Color.Black.copy(alpha = 0.18f)
                )
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.05f)
                        )
                    ),
                    barShape
                )
                .padding(start = 6.dp, end = 4.dp, top = barVerticalPadding, bottom = barVerticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchEngineBadge(
                engine = searchEngine,
                theme = theme,
                compact = false,
                onClick = onSearchEngineClick
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search the web or enter address", fontSize = 14.sp, color = theme.onSurface.copy(alpha = 0.45f)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = theme.primary,
                    focusedTextColor = theme.onSurface,
                    unfocusedTextColor = theme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { fieldFocused = it.isFocused }
            )
            VoiceMicButton(theme = theme, onHeard = { heard ->
                onNavigate(heard)
            })
            IconButton(onClick = onQrScanClick) {
                Icon(
                    Icons.Filled.QrCodeScanner,
                    contentDescription = "Scan QR code",
                    tint = theme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
    if (suggestions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        SearchSuggestionList(theme = theme, suggestions = suggestions, onPick = pickSuggestion)
    }
    }
}

@Composable
private fun SearchEngineBadge(
    engine: String,
    theme: ModeTheme,
    compact: Boolean,
    onClick: (() -> Unit)? = null
) {
    val brand = SearchEngineBrands.forEngine(engine)
    Row(
        modifier = Modifier
            .padding(horizontal = if (compact) 2.dp else 4.dp)
            .widthIn(max = if (compact) 82.dp else 124.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable { onClick() }
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 23.dp else 34.dp)
                .clip(CircleShape)
                .background(Color(brand.backgroundArgb)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                brand.monogram,
                color = Color(brand.foregroundArgb),
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 10.sp else 16.sp
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            brand.shortName,
            color = theme.onSurface,
            fontSize = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = if (compact) 52.dp else 78.dp)
        )
    }
}

/** Mic button with runtime permission + SpeechRecognizer (same pattern as AI chat). */
@Composable
private fun VoiceMicButton(
    theme: ModeTheme,
    onHeard: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var listening by remember { mutableStateOf(false) }
    var showRationale by remember { mutableStateOf(false) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun stopListening() {
        listening = false
        try { recognizer?.destroy() } catch (_: Exception) { }
        recognizer = null
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, "Speech recognition isn't available on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        r.setRecognitionListener(
            VoiceInputListener(
                onResult = { heard -> onHeard(heard) },
                onEnd = { stopListening() }
            )
        )
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            r.startListening(intent)
            recognizer = r
            listening = true
        } catch (_: Exception) {
            stopListening()
            Toast.makeText(context, "Couldn't start voice input.", Toast.LENGTH_SHORT).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else Toast.makeText(context, "Microphone permission denied — voice input is off.", Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(Unit) { onDispose { stopListening() } }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text("Microphone access") },
            text = { Text("Voice search uses your microphone only to turn speech into text. Nothing is recorded or uploaded by Click Browser itself.") },
            confirmButton = {
                TextButton(onClick = {
                    showRationale = false
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("Allow") }
            },
            dismissButton = { TextButton(onClick = { showRationale = false }) { Text("Not now") } }
        )
    }

    IconButton(onClick = {
        if (listening) {
            try { recognizer?.stopListening() } catch (_: Exception) { stopListening() }
            return@IconButton
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) startListening()
        else if (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)) showRationale = true
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }) {
        Icon(
            Icons.Default.Mic,
            contentDescription = if (listening) "Stop listening" else "Voice search",
            tint = if (listening) Color(0xFFEF4444) else theme.primary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ContinueBrowsingSection(
    theme: ModeTheme,
    cardBg: Color,
    cardBorder: Color,
    recentlyClosedTabs: List<ClosedTab>,
    onReopen: (ClosedTab) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Continue browsing",
                color = theme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Recently closed",
                color = theme.onSurface.copy(alpha = 0.58f),
                fontSize = 10.sp
            )
        }

        if (recentlyClosedTabs.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "No recent tabs yet",
                        color = theme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Text(
                        "Pages you close in this mode will appear here.",
                        color = theme.onSurface.copy(alpha = 0.62f),
                        fontSize = 11.sp
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(recentlyClosedTabs, key = { it.url }) { closedTab ->
                val host = remember(closedTab.url) {
                    android.net.Uri.parse(closedTab.url).host?.removePrefix("www.") ?: closedTab.url
                }
                Card(
                    modifier = Modifier
                        .widthIn(min = 200.dp, max = 260.dp)
                        .clickable(onClick = { onReopen(closedTab) }),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(theme.primary.copy(alpha = 0.09f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tab,
                                contentDescription = null,
                                tint = theme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = closedTab.title,
                                color = theme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = host,
                                color = theme.onSurface.copy(alpha = 0.62f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Per-mode quick-site tiles — each V9 mode gets its own set, fully user-customizable. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickSitesGrid(
    mode: BrowserMode,
    cardBg: Color,
    cardBorder: Color,
    onSurface: Color,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by ModePersonalization.quickSitesFlow(context, mode)
        .collectAsState(initial = ModePersonalization.defaultQuickSites(mode))
    var showAddDialog by remember(mode) { mutableStateOf(false) }
    var manageSite by remember(mode) { mutableStateOf<QuickSiteDef?>(null) }

    // Animated-type icons (Prince, 2026-12-03): the speed-dial tiles
    // gently breathe on a slow wave, phase-shifted per tile so the row
    // ripples instead of pulsing in lockstep. The value is read inside
    // graphicsLayer (draw phase), so the wave never recomposes the grid.
    val pulseTransition = rememberInfiniteTransition(label = "quickSitePulse")
    val pulseState = pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "quickSitePulseValue"
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = QuickSitesGridPolicy.columnsFor(
            availableWidthDp = maxWidth.value,
            fontScale = LocalDensity.current.fontScale
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // null entry = the trailing "Add" tile.
            val tiles: List<QuickSiteDef?> = sites + listOf(null)
            // withIndex (Kilo WARNING, PR #283): the pulse phase is tied to
            // the tile's stable list position, not a mutable counter that
            // resets every recomposition.
            tiles.withIndex().chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { indexedTile ->
                        val (myTileIndex, site) = indexedTile
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (site == null) showAddDialog = true
                                        else onNavigate(site.url)
                                    },
                                    onLongClick = { if (site != null) manageSite = site }
                                )
                        ) {
                            val isAdd = site == null
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    // The soft shadow breathes with the
                                    // tile on purpose (one unit lifting) —
                                    // Kilo SUGGESTION on PR #283 noted and
                                    // kept intentional.
                                    .shadow(5.dp, RoundedCornerShape(14.dp))
                                    .graphicsLayer {
                                        val wave = kotlin.math.sin(
                                            pulseState.value * 6.2831855f + myTileIndex * 0.65f
                                        )
                                        val sc = if (site == null) 1f else 1f + 0.045f * wave.toFloat()
                                        scaleX = sc
                                        scaleY = sc
                                    }
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (isAdd) Modifier.border(1.5.dp, onSurface.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                        else Modifier.background(Color(site!!.bgArgb))
                                    )
                                    .then(
                                        if (!isAdd && site!!.label == "Instagram") Modifier.background(
                                            Brush.linearGradient(listOf(Color(0xFFFEDA75), Color(0xFFD62976), Color(0xFF962FBF)))
                                        ) else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    site?.glyph ?: "+",
                                    color = if (site == null) onSurface else Color(site.glyphColorArgb),
                                    fontWeight = FontWeight.Black,
                                    fontSize = if (isAdd) 24.sp else 20.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                site?.label ?: "Add",
                                modifier = Modifier.fillMaxWidth(),
                                fontSize = 10.5.sp,
                                color = onSurface.copy(alpha = 0.75f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    // Pad short rows so tiles keep even spacing.
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }

    if (showAddDialog) {
        QuickSiteEditDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { label, url ->
                scope.launch {
                    ModePersonalization.addQuickSite(
                        context, mode,
                        QuickSiteDef(label, url, 0xFF3A3A4A, label.take(1).uppercase(), 0xFFFFFFFF)
                    )
                }
                showAddDialog = false
            }
        )
    }

    manageSite?.let { target ->
        var editing by remember(target) { mutableStateOf(false) }
        if (editing) {
            QuickSiteEditDialog(
                initial = target,
                onDismiss = { editing = false },
                onSave = { label, url ->
                    scope.launch {
                        ModePersonalization.removeQuickSite(context, mode, target.label)
                        ModePersonalization.addQuickSite(
                            context, mode,
                            QuickSiteDef(label, url, target.bgArgb, target.glyph, target.glyphColorArgb)
                        )
                    }
                    manageSite = null
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { manageSite = null },
                title = { Text(target.label) },
                text = { Text(target.url, fontSize = 12.sp) },
                confirmButton = {
                    TextButton(onClick = { editing = true }) { Text("Edit") }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                scope.launch { ModePersonalization.resetQuickSites(context, mode) }
                                manageSite = null
                                Toast.makeText(context, "Quick sites reset to defaults", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text("Reset all") }
                        TextButton(
                            onClick = {
                                scope.launch { ModePersonalization.removeQuickSite(context, mode, target.label) }
                                manageSite = null
                                Toast.makeText(context, "\"${target.label}\" removed", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text("Remove") }
                    }
                }
            )
        }
    }
}

/** Add / edit dialog for a quick-site tile. */
@Composable
private fun QuickSiteEditDialog(
    initial: QuickSiteDef?,
    onDismiss: () -> Unit,
    onSave: (label: String, url: String) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add shortcut" else "Edit shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(18) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanLabel = label.trim()
                    var cleanUrl = url.trim()
                    if (cleanLabel.isEmpty() || cleanUrl.isEmpty()) return@TextButton
                    if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                        cleanUrl = "https://$cleanUrl"
                    }
                    onSave(cleanLabel, cleanUrl)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


/** Horizontally scrollable category pill tabs for the available news categories. */
@Composable
private fun CategoryTabs(
    selected: NewsCategory,
    categories: List<NewsCategory>,
    onSelect: (NewsCategory) -> Unit,
    theme: ModeTheme
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(categories) { cat ->
            val isSel = cat == selected
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isSel) theme.primary else theme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onSelect(cat) }
            ) {
                Text(
                    cat.label,
                    color = if (isSel) Color.White else theme.onSurface.copy(alpha = 0.7f),
                    fontSize = 12.5.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeNewsFeedOptInCard(
    theme: ModeTheme,
    cardBg: Color,
    cardBorder: Color,
    onEnable: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Optional news & recommendations",
                    color = theme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onEnable) {
                    Text("Show feed", color = theme.primary)
                }
            }
            Text(
                "Show headlines on Home. You can hide the feed any time.",
                color = theme.onSurface.copy(alpha = 0.68f),
                fontSize = 12.sp
            )
        }
    }
}

/** News section: hero 16:9 card + small list cards, RSS-backed. */
@Composable
private fun NewsSection(
    theme: ModeTheme,
    activeMode: BrowserMode,
    cardBg: Color,
    cardBorder: Color,
    neon: Boolean,
    onNavigate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(NewsCategory.ALL) }
    var refreshKey by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<NewsResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    // User's news interests (NewsCategory names). The "All" view is filtered
    // to these when set; empty = no filtering (show everything).
    var interests by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showInterestsDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        interests = try {
            context.dataStore.data.first()[AppSettings.HOME_NEWS_INTERESTS].orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
    }
    val visibleCategories = remember(activeMode) {
        NewsCategory.values().filter { activeMode == BrowserMode.ADVANCED || it != NewsCategory.RESEARCH }
    }

    LaunchedEffect(activeMode) {
        if (activeMode != BrowserMode.ADVANCED && category == NewsCategory.RESEARCH) {
            category = NewsCategory.ALL
        }
    }

    LaunchedEffect(category, refreshKey) {
        loading = true
        result = NewsFeed.getArticles(context, category)
        loading = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "News & recommendations",
                color = theme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showInterestsDialog = true }) {
                Text("Interests", color = theme.primary)
            }
            TextButton(onClick = onDismiss) {
                Text("Hide news", color = theme.primary)
            }
        }
        if (category == NewsCategory.RESEARCH) {
            Text(
                "arXiv AI & ML · preprints are not necessarily peer-reviewed",
                color = theme.onSurface.copy(alpha = 0.62f),
                fontSize = 11.sp
            )
        }
        CategoryTabs(selected = category, categories = visibleCategories, onSelect = { category = it }, theme = theme)

        // "All" + chosen interests = a personalised front page: only the
        // categories the user picked. A specific tab always shows its own
        // category unfiltered.
        val interestCategories = com.click.browser.engine.NewsNotifications.categoriesForTopics(interests)
        val displayArticles = result?.articles.orEmpty().let { all ->
            if (category == NewsCategory.ALL && interestCategories.isNotEmpty()) {
                all.filter { it.category in interestCategories }
            } else {
                all
            }
        }

        when {
            loading -> {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = theme.primary, modifier = Modifier.size(28.dp))
                }
            }
            result == null || displayArticles.isEmpty() -> {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (category != NewsCategory.RESEARCH) Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            when (category) {
                                NewsCategory.RESEARCH -> when (result?.status) {
                                    NewsStatus.OFFLINE -> "You're offline. No recent cached research papers are available."
                                    NewsStatus.ERROR -> "Couldn't verify current arXiv results. Older papers are hidden. Tap Retry."
                                    else -> "No recent AI/ML papers are available. Older arXiv items are hidden."
                                }
                                else -> when (result?.status) {
                                    NewsStatus.OFFLINE -> "You're offline — news will appear when you're back online."
                                    NewsStatus.ERROR -> "Couldn't load news. Check your connection and tap Retry."
                                    else -> "Couldn't load news right now."
                                }
                            },
                            color = theme.onSurface.copy(alpha = 0.7f),
                            fontSize = 12.5.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Retry",
                            color = theme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (category == NewsCategory.RESEARCH) {
                                    scope.launch {
                                        NewsFeed.invalidateResearchCache(context)
                                        refreshKey++
                                    }
                                } else {
                                    refreshKey++
                                }
                            }
                        )
                    }
                }
            }
            else -> {
                val articles = displayArticles
                // Hero card: big 16:9 image + bold title + source · time + ⋮
                val hero = articles.first()
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (neon) Modifier.shadow(10.dp, RoundedCornerShape(16.dp), spotColor = theme.glow.copy(alpha = 0.35f)) else Modifier)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onNavigate(hero.link) }
                ) {
                    Column {
                        hero.thumbnailUrl?.let { url ->
                            NewsThumbnail(
                                url = url,
                                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            )
                        }
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    hero.title,
                                    color = theme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 20.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "${hero.source} · ${NewsFeed.timeAgo(hero.publishedAt)}",
                                    color = theme.onSurface.copy(alpha = 0.55f),
                                    fontSize = 11.sp
                                )
                            }
                            Icon(Icons.Default.MoreVert, contentDescription = null, tint = theme.onSurface.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                // Small list cards: thumbnail left, title + source right
                articles.drop(1).take(5).forEach { article ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onNavigate(article.link) }
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!article.thumbnailUrl.isNullOrBlank()) {
                                NewsThumbnail(
                                    url = article.thumbnailUrl,
                                    modifier = Modifier.size(72.dp, 56.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    article.title,
                                    color = theme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 17.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    "${article.source} · ${NewsFeed.timeAgo(article.publishedAt)}",
                                    color = theme.onSurface.copy(alpha = 0.55f),
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInterestsDialog) {
        var draft by remember(showInterestsDialog) { mutableStateOf(interests) }
        AlertDialog(
            onDismissRequest = { showInterestsDialog = false },
            title = { Text("Your news interests") },
            text = {
                Column {
                    Text(
                        "Pick the topics for your personalised front page. Leave all off to see every topic.",
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    visibleCategories.filter { it != NewsCategory.ALL }.forEach { cat ->
                        val selected = cat.name in draft
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draft = if (selected) draft - cat.name else draft + cat.name
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = { checked ->
                                    draft = if (checked) draft + cat.name else draft - cat.name
                                }
                            )
                            Text(cat.label, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = draft
                    interests = chosen
                    showInterestsDialog = false
                    scope.launch {
                        context.dataStore.edit { prefs ->
                            prefs[AppSettings.HOME_NEWS_INTERESTS] = chosen
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showInterestsDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/** Source thumbnail with memory+disk cache; omit the image area rather than invent a placeholder. */
@Composable
private fun NewsThumbnail(url: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url.isNullOrBlank()) null else NewsImageCache.get(context, url)
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

private data class QuickAction(val title: String, val sub: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Color)

/** 2×2 quick actions: AI Assistant, Summarize Page, Translate, Reader Mode. */
@Composable
private fun QuickActionsGrid(
    cardBg: Color,
    cardBorder: Color,
    onSurface: Color,
    onOpenAiChat: () -> Unit,
    onTranslate: () -> Unit,
    onReaderMode: () -> Unit
) {
    val actions = listOf(
        QuickAction("AI Assistant", "Ask anything", Icons.Default.AutoAwesome, Color(0xFF8B5CF6)),
        QuickAction("Summarize Page", "Get key points", Icons.Default.Description, Color(0xFF3B82F6)),
        QuickAction("Translate", "Any language", Icons.Default.Translate, Color(0xFFF59E0B)),
        QuickAction("Reader Mode", "Clean view", Icons.Default.Description, Color(0xFF16A34A))
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quick Actions", color = onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        actions.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { action ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                when (action.title) {
                                    "AI Assistant", "Summarize Page" -> onOpenAiChat()
                                    "Translate" -> onTranslate()
                                    else -> onReaderMode()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(action.tint.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(action.icon, contentDescription = null, tint = action.tint, modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(action.title, color = onSurface, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                                Text(action.sub, color = onSurface.copy(alpha = 0.55f), fontSize = 10.5.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Per-mode dashboard pieces (2026-11-12 redesign) and their pure helpers.
// ---------------------------------------------------------------------------

/** GeckoView major version for the Developer status strip ("153" from "153.0…"). */
internal fun geckoMajorVersion(fullVersion: String): String =
    fullVersion.trim().substringBefore('.').ifBlank { fullVersion.trim() }

/** The Developer status strip line, built only from real runtime values. */
internal fun developerStatusLine(
    geckoViewVersion: String,
    tabCount: Int,
    usedMemoryMb: Long,
    webrtcBlocked: Boolean
): String = "GeckoView ${geckoMajorVersion(geckoViewVersion)}" +
    "  ·  Tabs: $tabCount" +
    "  ·  RAM $usedMemoryMb MB" +
    "  ·  WebRTC Guard: ${if (webrtcBlocked) "ON" else "OFF"}"

/** Downloads shown on the Power dashboard widget: transfers still in flight. */
internal fun activeDownloadRecords(records: List<ClickDownloadRecord>): List<ClickDownloadRecord> =
    records.filter {
        it.state == ClickDownloadState.RUNNING || it.state == ClickDownloadState.QUEUED
    }

/** 0f..1f progress for a download record, or null when the size is unknown. */
internal fun downloadProgressFraction(record: ClickDownloadRecord): Float? =
    if (record.totalBytes > 0L) {
        (record.bytesDownloaded.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

/** "68%" for a record with a known size; "…" while the size is unknown. */
internal fun downloadPercentLabel(record: ClickDownloadRecord): String =
    downloadProgressFraction(record)?.let { "${(it * 100).roundToInt()}%" } ?: "…"

internal data class BookmarksBarItem(val label: String, val url: String)

/**
 * Power's bookmarks bar: the user's own bookmarks first; before they have
 * saved any, the mode's default quick sites stand in so the bar is never a
 * dead strip. Capped so the bar stays a single scrollable row.
 */
internal fun bookmarksBarItems(
    bookmarks: List<Bookmark>,
    fallbackSites: List<QuickSiteDef>,
    limit: Int = 5
): List<BookmarksBarItem> =
    if (bookmarks.isNotEmpty()) {
        bookmarks.take(limit).map { BookmarksBarItem(it.title.ifBlank { it.url }, it.url) }
    } else {
        fallbackSites.take(limit).map { BookmarksBarItem(it.label, it.url) }
    }

/** Current app heap usage in MB (total − free), for the Developer status strip. */
private fun sampleUsedMemoryMb(): Long {
    val runtime = Runtime.getRuntime()
    return (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
}

/** Developer status strip: GeckoView · open tabs · app heap · WebRTC guard. */
@Composable
private fun DeveloperStatusStrip(
    theme: ModeTheme,
    tabCount: Int,
    webrtcBlocked: Boolean
) {
    // Re-sampled every few seconds while the strip is on screen — a single
    // remembered sample would go stale within moments.
    var usedMemoryMb by remember { mutableStateOf(sampleUsedMemoryMb()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            usedMemoryMb = sampleUsedMemoryMb()
        }
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = theme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.modeAccent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            developerStatusLine(
                geckoViewVersion = BuildConfig.GECKOVIEW_VERSION,
                tabCount = tabCount,
                usedMemoryMb = usedMemoryMb,
                webrtcBlocked = webrtcBlocked
            ),
            color = theme.secondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

/**
 * Developer quick tools — every tile opens a REAL screen: DevTools tabs
 * (Console/Network/Sources), the cookie manager, Privacy Guards (the WebRTC
 * toggle lives there) and the diagnostics log. The approved mockup's
 * "View Source" and "User Agent" tiles were dropped: the app has no
 * view-source feature and no user-agent settings screen, so honest tiles
 * replace them.
 */
@Composable
private fun QuickToolsGrid(
    theme: ModeTheme,
    cardBg: Color,
    cardBorder: Color,
    onOpenDevToolsTab: (Int) -> Unit,
    onOpenCookieManager: () -> Unit,
    onOpenPrivacyGuards: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    data class Tool(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val onClick: () -> Unit)
    val tools = listOf(
        Tool("Console", Icons.Default.Terminal) { onOpenDevToolsTab(1) },
        Tool("Network", Icons.Default.NetworkCheck) { onOpenDevToolsTab(2) },
        Tool("Sources", Icons.Default.Description) { onOpenDevToolsTab(3) },
        Tool("Cookies", Icons.Default.Cookie) { onOpenCookieManager() },
        Tool("WebRTC", Icons.Default.Shield) { onOpenPrivacyGuards() },
        Tool("Logs", Icons.Default.List) { onOpenDiagnostics() }
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Quick tools",
            color = theme.onBackground,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp
        )
        tools.chunked(3).forEach { rowTools ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowTools.forEach { tool ->
                    Card(
                        modifier = Modifier.weight(1f).clickable(onClick = tool.onClick),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                tool.icon,
                                contentDescription = tool.label,
                                tint = theme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                tool.label,
                                color = theme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                repeat(3 - rowTools.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Developer Recent Errors: the newest renderer-crash / recovery-failure /
 * popup failure events from the local diagnostics log (which those paths
 * already record into). Empty state is honest — nothing is invented for the
 * card.
 */
@Composable
private fun RecentErrorsCard(
    theme: ModeTheme,
    cardBg: Color,
    cardBorder: Color
) {
    val context = LocalContext.current
    // Read off the composition path, and re-read every time this card
    // (re)enters composition: leaving for a page and coming back to the
    // Developer dashboard is exactly when new errors may have been recorded,
    // so a one-shot remembered read would silently go stale.
    var summaries by remember {
        mutableStateOf<List<com.click.browser.engine.RecentErrorSummary>>(emptyList())
    }
    LaunchedEffect(Unit) {
        summaries = withContext(Dispatchers.IO) {
            com.click.browser.engine.recentErrorSummaries(ClickDiagnosticsLog.read(context))
        }
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "RECENT ERRORS",
                color = Color(0xFFF2B04A),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
            if (summaries.isEmpty()) {
                Text(
                    "No errors recorded yet. Renderer crashes, failed recoveries and add-on popup failures will appear here.",
                    color = theme.onSurface.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            } else {
                val timeFormat = remember {
                    java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                }
                summaries.forEach { summary ->
                    Text(
                        "${timeFormat.format(java.util.Date(summary.timestampMillis))}  ${summary.headline}",
                        color = Color(0xFFE88A75),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                    summary.detail?.let { detail ->
                        Text(
                            detail,
                            color = theme.onSurface.copy(alpha = 0.65f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

/** Power dashboard NEWS widget: the top two interest-filtered headlines. */
@Composable
private fun PowerNewsWidget(
    theme: ModeTheme,
    cardBg: Color,
    cardBorder: Color,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    var articles by remember { mutableStateOf<List<NewsArticle>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val interests = try {
            context.dataStore.data.first()[AppSettings.HOME_NEWS_INTERESTS].orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
        val result = NewsFeed.getArticles(context, NewsCategory.ALL)
        val interestCategories =
            com.click.browser.engine.NewsNotifications.categoriesForTopics(interests)
        articles = result.articles.let { all ->
            if (interestCategories.isNotEmpty()) {
                all.filter { it.category in interestCategories }
            } else {
                all
            }
        }.take(2)
        loaded = true
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "NEWS",
                    color = theme.modeAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Your interests",
                    color = theme.onSurface.copy(alpha = 0.55f),
                    fontSize = 11.sp
                )
            }
            when {
                !loaded -> Text(
                    "Loading headlines…",
                    color = theme.onSurface.copy(alpha = 0.65f),
                    fontSize = 12.5.sp
                )
                articles.isEmpty() -> Text(
                    "No headlines right now — check your connection and try again shortly.",
                    color = theme.onSurface.copy(alpha = 0.65f),
                    fontSize = 12.5.sp
                )
                else -> articles.forEach { article ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(article.link) },
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            article.title,
                            color = theme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${article.source} · ${NewsFeed.timeAgo(article.publishedAt)}",
                            color = theme.onSurface.copy(alpha = 0.55f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

/** Power dashboard DOWNLOADS widget: live progress from the download store. */
@Composable
private fun PowerDownloadsWidget(
    theme: ModeTheme,
    activeMode: BrowserMode,
    cardBg: Color,
    cardBorder: Color,
    onOpenDownloads: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { ClickDownloadStore(context) }
    val records by store.flowFor(activeMode).collectAsState(initial = emptyList())
    val active = activeDownloadRecords(records)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDownloads)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "DOWNLOADS",
                    color = theme.modeAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (active.isEmpty()) "Idle" else "${active.size} active",
                    color = theme.onSurface.copy(alpha = 0.55f),
                    fontSize = 11.sp
                )
            }
            if (active.isEmpty()) {
                Text(
                    "No active downloads",
                    color = theme.onSurface.copy(alpha = 0.65f),
                    fontSize = 12.5.sp
                )
            } else {
                active.take(2).forEach { record ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                record.fileName,
                                color = theme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                downloadPercentLabel(record),
                                color = theme.onSurface.copy(alpha = 0.7f),
                                fontSize = 12.sp
                            )
                        }
                        val fraction = downloadProgressFraction(record)
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                                color = theme.primary,
                                trackColor = theme.surfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = theme.primary,
                                trackColor = theme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Power's desktop bookmarks bar, under the dashboard address bar. */
@Composable
private fun BookmarksBar(
    theme: ModeTheme,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val repository = remember { BrowserRepository(context) }
    val bookmarks by repository.bookmarksFlow.collectAsState(initial = emptyList())
    val barItems = bookmarksBarItems(
        bookmarks,
        ModePersonalization.defaultQuickSites(BrowserMode.HACK)
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(barItems) { item ->
            Text(
                item.label,
                color = theme.onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.clickable { onNavigate(item.url) }
            )
        }
    }
}

/**
 * Bottom navigation: Home · Tabs (count badge) · big glowing AI center ·
 * Bookmarks · Private · Menu. Shown on the home surface (about:blank).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClickBottomNav(
    theme: ModeTheme,
    tabCount: Int,
    onHome: () -> Unit,
    onTabs: () -> Unit,
    onAi: () -> Unit,
    onBookmarks: () -> Unit,
    onPrivateTab: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    isPrivateActive: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = theme.topBarBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, theme.onSurface.copy(alpha = 0.08f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClickNavItem(icon = Icons.Default.Home, label = "Home", selected = !isPrivateActive, theme = theme, onClick = onHome)

            // Tabs with count badge
            BadgedBox(
                badge = {
                    Badge(containerColor = theme.primary, contentColor = Color.White) {
                        Text(tabBadgeText(tabCount), fontSize = 9.sp)
                    }
                },
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 30.dp)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTabs()
                    }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(4.dp)
                ) {
                    Icon(Icons.Default.Tab, contentDescription = "Tabs", tint = theme.onSurface.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
                    Text("Tabs", fontSize = 10.sp, color = theme.onSurface.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                }
            }

            // Center: LARGE glowing AI button (press-scale + ripple + haptic, 1.8.9 B9)
            val aiInteraction = remember { MutableInteractionSource() }
            val aiPressed by aiInteraction.collectIsPressedAsState()
            val aiScale by animateFloatAsState(
                targetValue = if (aiPressed) 0.92f else 1f,
                label = "aiButtonScale"
            )
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .graphicsLayer { scaleX = aiScale; scaleY = aiScale }
                    .shadow(10.dp, CircleShape, spotColor = theme.primary)
                    // Clip BEFORE the background: the gradient (and the
                    // ripple inside the clickable) are cut to the circle.
                    // (1.8.9 B9 moved this clip after the clickable, which
                    // left the gradient painting a square — restored to
                    // the pre-1.8.9 round button on Prince's order.)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(theme.primary, theme.secondary)))
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(
                        interactionSource = aiInteraction,
                        indication = ripple()
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAi()
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Ask Click AI", tint = Color.White, modifier = Modifier.size(24.dp))
                    Text("AI", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }

            ClickNavItem(icon = Icons.Default.Bookmark, label = "Bookmarks", selected = false, theme = theme, onClick = onBookmarks)
            ClickNavItem(icon = Icons.Default.Lock, label = "Private", selected = isPrivateActive, theme = theme, onClick = onPrivateTab)
            ClickNavItem(icon = Icons.Default.Menu, label = "Menu", selected = false, theme = theme, onClick = onMenu)
        }
    }
}

@Composable
private fun ClickNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    theme: ModeTheme,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 30.dp)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) theme.primary.copy(alpha = 0.15f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) theme.primary else theme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            label,
            fontSize = 10.sp,
            color = if (selected) theme.primary else theme.onSurface.copy(alpha = 0.6f),
            fontWeight = FontWeight.Bold
        )
    }
}

/** Time-aware greeting for the home header. */
fun homeGreeting(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}

/* ---------------------------------------------------------------------------
 * SURFACE 2 — Browsing (webpage open). Distinct from Home:
 *  compact URL bar · WebView focus · floating AI button. Simple uses a
 *  compact Home + Previous/Next footer; other profiles retain the full nav.
 * --------------------------------------------------------------------------- */

/**
 * 2026-style premium address bar for the browsing surface.
 *
 * Home keeps its mode and navigation controls. Open webpages use one compact
 * row for Back, Forward, the address bar (with site security/settings), and
 * browser Settings; secondary actions remain in Menu and More.
 *
 * The URL field is directly editable (tap, type, Go).
 */
/** Kilo: single source of truth for tab-count badge text — "99+" past 99. */
internal fun tabBadgeText(count: Int): String =
    if (count > 99) "99+" else count.coerceAtLeast(0).toString()

internal object CompactModeSelectorPolicy {
    val modes: List<BrowserMode> = listOf(
        BrowserMode.SIMPLE,
        BrowserMode.DEVELOPER,
        BrowserMode.HACK,
        BrowserMode.ADVANCED
    )

    fun title(mode: BrowserMode): String = mode.display().title

    fun homeChipLabel(mode: BrowserMode): String = when (mode) {
        BrowserMode.SIMPLE -> "SIMPLE"
        BrowserMode.DEVELOPER -> "DEV"
        BrowserMode.HACK -> "POWER"
        BrowserMode.ADVANCED -> "ADVANCE"
    }
}

@Composable
private fun CompactModeSelector(
    activeMode: BrowserMode,
    theme: ModeTheme,
    compact: Boolean,
    onModeSelected: (BrowserMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val label = if (compact) {
        CompactModeSelectorPolicy.homeChipLabel(activeMode)
    } else {
        CompactModeSelectorPolicy.title(activeMode)
    }

    Box {
        Surface(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Choose browser mode",
                    onClick = { expanded = true }
                ),
            shape = CircleShape,
            color = theme.modeAccent.copy(alpha = 0.12f),
            contentColor = theme.modeAccent,
            border = androidx.compose.foundation.BorderStroke(
                1.dp, theme.modeAccent.copy(alpha = 0.28f)
            )
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .padding(horizontal = if (compact) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = theme.modeAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            CompactModeSelectorPolicy.modes.forEach { mode ->
                val isCurrentMode = mode == activeMode
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isCurrentMode) "${CompactModeSelectorPolicy.title(mode)} (Current)"
                            else CompactModeSelectorPolicy.title(mode)
                        )
                    },
                    enabled = !isCurrentMode,
                    onClick = {
                        expanded = false
                        onModeSelected(mode)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
/**
 * One installed add-on's toolbar action, rendered as a one-tap button in
 * the address bar (Prince, 29 Nov 2026: the extension's own button must
 * sit on the toolbar like Firefox/Chrome — not only inside the panel).
 */
data class ToolbarExtensionAction(
    val extensionId: String,
    val label: String,
    val iconAssetPath: String? = null
)

@Composable
private fun ToolbarExtensionActionButton(
    action: ToolbarExtensionAction,
    theme: ModeTheme,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val iconPath = action.iconAssetPath
    val bitmap by produceState<Bitmap?>(initialValue = null, iconPath) {
        value = if (iconPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(iconPath).use { stream -> BitmapFactory.decodeStream(stream) }
                }.getOrNull()
            }
        }
    }
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = action.label,
                modifier = Modifier.size(20.dp)
            )
        } else {
            // Store-installed add-ons have no bundled icon asset: a letter
            // avatar keeps every extension visually distinct on the bar.
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(theme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = action.label.trim().firstOrNull()?.uppercase() ?: "?",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun CompactBrowseBar(
    theme: ModeTheme,
    activeMode: BrowserMode,
    currentUrl: String,
    isPageLoading: Boolean,
    connectionSecurity: ConnectionSecurityInfo,
    searchEngine: String,
    onNavigate: (String) -> Unit,
    onReload: () -> Unit,
    onStopLoading: () -> Unit,
    canReload: Boolean = true,
    onNewTab: () -> Unit,
    onMenuClick: () -> Unit,
    onSiteSettingsClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    // Kilo: these are required (no defaults) so missing wiring fails at
    // compile time instead of silently doing nothing.
    onDrawerClick: () -> Unit,
    onModeChange: (BrowserMode) -> Unit,
    canGoBack: Boolean,
    onBack: () -> Unit,
    canGoForward: Boolean,
    onForward: () -> Unit,
    // Required like onDrawerClick/onModeChange: a missing Home wiring must
    // fail at compile time, not silently do nothing (Prince, 15 Nov 2026:
    // the address bar must carry a Home button in every mode).
    onHomeClick: () -> Unit,
    tabCount: Int,
    onTabsClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDeveloperTools: Boolean = false,
    onDeveloperToolsClick: () -> Unit = {},
    showExtensionButton: Boolean = false,
    onAddonsClick: () -> Unit = {},
    extensionActions: List<ToolbarExtensionAction> = emptyList(),
    onExtensionActionClick: (String) -> Unit = {},
    onSearchEngineClick: () -> Unit = {},
    historyItems: List<HistoryItem> = emptyList(),
    bookmarks: List<Bookmark> = emptyList(),
    remoteSuggestionsEnabled: Boolean = true,
    // Clean display label for internal pages whose raw URL is noise (an
    // extension page's moz-extension://… URL): the caller passes the
    // extension's name and the bar shows it instead (Prince, 30 Nov 2026).
    pageLabel: String? = null,
    // Bottom-bar Search button: the caller bumps this counter to pull
    // focus into the address field; the bar consumes it exactly once.
    focusRequest: Int = 0,
    onFocusRequestConsumed: () -> Unit = {}
) {
    // Display/edit split (1.8.7 overhaul, A-list #3): while the bar is not
    // focused it shows the short display form of the current URL (site name
    // first, no scheme); tapping it switches to the full URL for editing.
    // editText only lives while the bar is focused.
    var editText by remember { mutableStateOf("") }
    var barFocused by remember { mutableStateOf(false) }
    val textInput = if (barFocused) editText else (pageLabel ?: displayUrlForBar(currentUrl))
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val onBarFocusChange: (androidx.compose.ui.focus.FocusState) -> Unit = { focusState ->
        if (focusState.isFocused && !barFocused) {
            // Extension pages have no editable URL worth showing: start
            // empty so the user can type a fresh search/address instead of
            // being handed the raw moz-extension:// string.
            editText = if (currentUrl.startsWith("moz-extension://")) "" else currentUrl
        }
        barFocused = focusState.isFocused
    }
    // Bottom-bar Search focus pull (see focusRequest in the signature).
    val addressBarFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequest) {
        if (focusRequest > 0 && currentUrl.isNotBlank()) {
            addressBarFocusRequester.requestFocus()
            onFocusRequestConsumed()
        }
    }
    // Suggestions show only while the user is actually editing the bar.
    val editingBar = barFocused && editText.isNotBlank()
    val suggestions = rememberSearchSuggestions(editText, editingBar, searchEngine, historyItems, remoteSuggestionsEnabled, bookmarks)
    val pickSuggestion: (SearchSuggestion) -> Unit = { suggestion ->
        val target = suggestion.url ?: suggestion.text
        editText = target
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onNavigate(target)
    }
    val submit = {
        val submittedText = textInput.trim()
        if (submittedText.isNotEmpty()) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            onNavigate(submittedText)
        }
    }
    val securityStatus = ConnectionSecurityPolicy.forPage(currentUrl, connectionSecurity).status
    val securityTint = when (securityStatus) {
        ConnectionSecurityStatus.SECURE_HTTPS -> Color(0xFF22C55E)
        ConnectionSecurityStatus.SECURE_WITH_MIXED_CONTENT,
        ConnectionSecurityStatus.UNENCRYPTED_HTTP -> Color(0xFFF59E0B)
        ConnectionSecurityStatus.CERTIFICATE_WARNING -> MaterialTheme.colorScheme.error
        ConnectionSecurityStatus.CHECKING,
        ConnectionSecurityStatus.UNKNOWN -> theme.onSurface.copy(alpha = 0.58f)
    }
    // Home navigation stays on its own row; page controls share the address row.
    Surface(
        color = theme.topBarBg,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (currentUrl.isBlank()) Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (currentUrl.isBlank()) {
                    IconButton(onClick = onDrawerClick, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "Open sidebar menu",
                            tint = theme.onTopBar,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                CompactModeSelector(
                    activeMode = activeMode,
                    theme = theme,
                    compact = true,
                    onModeSelected = onModeChange
                )
                Spacer(modifier = Modifier.weight(1f))
                val primaryAction = compactBrowsePrimaryAction(
                    activeMode = activeMode,
                    isPageLoading = isPageLoading,
                    isHomePage = currentUrl.isBlank()
                )
                IconButton(
                    onClick = when (primaryAction) {
                        CompactBrowsePrimaryAction.NEW_TAB -> onNewTab
                        CompactBrowsePrimaryAction.RELOAD -> onReload
                        CompactBrowsePrimaryAction.STOP -> onStopLoading
                    },
                    enabled = primaryAction != CompactBrowsePrimaryAction.RELOAD || canReload,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = when (primaryAction) {
                            CompactBrowsePrimaryAction.NEW_TAB -> Icons.Default.Add
                            CompactBrowsePrimaryAction.RELOAD -> Icons.Default.Refresh
                            CompactBrowsePrimaryAction.STOP -> Icons.Default.Close
                        },
                        contentDescription = when (primaryAction) {
                            CompactBrowsePrimaryAction.NEW_TAB -> "New tab"
                            CompactBrowsePrimaryAction.RELOAD -> if (canReload) "Reload" else "Reload unavailable for this request"
                            CompactBrowsePrimaryAction.STOP -> "Stop loading"
                        },
                        tint = if (primaryAction == CompactBrowsePrimaryAction.RELOAD && !canReload) {
                            theme.onTopBar.copy(alpha = 0.38f)
                        } else theme.onTopBar,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onTabsClick, modifier = Modifier.size(40.dp)) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = theme.primary,
                                contentColor = Color.White,
                                modifier = Modifier.offset(x = 6.dp, y = (-6).dp)
                            ) {
                                Text(
                                    tabBadgeText(tabCount),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Tab,
                            contentDescription = "Tabs ($tabCount)",
                            tint = theme.onTopBar,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                    if (showDeveloperTools) {
                        IconButton(
                            onClick = onDeveloperToolsClick,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = "Open Developer Console",
                                tint = theme.onTopBar,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    if (showExtensionButton) {
                    Box {
                        IconButton(
                            onClick = onAddonsClick,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Extension,
                                contentDescription = "Installed add-ons",
                                tint = theme.onTopBar,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onMenuClick, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Browser menu",
                        tint = theme.onTopBar,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (currentUrl.isNotBlank()) {
                // Per-mode address-bar styling (Prince: every mode's bar must
                // look different): Simple = tall full pill with large touch
                // targets, Developer = compact squared technical bar,
                // Power = desktop-style slab, Advance = the standard pill.
                val barShape = when (theme.addressBarStyle) {
                    com.click.browser.engine.ModeAddressBarStyle.PILL_LARGE -> RoundedCornerShape(27.dp)
                    com.click.browser.engine.ModeAddressBarStyle.TECHNICAL -> RoundedCornerShape(8.dp)
                    com.click.browser.engine.ModeAddressBarStyle.DESKTOP -> RoundedCornerShape(10.dp)
                    com.click.browser.engine.ModeAddressBarStyle.STANDARD -> RoundedCornerShape(14.dp)
                }
                val barHeight = when (theme.addressBarStyle) {
                    com.click.browser.engine.ModeAddressBarStyle.PILL_LARGE -> 54.dp
                    com.click.browser.engine.ModeAddressBarStyle.TECHNICAL -> 42.dp
                    else -> 46.dp
                }
                Surface(
                    shape = barShape,
                    color = theme.surfaceVariant,
                    // Premium 3D pill (Prince, 2026-12-03): gradient edge
                    // that catches light at the top, deeper shadow, gloss
                    // sheen inside — same locked content (shield, site
                    // name, reload), richer body.
                    shadowElevation = 6.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.40f),
                                theme.primary.copy(alpha = 0.30f),
                                Color.Black.copy(alpha = 0.22f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.12f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.06f)
                                    )
                                ),
                                barShape
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Clean pill (Prince, 30 Nov 2026, Mises-style): ONE
                        // leading identity icon and nothing else around the
                        // text. Back/Forward/Home/Tabs/Menu/Extensions moved
                        // out — Back is the system gesture/button, the rest
                        // live in the browsing bottom bar. The leading icon
                        // is the connection shield on web pages (tap = site
                        // information) and a puzzle piece on extension pages
                        // (tap = extensions panel).
                        if (currentUrl.startsWith("moz-extension://")) {
                            IconButton(
                                onClick = onAddonsClick,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Extension,
                                    contentDescription = "Extension page — tap for installed add-ons",
                                    tint = theme.onSurface.copy(alpha = 0.72f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onSiteSettingsClick,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = "${ConnectionSecurityPolicy.title(securityStatus)} — tap for site information",
                                    tint = securityTint,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            value = textInput,
                            onValueChange = { editText = it },
                            singleLine = true,
                            maxLines = 1,
                            // Host label leads the bar: SemiBold 14sp while
                            // not editing; plain 13sp for the full URL
                            // while editing.
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = if (barFocused) 13.sp else 14.sp,
                                fontWeight = if (barFocused) FontWeight.Normal else FontWeight.SemiBold,
                                color = theme.onSurface
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (textInput.isBlank()) {
                                        Text(
                                            "Search or type URL",
                                            color = theme.onSurface.copy(alpha = 0.48f),
                                            fontSize = 13.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { submit() },
                                onSearch = { submit() },
                                onDone = { submit() }
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(theme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .focusRequester(addressBarFocusRequester)
                                .onFocusChanged(onBarFocusChange)
                        )
                        if (barFocused && textInput.isNotEmpty()) {
                            IconButton(
                                onClick = { editText = "" },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = theme.onSurface.copy(alpha = 0.5f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = if (isPageLoading) onStopLoading else onReload,
                            enabled = isPageLoading || canReload,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isPageLoading) Icons.Default.Close else Icons.Default.Refresh,
                                contentDescription = if (isPageLoading) "Stop loading" else if (canReload) "Reload" else "Reload unavailable",
                                tint = if (!isPageLoading && !canReload) theme.onSurface.copy(alpha = 0.38f) else theme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        // Nothing else trails the text any more: extension
                        // actions, the add-ons button, tabs and the menu all
                        // moved to the browsing bottom bar (Prince, 30 Nov
                        // 2026, Mises-style clean address bar). Reload/Stop
                        // above stays as the pill's single contextual action.
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = theme.surfaceVariant,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, theme.primary.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .animateContentSize()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = theme.onSurface.copy(alpha = 0.58f),
                            modifier = Modifier.padding(start = 8.dp).size(18.dp)
                        )
                        SearchEngineBadge(
                            engine = searchEngine,
                            theme = theme,
                            compact = true,
                            onClick = onSearchEngineClick
                        )
                        androidx.compose.foundation.text.BasicTextField(
                            value = textInput,
                            onValueChange = { editText = it },
                            singleLine = true,
                            maxLines = 1,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 14.sp,
                                color = theme.onSurface
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (textInput.isBlank()) {
                                        Text(
                                            "Search or type URL",
                                            color = theme.onSurface.copy(alpha = 0.48f),
                                            fontSize = 14.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { submit() },
                                onSearch = { submit() },
                                onDone = { submit() }
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(theme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                                .onFocusChanged(onBarFocusChange)
                        )
                        if (barFocused && textInput.isNotEmpty()) {
                            IconButton(
                                onClick = { editText = "" },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = theme.onSurface.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (suggestions.isNotEmpty()) {
                SearchSuggestionList(
                    theme = theme,
                    suggestions = suggestions,
                    onPick = pickSuggestion
                )
            }
        }
    }
}

/**
 * Browsing bottom bar (Prince, 30 Nov 2026 — Mises-style, supersedes the
 * 14 Nov full-screen-web rule for bottom chrome): Home · Bookmark · Search ·
 * Extensions · Tabs · Menu, always visible while a page is open. These are
 * the controls that used to crowd the address pill; the pill itself is now
 * just identity icon + address + reload/stop. Every button is wired to a
 * real action by the caller — Bookmark is a true toggle (filled gold when
 * the current page is bookmarked).
 */
@Composable
fun MisesBottomBar(
    theme: ModeTheme,
    isBookmarked: Boolean,
    tabCount: Int,
    onHome: () -> Unit,
    onBookmark: () -> Unit,
    onSearch: () -> Unit,
    onFeatures: () -> Unit,
    onExtensions: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = theme.topBarBg,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Hairline separating the bar from the page above it.
        HorizontalDivider(color = theme.onTopBar.copy(alpha = 0.12f), thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onHome() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Home,
                    contentDescription = "Home",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onBookmark() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark this page",
                    tint = if (isBookmarked) Color(0xFFFBBF24) else theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSearch() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = "Search or type URL",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onFeatures() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Apps,
                    contentDescription = "All Features",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onExtensions() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Extension,
                    contentDescription = "Installed add-ons",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onTabs() },
                modifier = Modifier.size(48.dp)
            ) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = theme.primary,
                            contentColor = Color.White,
                            modifier = Modifier.offset(x = 6.dp, y = (-6).dp)
                        ) {
                            Text(
                                tabBadgeText(tabCount),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                ) {
                    Icon(
                        Icons.Default.Tab,
                        contentDescription = "Tabs ($tabCount)",
                        tint = theme.onTopBar,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            IconButton(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onMenu() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Browser menu",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
      }
    }
}

/** Slim privacy strip under the compact bar, showing verified filter status. */
@Composable
fun PrivacyStrip(
    theme: ModeTheme,
    adBlockStatusLabel: String,
    adBlockStatusActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = theme.topBarBg,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Shield,
                contentDescription = null,
                tint = if (adBlockStatusActive) Color(0xFF22C55E) else theme.onSurface.copy(alpha = 0.45f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                adBlockStatusLabel,
                color = theme.onSurface.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Floating pill-shaped "✨ Ask AI" button (bottom-right) for the browsing surface,
 * per the "Same Website. 3 Beautiful Modes." reference image.
 *
 * - Tap the pill → opens the AI chat (Ask Click AI).
 * - Tap the chevron → quick popup: Ask Click AI · Summarize · Translate
 *   (existing quick actions preserved).
 * - Static glow (no continuous animation — battery-safe per Prince's requirement).
 */
@Composable
fun AiQuickFab(
    theme: ModeTheme,
    onAskAi: () -> Unit,
    onSummarize: () -> Unit,
    onTranslate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    // Free drag (Prince, 2026-11-10): the Ask AI popup can be dragged anywhere
    // on screen by its pill; a drag suppresses the tap that ends the gesture
    // so it does not also open the chat.
    var fabOffsetX by remember { mutableStateOf(0f) }
    var fabOffsetY by remember { mutableStateOf(0f) }
    var fabDragged by remember { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .offset { IntOffset(fabOffsetX.roundToInt(), fabOffsetY.roundToInt()) }
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = theme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, theme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    AiPopupItem(icon = Icons.Default.AutoAwesome, label = "Ask Click AI", theme = theme) {
                        expanded = false; onAskAi()
                    }
                    AiPopupItem(icon = Icons.Default.Description, label = "Summarize", theme = theme) {
                        expanded = false; onSummarize()
                    }
                    AiPopupItem(icon = Icons.Default.Translate, label = "Translate", theme = theme) {
                        expanded = false; onTranslate()
                    }
                }
            }
        }
        // Pill: ✨ Ask AI  | chevron
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .shadow(10.dp, RoundedCornerShape(28.dp), spotColor = theme.primary)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(theme.primary, theme.secondary)))
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { fabDragged = false },
                        onDrag = { change, dragAmount ->
                            fabDragged = true
                            change.consume()
                            fabOffsetX = (fabOffsetX + dragAmount.x).coerceIn(-900f, 240f)
                            fabOffsetY = (fabOffsetY + dragAmount.y).coerceIn(-1400f, 240f)
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (fabDragged) fabDragged = false else onAskAi()
                }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp)
        ) {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Ask AI",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(4.dp))
            // Chevron opens the quick-actions popup (Ask · Summarize · Translate).
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    if (expanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = if (expanded) "Hide quick actions" else "Show quick actions",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AiPopupItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    theme: ModeTheme,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(label, color = theme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

