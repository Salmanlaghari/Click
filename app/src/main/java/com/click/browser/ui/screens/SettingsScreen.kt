package com.click.browser.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.BuildConfig
import com.click.browser.engine.AiProviders
import com.click.browser.engine.BrowserMode
import com.click.browser.engine.BrowserSetting
import com.click.browser.engine.BrowserSettingCapabilityPolicy
import com.click.browser.engine.BrowserTabEngine
import com.click.browser.engine.ClickAccount
import com.click.browser.engine.ClickAccountManager
import com.click.browser.engine.LightThemeVariant
import com.click.browser.engine.ModePersonalization
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.NewsNotifications
import com.click.browser.engine.ProtectionPolicy
import com.click.browser.engine.SafetyCheck
import com.click.browser.engine.ThemeController
import com.click.browser.engine.dataStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val PLAY_STORE_PACKAGE = "com.teampkai.clickbrowser"

/**
 * Unified Settings screen — the single home for every app setting.
 *
 * Section-wise structure (Nov 2026): the home page lists General /
 * Protection / Privacy & Safety / Appearance / Modes / Accessibility /
 * About with icons. General, Appearance, Modes and About render as pages
 * inside this screen; Protection and Privacy & Safety are their own
 * screens (ProtectionSettingsScreen / PrivacySafetySettingsScreen) opened
 * through [onOpenProtection] / [onOpenPrivacySafety], and Accessibility
 * keeps its existing dedicated screen. Every toggle and button here is
 * wired to a real action — no dead controls.
 *
 * WebView cookies/cache are separate per profile. Simple, Developer and Power
 * share app-level history/bookmarks/passwords; Advance has a separate app-data store.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    theme: ModeTheme,
    lightThemeVariant: LightThemeVariant,
    onLightThemeVariantChange: (LightThemeVariant) -> Unit,
    autoRotateThemes: Boolean,
    onToggleAutoRotateThemes: (Boolean) -> Unit,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    // --- General ---
    wallpaperUri: String?,
    onWallpaperChange: (String?) -> Unit,
    activeMode: BrowserMode,
    onModeChange: (BrowserMode) -> Unit,
    currentSearchEngineSetting: String,
    onSearchEngineChange: (String) -> Unit,
    customSearchEngines: List<com.click.browser.engine.CustomSearchEngine> = emptyList(),
    // --- Browser suite (tabs, accessibility, language, downloads) ---
    onOpenTabGroups: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenDownloadSettings: () -> Unit,
    // --- Protection + Privacy & Safety (dedicated screens) ---
    protectionLevel: String,
    onOpenProtection: () -> Unit,
    onOpenPrivacySafety: () -> Unit,
    // --- Website Tools & Security hub (Prince, 29 Nov 2026: the website
    // tools that were hidden in drawer/feature pages must live in
    // Settings, in the security section, like Brave/Chrome) ---
    onOpenSiteSettingsHub: () -> Unit = {},
    onOpenPrivacyGuards: () -> Unit = {},
    onOpenSecureDns: () -> Unit = {},
    onOpenAdvancedSecurity: () -> Unit = {},
    onOpenUserscripts: () -> Unit = {},
    onOpenExtensionsFromSettings: () -> Unit = {},
    // --- Passwords & Autofill (Vivaldi parity, Prince 3 Dec 2026: these
    // screens existed but were buried inside Privacy & Security — they get
    // top-level Settings rows now) ---
    onOpenPasswordManager: () -> Unit = {},
    onOpenPaymentMethods: () -> Unit = {},
    onOpenAddresses: () -> Unit = {},
    onOpenPrivacySecurity: () -> Unit = {},
    // --- Tabs page (internal) ---
    tabSwitcherLayout: String = "grid",
    onTabSwitcherLayoutChange: (String) -> Unit = {},
    restoreTabsOnStartup: Boolean = true,
    onRestoreTabsOnStartupChange: (Boolean) -> Unit = {},
    // --- Start Page page (internal) ---
    homeNewsFeedEnabled: Boolean = true,
    onHomeNewsFeedEnabledChange: (Boolean) -> Unit = {},
    customHomepage: String = "",
    onCustomHomepageChange: (String) -> Unit = {},
    // --- Reports ---
    onOpenReports: () -> Unit,
    onOpenCatLog: () -> Unit,
    // --- Address bar position ---
    addressBarPosition: String, // "top" | "bottom"
    onAddressBarPositionChange: (String) -> Unit,
    // --- Customizable menu ---
    onCustomizeMenu: () -> Unit,
    // --- Default browser ---
    isDefaultBrowser: Boolean,
    onSetDefaultBrowser: () -> Unit,
    // --- Browsing toggles kept on the General page ---
    dataSaver: Boolean,
    onToggleDataSaver: (Boolean) -> Unit,
    currentTabEngine: BrowserTabEngine,
    backgroundAudioEnabled: Boolean,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    // --- Text scaling (accessibility) ---
    globalTextScale: Int,
    onGlobalTextScaleChange: (Int) -> Unit,
    // --- UI animations ---
    animationsEnabled: Boolean,
    onToggleAnimations: (Boolean) -> Unit,
    // --- Sharp View (full-density rendering) ---
    sharpViewEnabled: Boolean,
    onToggleSharpView: (Boolean) -> Unit,
    // --- Advance Mode intro animation ---
    advanceIntroEnabled: Boolean,
    onToggleAdvanceIntro: (Boolean) -> Unit,
    // --- AI Assistant ---
    aiApiKey: String,
    onAiApiKeyChange: (String) -> Unit,
    builtInKeyActive: Boolean = false,
    aiProvider: String,
    onAiProviderChange: (String) -> Unit,
    aiModel: String,
    onAiModelChange: (String) -> Unit,
    // --- News notifications (background alerts, opt-in) ---
    newsNotificationsEnabled: Boolean,
    onToggleNewsNotifications: (Boolean) -> Unit,
    newsTopics: Set<String>,
    onNewsTopicsChange: (Set<String>) -> Unit,
    // --- About ---
    onOpenPrivacyPolicy: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenHelpFeedback: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val dataSaverAvailability = BrowserSettingCapabilityPolicy.availability(
        BrowserSetting.DATA_SAVER, currentTabEngine
    )
    val textSizeAvailability = BrowserSettingCapabilityPolicy.availability(
        BrowserSetting.TEXT_SIZE, currentTabEngine
    )
    val sharpViewAvailability = BrowserSettingCapabilityPolicy.availability(
        BrowserSetting.SHARP_VIEW, currentTabEngine
    )

    var showAiKey by remember { mutableStateOf(false) }
    // App Icon page: the choice applied in this session; null = read the
    // live state from PackageManager when the page renders.
    var appIconChoice by remember { mutableStateOf<String?>(null) }
    // Internal page: "home" lists the sections; the other values render the
    // matching rows below. Protection / Privacy & Safety / Accessibility
    // open their own screens instead.
    var page by remember { mutableStateOf("home") }
    val goBack: () -> Unit = { if (page != "home") page = "home" else onClose() }
    androidx.activity.compose.BackHandler(onBack = goBack)

    // Gallery picker for the custom home-screen wallpaper. OpenDocument gives
    // a persistable URI permission so the wallpaper survives app restarts.
    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            onWallpaperChange(uri.toString())
        }
    }

    // ---- Row model: every row is tagged with the page it belongs to ----
    data class Row(val section: String, val content: @Composable () -> Unit)
    val rows = remember(
        theme, lightThemeVariant, autoRotateThemes, themeMode, wallpaperUri, activeMode,
        currentSearchEngineSetting, addressBarPosition,
        dataSaver, currentTabEngine, backgroundAudioEnabled,
        aiApiKey, aiProvider, aiModel, showAiKey, animationsEnabled, isDefaultBrowser, advanceIntroEnabled,
        sharpViewEnabled,
        newsNotificationsEnabled, newsTopics,
        tabSwitcherLayout, restoreTabsOnStartup, homeNewsFeedEnabled, customHomepage, appIconChoice
    ) {
        buildList {
            // ================= GENERAL =================
            add(Row("General") {
                SectionHeader("General", Icons.Default.Tune, theme)
            })
            add(Row("General") {
                CardRow(theme) {
                    Text("Default Search Engine", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Applies to the ${activeMode.display().title} profile.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    val engines = ModePersonalization.searchEngines(activeMode) +
                        customSearchEngines.map { it.name }
                    engines.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSearchEngineChange(engine) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentSearchEngineSetting == engine,
                                onClick = { onSearchEngineChange(engine) }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(engine, color = theme.onSurface, fontSize = 14.sp)
                        }
                    }
                }
            })
            add(Row("General") {
                CardRow(theme) {
                    Text("Default Browser", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (isDefaultBrowser) "Click is your default browser ✓ — links from other apps open here."
                        else "Click is not your default browser — links from other apps open elsewhere.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    // No button when already default: a button here would be a
                    // dead control. The status text above is the truth.
                    if (!isDefaultBrowser) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onSetDefaultBrowser,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Set as default")
                        }
                    }
                }
            })
            add(Row("General") {
                CardRow(theme) {
                    ToggleRow(
                        title = "Data Saver",
                        desc = dataSaverAvailability.description,
                        checked = dataSaver,
                        onCheckedChange = onToggleDataSaver,
                        theme = theme,
                        enabled = dataSaverAvailability.enabled
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "Background audio",
                        "Let web-page audio keep playing when the app is in the background",
                        backgroundAudioEnabled, onToggleBackgroundAudio, theme
                    )
                }
            })
            add(Row("General") {
                CardRow(theme) {
                    ActionRow("Tab Groups", "Named, color-coded tab collections", Icons.Default.FolderCopy, theme, onOpenTabGroups)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Language", "App language + on-device page translate", Icons.Default.Translate, theme, onOpenLanguage)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Downloads", "Download location — phone storage by default", Icons.Default.Download, theme, onOpenDownloadSettings)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow(
                        "Customize Menu",
                        "Reorder & hide items in the browser menu",
                        Icons.Default.Tune,
                        theme,
                        onCustomizeMenu
                    )
                }
            })
            // ---- AI Assistant (kept from the old settings) ----
            add(Row("General") {
                CardRow(theme) {
                    Text("AI Assistant", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Chat with a real AI using your own key, or leave it empty to use the built-in key.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = aiApiKey,
                        onValueChange = onAiApiKeyChange,
                        label = { Text("AI API Key") },
                        placeholder = { Text(if (builtInKeyActive) "optional — built-in key active" else "Paste your key here") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (showAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showAiKey = !showAiKey }) {
                                Icon(
                                    if (showAiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showAiKey) "Hide key" else "Show key"
                                )
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Provider", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    AiProviders.all().forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAiProviderChange(p.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = aiProvider == p.id, onClick = { onAiProviderChange(p.id) })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(p.displayName, color = theme.onSurface, fontSize = 14.sp)
                                Text(
                                    "Keys start with ${p.keyPrefixHint}",
                                    fontSize = 11.sp,
                                    color = theme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                    val providerInfo = AiProviders.byId(aiProvider)
                    OutlinedTextField(
                        value = aiModel,
                        onValueChange = onAiModelChange,
                        label = { Text("Model (blank = ${providerInfo.defaultModel})") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            })

            // ---- News Notifications (background alerts, opt-in) ----
            add(Row("General") {
                CardRow(theme) {
                    Text("News Notifications", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "WhatsApp-style alerts for fresh stories in your topics — even with the browser closed. Tapping an alert opens the article in a new tab.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(4.dp))
                    ToggleRow(
                        "Breaking news alerts",
                        "Off by default — enable to opt in",
                        newsNotificationsEnabled,
                        onToggleNewsNotifications,
                        theme
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Topics", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    // Multi-select topic chips (same FilterChip pattern as the theme picker).
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NewsNotifications.TOPIC_CHOICES.forEach { (name, label) ->
                            FilterChip(
                                selected = newsTopics.contains(name),
                                onClick = {
                                    val updated = if (newsTopics.contains(name)) newsTopics - name else newsTopics + name
                                    onNewsTopicsChange(updated)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Checks every ~2 hours on Wi-Fi/mobile data. Battery-friendly: no exact alarms, no background service — checks are skipped when the battery is low.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                }
            })

            // ================= APPEARANCE =================
            add(Row("Appearance") {
                SectionHeader("Appearance", Icons.Default.Palette, theme)
            })
            add(Row("Appearance") {
                CardRow(theme) {
                    Text("Appearance", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Theme applies to the app in every profile. Each mode keeps its own colours in light and dark.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Theme", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeController.MODE_LIGHT,
                            ThemeController.MODE_DARK,
                            ThemeController.MODE_AUTO
                        ).forEach { mode ->
                            FilterChip(
                                selected = ThemeController.normalize(themeMode) == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(ThemeController.displayName(mode), fontSize = 12.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Palette (light theme)", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LightThemeVariant.values().toList().chunked(2).forEach { variants ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                variants.forEach { variant ->
                                    FilterChip(
                                        selected = lightThemeVariant == variant,
                                        onClick = { onLightThemeVariantChange(variant) },
                                        label = { Text(variant.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "Rotate theme on launch",
                        "Advance to the next light palette each time Click launches",
                        autoRotateThemes,
                        onToggleAutoRotateThemes,
                        theme
                    )
                }
            })
            add(Row("Appearance") {
                CardRow(theme) {
                    Text("Text Size (Global Default)", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (textSizeAvailability.enabled) {
                            "Default text size for every website — override per site from the Text Size menu. Applies on next page load."
                        } else {
                            textSizeAvailability.description
                        },
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "$globalTextScale%",
                            color = theme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.width(64.dp)
                        )
                        Slider(
                            value = globalTextScale.toFloat(),
                            onValueChange = { onGlobalTextScaleChange(it.toInt()) },
                            valueRange = 50f..300f,
                            steps = 24,
                            enabled = textSizeAvailability.enabled,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            })
            add(Row("Appearance") {
                CardRow(theme) {
                    Text("Home Wallpaper", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (wallpaperUri == null) "No custom wallpaper — using the mode theme background."
                        else "Custom wallpaper set.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { wallpaperPicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick image")
                        }
                        if (wallpaperUri != null) {
                            OutlinedButton(
                                onClick = { onWallpaperChange(null) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }
            })
            add(Row("Appearance") {
                CardRow(theme) {
                    ToggleRow(
                        "UI Animations",
                        "Tab close & page transition effects",
                        animationsEnabled, onToggleAnimations, theme
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "Advance intro animation",
                        "5-second intro when entering Advance mode (tap skips)",
                        advanceIntroEnabled, onToggleAdvanceIntro, theme
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        title = "Sharp View",
                        desc = if (sharpViewAvailability.enabled) {
                            "Full-density page rendering for crisp text & images (applies on next page load)"
                        } else {
                            sharpViewAvailability.description
                        },
                        checked = sharpViewEnabled,
                        onCheckedChange = onToggleSharpView,
                        theme = theme,
                        enabled = sharpViewAvailability.enabled
                    )
                }
            })
            // ---- Address bar position ----
            add(Row("Appearance") {
                CardRow(theme) {
                    Text("Address Bar Position", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Move the URL bar to the top or bottom of the screen — works in all 4 modes.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = addressBarPosition == "top",
                            onClick = { onAddressBarPositionChange("top") },
                            label = { Text("⬆️ Top") }
                        )
                        FilterChip(
                            selected = addressBarPosition == "bottom",
                            onClick = { onAddressBarPositionChange("bottom") },
                            label = { Text("⬇️ Bottom") }
                        )
                    }
                }
            })

            // ================= TABS =================
            add(Row("Tabs") {
                SectionHeader("Tabs", Icons.Default.Tab, theme)
            })
            add(Row("Tabs") {
                CardRow(theme) {
                    Text("Tab switcher layout", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "How open tabs are shown in the tab switcher.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tabSwitcherLayout != "list",
                            onClick = { onTabSwitcherLayoutChange("grid") },
                            label = { Text("Grid") }
                        )
                        FilterChip(
                            selected = tabSwitcherLayout == "list",
                            onClick = { onTabSwitcherLayoutChange("list") },
                            label = { Text("List") }
                        )
                    }
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "Tab animations",
                        "Animated transitions in the tab switcher",
                        animationsEnabled, onToggleAnimations, theme
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "Restore tabs on startup",
                        "Reopen the tabs from your last session when Click starts. Off = start fresh with just the home tab",
                        restoreTabsOnStartup, onRestoreTabsOnStartupChange, theme
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Tab Groups", "Named, color-coded tab collections", Icons.Default.FolderCopy, theme, onOpenTabGroups)
                }
            })

            // ================= START PAGE =================
            add(Row("Start Page") {
                SectionHeader("Start Page", Icons.Default.Home, theme)
            })
            add(Row("Start Page") {
                CardRow(theme) {
                    ToggleRow(
                        "News feed",
                        "Show news stories on the home page",
                        homeNewsFeedEnabled, onHomeNewsFeedEnabledChange, theme
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow(
                        "Home wallpaper",
                        "Pick a background image for the home page",
                        Icons.Default.Image, theme
                    ) { page = "Appearance" }
                }
            })
            add(Row("Start Page") {
                CardRow(theme) {
                    Text("Custom homepage", color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "New tabs open this page instead of the Click home page. Leave blank for the Click home page.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    var homeText by remember(customHomepage) { mutableStateOf(customHomepage) }
                    OutlinedTextField(
                        value = homeText,
                        onValueChange = { homeText = it },
                        label = { Text("Homepage URL (blank = Click home)") },
                        placeholder = { Text("e.g. https://example.com") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onCustomHomepageChange(homeText.trim()) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = homeText.trim() != customHomepage
                    ) {
                        Text("Save homepage")
                    }
                }
            })

            // ================= APP ICON =================
            add(Row("App Icon") {
                SectionHeader("App Icon", Icons.Default.Apps, theme)
            })
            add(Row("App Icon") {
                CardRow(theme) {
                    Text(
                        "Choose the icon Click shows on your home screen. The change applies right away — some launchers refresh it within a few seconds.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    val currentIconId = appIconChoice
                        ?: com.click.browser.engine.AppIconManager.currentChoice(context).id
                    // setComponentEnabledSetting is a PackageManager binder
                    // call — run it off the UI thread (Kilo, PR #282).
                    val iconScope = rememberCoroutineScope()
                    fun pickIcon(choice: com.click.browser.engine.AppIconManager.IconChoice) {
                        if (choice.id != currentIconId) {
                            iconScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                // Selection updates only after the switch
                                // actually succeeds — a failed PackageManager
                                // call must not leave the UI claiming an icon
                                // that was never applied (Kilo, PR #282).
                                try {
                                    com.click.browser.engine.AppIconManager.apply(context, choice)
                                    appIconChoice = choice.id
                                } catch (_: Exception) { }
                            }
                        }
                    }
                    com.click.browser.engine.AppIconManager.CHOICES.forEach { choice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickIcon(choice) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(choice.swatch)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(choice.label, color = theme.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            RadioButton(
                                selected = currentIconId == choice.id,
                                onClick = { pickIcon(choice) }
                            )
                        }
                    }
                }
            })

            // ================= MODES =================
            add(Row("Modes") {
                SectionHeader("Modes", Icons.Default.Apps, theme)
            })
            add(Row("Modes") {
                CardRow(theme) {
                    Text(
                        "Each profile has separate WebView cookies/cache. Simple, Developer and Power share app-level history, bookmarks and passwords; Advance also isolates app data. Switching restarts into that profile.",
                        fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    BrowserMode.values().forEach { mode ->
                        val isActive = mode == activeMode
                                Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) theme.primary.copy(alpha = 0.12f)
                                else theme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        mode.display().title +
                                            if (isActive) " • active" else "",
                                        color = theme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    if (!isActive) {
                                        TextButton(onClick = { onModeChange(mode) }) {
                                            Text("Switch")
                                        }
                                    }
                                }
                                Text(
                                    "Theme: ${lightThemeVariant.label}",
                                    fontSize = 11.sp,
                                    color = theme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            })

            // ================= ACCOUNT & SYNC =================
            add(Row("Account & Sync") {
                SectionHeader("Account & Sync", Icons.Default.AccountCircle, theme)
            })
            add(Row("Account & Sync") {
                CardRow(theme) {
                    var account by remember {
                        mutableStateOf<ClickAccount?>(null)
                    }
                    var accountLoading by remember { mutableStateOf(true) }
                    var accountError by remember { mutableStateOf<String?>(null) }
                    val accountScope = rememberCoroutineScope()
                    val signInLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        accountScope.launch {
                            accountLoading = true
                            accountError = null
                            try {
                                if (result.data != null) {
                                    val signed = ClickAccountManager
                                        .handleSignInResult(context, result.data)
                                    if (signed == null) {
                                        accountError = "Sign-in cancelled"
                                    } else {
                                        account = signed
                                    }
                                }
                            } catch (e: Exception) {
                                accountError = "Sign-in failed: " +
                                    (e.message ?: "unknown error").take(100)
                            }
                            accountLoading = false
                        }
                    }
                    LaunchedEffect(Unit) {
                        account = try {
                            ClickAccountManager.cachedAccount(context)
                        } catch (_: Exception) { null }
                        accountLoading = false
                    }
                    Text(
                        "Sign in with your Google account to personalize Click. " +
                            "Sign-in happens on your device via Google — Click has no servers.",
                        fontSize = 12.sp, color = theme.onSurface.copy(alpha = 0.65f)
                    )
                    Spacer(Modifier.height(10.dp))
                    when {
                        accountLoading -> Text(
                            "Checking account…",
                            fontSize = 13.sp,
                            color = theme.onSurface.copy(alpha = 0.6f)
                        )
                        account != null -> {
                            val currentAccount = account!!
                            Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    currentAccount.name ?: "Google user",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = theme.onSurface
                                )
                                Text(
                                    currentAccount.email ?: "",
                                    fontSize = 12.sp,
                                    color = theme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                            OutlinedButton(onClick = {
                                accountScope.launch {
                                    try {
                                        ClickAccountManager
                                            .signOut(context)
                                        account = null
                                    } catch (e: Exception) {
                                        accountError = "Sign-out failed: " +
                                            (e.message ?: "unknown error").take(100)
                                    }
                                }
                            }) { Text("Sign out") }
                            }
                        }
                        else -> Button(
                            onClick = {
                                accountError = null
                                signInLauncher.launch(
                                    ClickAccountManager
                                        .signInIntent(context)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Sign in with Google") }
                    }
                    if (accountError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            accountError!!,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(
                        color = theme.onSurface.copy(alpha = 0.1f),
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    Text(
                        "Sync",
                        color = theme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        "Bookmarks, history and saved passwords stay on this device — " +
                            "Click has no cloud sync yet, so there is nothing to pair or " +
                            "upload. Your Google sign-in only personalizes this device.",
                        fontSize = 12.sp, color = theme.onSurface.copy(alpha = 0.65f)
                    )
                }
            })

            // ================= NOTIFICATIONS =================
            add(Row("Notifications") {
                SectionHeader("Notifications", Icons.Default.Notifications, theme)
            })
            add(Row("Notifications") {
                CardRow(theme) {
                    var systemAllowed by remember {
                        mutableStateOf(
                            androidx.core.app.NotificationManagerCompat
                                .from(context).areNotificationsEnabled()
                        )
                    }
                    var downloadNotifs: Boolean by remember { mutableStateOf(true) }
                    var downloadNotifsLoaded by remember { mutableStateOf(false) }
                    var downloadNotifsError by remember { mutableStateOf<String?>(null) }
                    val notifScope = rememberCoroutineScope()
                    LaunchedEffect(Unit) {
                        systemAllowed = androidx.core.app.NotificationManagerCompat
                            .from(context).areNotificationsEnabled()
                        try {
                            val loadedNotifs = com.click.browser.engine.DownloadSettings
                                .notificationsEnabledOrNull(context)
                            if (loadedNotifs == null) {
                                downloadNotifsError = "Failed to load download notification setting: unknown error"
                            } else {
                                downloadNotifs = loadedNotifs ?: true
                                downloadNotifsLoaded = true
                            }
                        } catch (e: Exception) {
                            downloadNotifsError = "Failed to load download notification setting: " +
                                (e.message ?: "unknown error").take(100)
                        }
                    }
                    val lifecycle = (context as? androidx.activity.ComponentActivity)?.lifecycle
                    DisposableEffect(lifecycle) {
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                systemAllowed = androidx.core.app.NotificationManagerCompat
                                    .from(context).areNotificationsEnabled()
                            }
                        }
                        lifecycle?.addObserver(observer)
                        onDispose { lifecycle?.removeObserver(observer) }
                    }
                    Text(
                        "System notifications",
                        color = theme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        if (systemAllowed) {
                            "Allowed — Click can post download, news and update alerts."
                        } else {
                            "Blocked by Android — download progress, news and update " +
                                "alerts will not appear."
                        },
                        fontSize = 12.sp, color = theme.onSurface.copy(alpha = 0.65f)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(
                                        android.provider.Settings
                                            .ACTION_APP_NOTIFICATION_SETTINGS
                                    ).putExtra(
                                        android.provider.Settings.EXTRA_APP_PACKAGE,
                                        context.packageName
                                    )
                                )
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_SETTINGS)
                                    )
                                } catch (_: Exception) { }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Android notification settings") }
                    HorizontalDivider(
                        color = theme.onSurface.copy(alpha = 0.1f),
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    ToggleRow(
                        "Download notifications",
                        "Progress with Pause, Resume and Cancel, plus a finish alert",
                        downloadNotifs,
                        { on ->
                            val previous = downloadNotifs
                            downloadNotifs = on
                            downloadNotifsError = null
                            notifScope.launch {
                                try {
                                    val success = com.click.browser.engine.DownloadSettings
                                        .setNotificationsEnabled(context, on)
                                    if (!success) {
                                        downloadNotifs = previous
                                        downloadNotifsError = "Failed to save download notification setting."
                                    }
                                } catch (e: Exception) {
                                    downloadNotifs = previous
                                    downloadNotifsError = "Failed to save download notification setting: " +
                                        (e.message ?: "unknown error").take(100)
                                }
                            }
                        },
                        theme,
                        enabled = downloadNotifsLoaded
                    )
                    if (downloadNotifsError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            downloadNotifsError!!,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ToggleRow(
                        "News notifications",
                        "Background alerts for fresh stories in your topics (General → topics)",
                        newsNotificationsEnabled, onToggleNewsNotifications, theme
                    )
                }
            })

            // ================= LINKS =================
            add(Row("Links") {
                SectionHeader("Links", Icons.Default.Link, theme)
            })
            add(Row("Links") {
                CardRow(theme) {
                    var linksMode by remember {
                        mutableStateOf(
                            com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode.ASK
                        )
                    }
                    var linksLoaded by remember { mutableStateOf(false) }
                    var linksError by remember { mutableStateOf<String?>(null) }
                    val linksScope = rememberCoroutineScope()
                    LaunchedEffect(Unit) {
                        try {
                            val prefs = context.dataStore.data.first()
                            linksMode = com.click.browser.engine.BrowserSettingsPolicy
                                .normalizeOpenLinksMode(
                                    prefs[com.click.browser.engine.AppSettings.OPEN_LINKS_MODE]
                                )
                            linksLoaded = true
                        } catch (e: Exception) {
                            linksError = "Failed to load link setting: " +
                                (e.message ?: "unknown error").take(100)
                        }
                    }
                    Text(
                        "Open links in apps",
                        color = theme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        "When a page sends you to another app (for example a " +
                            "\"continue in app\" sign-in step), what should Click do? " +
                            "Ordinary web pages always stay in Click.",
                        fontSize = 12.sp, color = theme.onSurface.copy(alpha = 0.65f)
                    )
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode.ASK to
                            ("Ask first" to "Open at once when you tap; ask when a page redirects on its own"),
                        com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode.OPEN to
                            ("Open directly" to "Always hand the link to the other app"),
                        com.click.browser.engine.BrowserSettingsPolicy.OpenLinksMode.NEVER to
                            ("Never" to "Stay in Click; load the web fallback when the link has one")
                    ).forEach { (mode, labels) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = linksLoaded) {
                                    val previous = linksMode
                                    linksMode = mode
                                    linksError = null
                                    linksScope.launch {
                                        try {
                                            context.dataStore.edit { prefs ->
                                                prefs[com.click.browser.engine.AppSettings.OPEN_LINKS_MODE] =
                                                    com.click.browser.engine.BrowserSettingsPolicy
                                                        .openLinksModeValue(mode)
                                            }
                                        } catch (e: Exception) {
                                            linksMode = previous
                                            linksError = "Failed to save link setting: " +
                                                (e.message ?: "unknown error").take(100)
                                        }
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = linksMode == mode,
                                onClick = null,
                                enabled = linksLoaded
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(labels.first, color = theme.onSurface, fontSize = 14.sp)
                                Text(
                                    labels.second,
                                    color = theme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    if (linksError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            linksError!!,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            })

            // ================= UPDATES =================
            add(Row("Updates") {
                SectionHeader("Updates", Icons.Default.SystemUpdate, theme)
            })
            add(Row("Updates") {
                CardRow(theme) {
                    var autoCheck by remember { mutableStateOf(true) }
                    var updateLoaded by remember { mutableStateOf(false) }
                    var updateError by remember { mutableStateOf<String?>(null) }
                    val updateScope = rememberCoroutineScope()
                    LaunchedEffect(Unit) {
                        try {
                            val prefs = context.dataStore.data.first()
                            autoCheck = prefs[
                                com.click.browser.engine.AppSettings.UPDATE_AUTO_CHECK
                            ] != false
                            updateLoaded = true
                        } catch (e: Exception) {
                            updateError = "Failed to load update setting: " +
                                (e.message ?: "unknown error").take(100)
                        }
                    }
                    InfoLine(
                        "App version",
                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        theme
                    )
                    Spacer(Modifier.height(6.dp))
                    ToggleRow(
                        "Check for updates automatically",
                        "Once a day on app start, through Google Play. " +
                            "You choose when to install.",
                        autoCheck,
                        { on ->
                            val previous = autoCheck
                            autoCheck = on
                            updateError = null
                            updateScope.launch {
                                try {
                                    context.dataStore.edit { prefs ->
                                        prefs[com.click.browser.engine.AppSettings.UPDATE_AUTO_CHECK] = on
                                    }
                                } catch (e: Exception) {
                                    autoCheck = previous
                                    updateError = "Failed to save update setting: " +
                                        (e.message ?: "unknown error").take(100)
                                }
                            }
                        },
                        theme,
                        enabled = updateLoaded
                    )
                    if (updateError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            updateError!!,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val activity = context as? android.app.Activity
                            if (activity == null) {
                                SafetyCheck.openPlayListing(context)
                            } else {
                                com.click.browser.engine.AppUpdateChecker
                                    .manualCheck(activity) { message ->
                                        android.widget.Toast.makeText(
                                            context, message,
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                            }
                        },
                        enabled = updateLoaded,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Check for updates now") }
                }
            })
            // ================= ABOUT =================
            add(Row("About") {
                SectionHeader("About", Icons.Default.Info, theme)
            })
            add(Row("About") {
                CardRow(theme) {
                    InfoLine("App version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", theme)
                    InfoLine("Browser profiles", "Android System WebView · 4 data profiles", theme)
                    InfoLine("Feature details", "See click://version", theme)
                    InfoLine("Developer", "TEAM PK AI", theme)
                }
            })
            add(Row("About") {
                CardRow(theme) {
                    ActionRow(
                        "Check for updates",
                        "Official Google Play update check — also checked automatically once a day",
                        Icons.Default.Refresh,
                        theme
                    ) {
                        val activity = context as? android.app.Activity
                        if (activity == null) {
                            SafetyCheck.openPlayListing(context)
                        } else {
                            com.click.browser.engine.AppUpdateChecker.manualCheck(activity) { message ->
                                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow(
                        "Open-source licenses",
                        "Click's MIT license and third-party project notices",
                        Icons.Default.Description,
                        theme,
                        onOpenLicenses
                    )
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Privacy Policy", "How Click handles your data", Icons.Default.Description, theme, onOpenPrivacyPolicy)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Help & Feedback", "FAQs + email the developer", Icons.Default.Help, theme, onOpenHelpFeedback)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Reports", "Crash & OOM reports, feedback, bug reports", Icons.Default.BugReport, theme, onOpenReports)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("CatLog — local diagnostics", "Profile-switch and renderer events from Click only", Icons.Default.BugReport, theme, onOpenCatLog)
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Rate Click", "Rate us on Google Play", Icons.Default.Star, theme) {
                        try {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("market://details?id=$PLAY_STORE_PACKAGE")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://play.google.com/store/apps/details?id=$PLAY_STORE_PACKAGE")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                    HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                    ActionRow("Share Click", "Tell a friend about Click Browser", Icons.Default.Share, theme) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Try Click Browser — 4 isolated modes, ad blocker & AI chat: " +
                                    "https://play.google.com/store/apps/details?id=$PLAY_STORE_PACKAGE"
                            )
                        }
                        context.startActivity(Intent.createChooser(send, "Share Click Browser"))
                    }
                }
            })
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (page == "home") "Settings" else page, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = goBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = theme.background,
                    titleContentColor = theme.onSurface
                )
            )
        },
        containerColor = theme.background
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (page == "home") {
                item {
                    CardRow(theme) {
                        ActionRow(
                            "General",
                            "Search engine, default browser, AI assistant, downloads",
                            Icons.Default.Tune,
                            theme
                        ) { page = "General" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Protection",
                            "Trackers & ads blocking — currently ${ProtectionPolicy.levelLabel(protectionLevel)}",
                            Icons.Default.Shield,
                            theme,
                            onOpenProtection
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Privacy & Safety",
                            "Safe Browsing, clear browsing data, Do Not Track, site settings",
                            Icons.Default.VerifiedUser,
                            theme,
                            onOpenPrivacySafety
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Appearance",
                            "Theme, text size, wallpaper, address bar",
                            Icons.Default.Palette,
                            theme
                        ) { page = "Appearance" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Tabs",
                            "Tab switcher layout, animations, restore on startup",
                            Icons.Default.Tab,
                            theme
                        ) { page = "Tabs" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Start Page",
                            "News feed, custom homepage, wallpaper",
                            Icons.Default.Home,
                            theme
                        ) { page = "Start Page" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "App Icon",
                            "Choose Click's home-screen icon",
                            Icons.Default.Apps,
                            theme
                        ) { page = "App Icon" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Modes",
                            "Switch between your browser profiles",
                            Icons.Default.Apps,
                            theme
                        ) { page = "Modes" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Accessibility",
                            "Force zoom, reader mode, reduced motion",
                            Icons.Default.Accessibility,
                            theme,
                            onOpenAccessibility
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "About",
                            "Version, licenses, privacy policy, help",
                            Icons.Default.Info,
                            theme
                        ) { page = "About" }
                    }
                }
                item {
                    SectionHeader("Passwords & Autofill", Icons.Default.Key, theme)
                }
                item {
                    CardRow(theme) {
                        ActionRow(
                            "Passwords",
                            "Saved logins — opens after device unlock",
                            Icons.Default.Key,
                            theme,
                            onOpenPasswordManager
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Payment Methods",
                            "Cards stored encrypted on this device",
                            Icons.Default.CreditCard,
                            theme,
                            onOpenPaymentMethods
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Addresses",
                            "Saved addresses for checkout and contact forms",
                            Icons.Default.LocationOn,
                            theme,
                            onOpenAddresses
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Autofill",
                            "Fill logins, addresses and cards on web forms",
                            Icons.Default.AutoAwesome,
                            theme,
                            onOpenPrivacySecurity
                        )
                    }
                }
                item {
                    SectionHeader("Website Tools & Security", Icons.Default.Security, theme)
                }
                item {
                    CardRow(theme) {
                        ActionRow(
                            "Site Settings",
                            "Permissions, JavaScript, desktop site and per-site choices",
                            Icons.Default.Public,
                            theme,
                            onOpenSiteSettingsHub
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Privacy Guards",
                            "Block WebRTC and run the WebRTC leak test",
                            Icons.Default.Security,
                            theme,
                            onOpenPrivacyGuards
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Secure DNS",
                            "DNS-over-HTTPS provider, strict DNS and V9 Shield",
                            Icons.Default.Dns,
                            theme,
                            onOpenSecureDns
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Advanced Security",
                            "App integrity and safety checks",
                            Icons.Default.Lock,
                            theme,
                            onOpenAdvancedSecurity
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Userscripts",
                            "Install, enable and manage userscripts",
                            Icons.Default.Code,
                            theme,
                            onOpenUserscripts
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Extensions",
                            "Installed add-ons, their actions and options",
                            Icons.Default.Extension,
                            theme,
                            onOpenExtensionsFromSettings
                        )
                    }
                }
                item {
                    SectionHeader("Browser", Icons.Default.Public, theme)
                }
                item {
                    CardRow(theme) {
                        ActionRow(
                            "Account & Sync",
                            "Google sign-in on this device; data stays on device",
                            Icons.Default.AccountCircle,
                            theme
                        ) { page = "Account & Sync" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Notifications",
                            "System permission, download and news alerts",
                            Icons.Default.Notifications,
                            theme
                        ) { page = "Notifications" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Downloads",
                            "Location, delete behaviour, external app",
                            Icons.Default.Download,
                            theme,
                            onOpenDownloadSettings
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Language",
                            "App language",
                            Icons.Default.Language,
                            theme,
                            onOpenLanguage
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Translations",
                            "On-device page translate",
                            Icons.Default.Translate,
                            theme,
                            onOpenLanguage
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Private Browsing",
                            "Lock private tabs, clear data on exit",
                            Icons.Default.VisibilityOff,
                            theme,
                            onOpenPrivacySafety
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "HTTPS-Only Mode",
                            "Upgrade or block plain-http pages",
                            Icons.Default.Https,
                            theme,
                            onOpenProtection
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Enhanced Tracking Protection",
                            "Trackers & ads blocking level",
                            Icons.Default.Shield,
                            theme,
                            onOpenProtection
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Delete Browsing Data",
                            "Cookies, cache and history",
                            Icons.Default.Delete,
                            theme,
                            onOpenPrivacySafety
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Links",
                            "Open links in other apps — ask, open or never",
                            Icons.Default.Link,
                            theme
                        ) { page = "Links" }
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Extensions",
                            "Installed add-ons, including uBlock Origin",
                            Icons.Default.Extension,
                            theme,
                            onOpenExtensionsFromSettings
                        )
                        HorizontalDivider(color = theme.onSurface.copy(alpha = 0.1f))
                        ActionRow(
                            "Updates",
                            "Version and Google Play update checks",
                            Icons.Default.SystemUpdate,
                            theme
                        ) { page = "Updates" }
                    }
                }
            } else {
                val visibleRows = rows.filter { it.section == page }
                items(visibleRows.size) { i -> visibleRows[i].content() }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector, theme: ModeTheme) {
    val iconContainer by animateColorAsState(
        targetValue = theme.primary.copy(alpha = 0.10f),
        animationSpec = tween(180),
        label = "settingsSectionIcon"
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = theme.primary)
    }
}

@Composable
private fun CardRow(theme: ModeTheme, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.08f)),
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.animateContentSize().padding(16.dp), content = content)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    theme: ModeTheme,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = theme.onSurface.copy(alpha = if (enabled) 1f else 0.62f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                desc,
                fontSize = 11.sp,
                color = theme.onSurface.copy(alpha = if (enabled) 0.6f else 0.55f)
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ActionRow(
    title: String,
    desc: String,
    icon: ImageVector,
    theme: ModeTheme,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(theme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(desc, fontSize = 11.sp, color = theme.onSurface.copy(alpha = 0.6f))
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String, theme: ModeTheme) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = theme.onSurface.copy(alpha = 0.6f), fontSize = 13.sp)
        Text(value, color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
