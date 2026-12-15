package com.click.browser.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.BrowserMode
import com.click.browser.engine.ClosedTab
import com.click.browser.engine.MenuCustomization
import com.click.browser.engine.ModeTheme

/**
 * Chrome/Mises-style browser menu (bottom sheet).
 *
 * Every item actually works — no dead buttons.
 *
 * Menu contents come from [visibleItems] (user-customizable order +
 * visibility via "Customize menu" in Settings). Callbacks stay 1:1 with
 * the menu items so nothing ever renders without a working action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    theme: ModeTheme,
    mode: BrowserMode,
    isDesktopForSite: Boolean,
    hasCurrentPage: Boolean,
    isPageLoading: Boolean,
    canReload: Boolean,
    onReload: () -> Unit,
    onStopLoading: () -> Unit,
    visibleItems: List<MenuCustomization.MenuItemId> =
        MenuCustomization.effectiveVisibleItems(
            MenuCustomization.DEFAULT_ORDER,
            emptySet()
        ),
    onHome: () -> Unit,
    onOpenFeaturesDrawer: () -> Unit = {},
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onOpenTabSwitcher: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onDownloads: () -> Unit,
    onPlaylist: () -> Unit,
    onStreamPlayer: () -> Unit,
    onBookmarks: () -> Unit,
    onAddBookmark: () -> Unit,
    onGames: () -> Unit,
    onRecentTabs: () -> Unit,
    onShare: () -> Unit,
    onOpenInApp: () -> Unit = {},
    onUserscripts: () -> Unit = {},
    onExtensions: () -> Unit = {},
    onFindInPage: () -> Unit,
    onTranslate: () -> Unit,
    onToggleDesktopSite: () -> Unit,
    onSiteSettings: () -> Unit = {},
    onVpn: () -> Unit = {},
    onSettings: () -> Unit,
    onCustomizeMenu: () -> Unit,
    // IronFox-style top action row + quit (Prince, 15 Dec 2026). Defaults
    // keep older call sites compiling; MainActivity passes the real state.
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBack: () -> Unit = {},
    onForward: () -> Unit = {},
    /**
     * Working (enabled, not policy-blocked) extension count.
     * null = unknown/not loaded or failed, 0 = loaded none working.
     */
    extensionsWorkingCount: Int? = null,
    /**
     * Whether extensions are applicable to the current tab: false in
     * private/WebView tabs where Gecko add-ons cannot run.
     */
    extensionsApplicable: Boolean = true,
    onQuit: () -> Unit = {},
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
            .padding(bottom = 24.dp)
        ) {
            item(key = "actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MenuAction(theme, Icons.AutoMirrored.Filled.ArrowBack, "Back", canGoBack, onBack)
                    MenuAction(theme, Icons.AutoMirrored.Filled.ArrowForward, "Forward", canGoForward, onForward)
                    MenuAction(theme, Icons.Default.Share, "Share", hasCurrentPage, onShare)
                    MenuAction(
                        theme,
                        if (isPageLoading) Icons.Default.Close else Icons.Default.Refresh,
                        if (isPageLoading) "Stop" else "Refresh",
                        isPageLoading || canReload,
                        if (isPageLoading) onStopLoading else onReload
                    )
                }
                MenuDivider(theme)
            }
            item(key = "home") {
                MenuRow(
                    theme = theme,
                    icon = Icons.Default.Home,
                    label = "Home",
                    onClick = onHome
                )
            }
            item(key = "features") {
                // The features drawer must be reachable from a web page too
                // (Prince, 2026-12-03): its button lives on the home top
                // bar, so without this row the drawer — and every feature
                // in it — was unreachable while browsing. Deliberately a
                // permanent fixture like the Home row above, NOT a
                // MenuCustomization item: letting it be hidden would
                // recreate the unreachable-drawer bug this row fixes.
                MenuRow(
                    theme = theme,
                    icon = Icons.Default.Apps,
                    label = "All Features",
                    onClick = onOpenFeaturesDrawer
                )
            }
            val items = MenuCustomization.filterItemsForMode(
                visibleItems.ifEmpty { MenuCustomization.DEFAULT_ORDER },
                mode
            )
            items.forEach { id ->
                item(key = id.name) {
                    when (id) {
                        MenuCustomization.MenuItemId.NEW_TAB -> MenuRow(
                            theme = theme, icon = Icons.Default.Add,
                            label = "New tab", onClick = onNewTab
                        )
                        MenuCustomization.MenuItemId.NEW_PRIVATE_TAB -> MenuRow(
                            theme = theme, icon = Icons.Default.Security,
                            label = "New Private tab", onClick = onNewPrivateTab
                        )
                        MenuCustomization.MenuItemId.TABS -> MenuRow(
                            theme = theme, icon = Icons.Default.FilterNone,
                            label = "Tabs", onClick = onOpenTabSwitcher
                        )
                        MenuCustomization.MenuItemId.RELOAD -> {
                            if (hasCurrentPage) MenuRow(
                                theme = theme,
                                icon = if (isPageLoading) Icons.Default.Close else Icons.Default.Refresh,
                                label = when {
                                    isPageLoading -> "Stop loading"
                                    canReload -> "Reload"
                                    else -> "Can't safely reload. Go back or enter an address."
                                },
                                enabled = isPageLoading || canReload,
                                onClick = if (isPageLoading) onStopLoading else onReload
                            )
                        }
                        MenuCustomization.MenuItemId.HISTORY -> {
                            MenuDivider(theme)
                            MenuRow(
                                theme = theme, icon = Icons.Default.History,
                                label = "History", onClick = onHistory
                            )
                        }
                        MenuCustomization.MenuItemId.DELETE_DATA -> MenuRow(
                            theme = theme, icon = Icons.Default.Delete,
                            label = "Delete browsing data", onClick = onDeleteBrowsingData
                        )
                        MenuCustomization.MenuItemId.DOWNLOADS -> {
                            MenuDivider(theme)
                            MenuRow(
                                theme = theme, icon = Icons.Default.Download,
                                label = "Downloads", onClick = onDownloads
                            )
                        }
                        MenuCustomization.MenuItemId.PLAYLIST -> MenuRow(
                            theme = theme, icon = Icons.Default.QueueMusic,
                            label = "Playlist", onClick = onPlaylist
                        )
                        MenuCustomization.MenuItemId.STREAM_PLAYER -> MenuRow(
                            theme = theme, icon = Icons.Default.LiveTv,
                            label = "Live Stream", onClick = onStreamPlayer
                        )
                        MenuCustomization.MenuItemId.ADD_BOOKMARK -> MenuRow(
                            theme = theme, icon = Icons.Default.Bookmark,
                            label = "Add bookmark", onClick = onAddBookmark
                        )
                        MenuCustomization.MenuItemId.BOOKMARKS -> MenuRow(
                            theme = theme, icon = Icons.Default.Bookmark,
                            label = "Bookmarks", onClick = onBookmarks
                        )
                        MenuCustomization.MenuItemId.GAMES -> MenuRow(
                            theme = theme, icon = Icons.Default.SportsEsports,
                            label = "Games", onClick = onGames
                        )
                        MenuCustomization.MenuItemId.RECENT_TABS -> MenuRow(
                            theme = theme, icon = Icons.Default.Restore,
                            label = "Recent tabs", onClick = onRecentTabs
                        )
                        MenuCustomization.MenuItemId.SHARE -> {
                            MenuDivider(theme)
                            MenuRow(
                                theme = theme, icon = Icons.Default.Share,
                                label = "Share…", enabled = hasCurrentPage, onClick = onShare
                            )
                        }
                        MenuCustomization.MenuItemId.OPEN_IN_APP -> MenuRow(
                            theme = theme, icon = Icons.Default.OpenInNew,
                            label = "Open in app", onClick = onOpenInApp
                        )
                        MenuCustomization.MenuItemId.USERSCRIPTS -> MenuRow(
                            theme = theme, icon = Icons.Default.Code,
                            label = "Userscripts", onClick = onUserscripts
                        )
                        MenuCustomization.MenuItemId.EXTENSIONS -> MenuRow(
                            theme = theme, icon = Icons.Default.Extension,
                            label = "Extensions",
                            trailing = if (!extensionsApplicable) {
                                {
                                    Text(
                                        "Gecko tabs only",
                                        fontSize = 13.sp,
                                        color = theme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            } else if (extensionsWorkingCount != null) {
                                val count = extensionsWorkingCount
                                {
                                    Text(
                                        "$count working",
                                        fontSize = 13.sp,
                                        color = theme.onSurface.copy(alpha = 0.6f),
                                        modifier = Modifier.semantics {
                                            contentDescription = "$count extensions working"
                                        }
                                    )
                                }
                            } else null,
                            onClick = onExtensions
                        )
                        MenuCustomization.MenuItemId.FIND_IN_PAGE -> MenuRow(
                            theme = theme, icon = Icons.Default.Search,
                            label = "Find in page", onClick = onFindInPage
                        )
                        MenuCustomization.MenuItemId.TRANSLATE -> MenuRow(
                            theme = theme, icon = Icons.Default.Translate,
                            label = "Translate", onClick = onTranslate
                        )
                        MenuCustomization.MenuItemId.DESKTOP_SITE -> MenuRow(
                            theme = theme, icon = Icons.Default.DesktopWindows,
                            label = "Wide layout",
                            trailing = {
                                Switch(
                                    checked = isDesktopForSite,
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(checkedThumbColor = theme.primary)
                                )
                            },
                            onClick = onToggleDesktopSite
                        )
                        MenuCustomization.MenuItemId.SITE_SETTINGS -> MenuRow(
                            theme = theme, icon = Icons.Default.Shield,
                            label = "Site settings", onClick = onSiteSettings
                        )
                        MenuCustomization.MenuItemId.VPN -> MenuRow(
                            theme = theme, icon = Icons.Default.VpnKey,
                            label = "Click VPN", onClick = onVpn
                        )
                        MenuCustomization.MenuItemId.SETTINGS -> {
                            MenuDivider(theme)
                            MenuRow(
                                theme = theme, icon = Icons.Default.Settings,
                                label = "Settings", onClick = onSettings
                            )
                        }
                    }
                }
            }
            // "Customize menu" entry — always present at the end.
            item(key = "customize_menu") {
                MenuDivider(theme)
                MenuRow(
                    theme = theme,
                    icon = Icons.Default.Tune,
                    label = "Customize menu",
                    onClick = onCustomizeMenu
                )
            }
            item(key = "quit") {
                MenuRow(
                    theme = theme,
                    icon = Icons.Default.ExitToApp,
                    label = "Quit Click",
                    onClick = onQuit
                )
            }
        }
    }
}

@Composable
private fun MenuAction(
    theme: ModeTheme,
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = theme.onSurface.copy(alpha = if (enabled) 0.85f else 0.3f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            label,
            fontSize = 12.sp,
            color = theme.onSurface.copy(alpha = if (enabled) 0.85f else 0.35f)
        )
    }
}

@Composable
private fun MenuRow(
    theme: ModeTheme,
    icon: ImageVector,
    label: String,
    trailing: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = theme.onSurface.copy(alpha = if (enabled) 0.75f else 0.34f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            color = theme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
private fun MenuDivider(theme: ModeTheme) {
    Divider(
        color = theme.onSurface.copy(alpha = 0.12f),
        thickness = 1.dp,
        modifier = Modifier.padding(vertical = 6.dp, horizontal = 16.dp)
    )
}

/**
 * Recently closed tabs — tap to re-open, swipe-free simple list with
 * per-item remove and a Clear-all action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentTabsScreen(
    closedTabs: List<ClosedTab>,
    theme: ModeTheme,
    onReopen: (ClosedTab) -> Unit,
    onRemove: (ClosedTab) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Recent tabs",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = theme.onSurface
                )
                if (closedTabs.isNotEmpty()) {
                    Text(
                        "Clear all",
                        fontSize = 13.sp,
                        color = theme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onClearAll)
                    )
                }
            }
            if (closedTabs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No recently closed tabs",
                        fontSize = 14.sp,
                        color = theme.onSurface.copy(alpha = 0.5f)
                    )
                }
            } else {
                LazyColumn {
                    items(closedTabs, key = { it.url }) { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onReopen(tab) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    tab.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    tab.url,
                                    fontSize = 12.sp,
                                    color = theme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            androidx.compose.material3.IconButton(
                                onClick = { onRemove(tab) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = theme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Divider(
                            color = theme.onSurface.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                }
            }
        }
    }
}
