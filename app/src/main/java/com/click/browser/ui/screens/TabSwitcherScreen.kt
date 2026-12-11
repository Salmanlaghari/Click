package com.click.browser.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.TabItem
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.TabGroup
import com.click.browser.engine.TabGroupFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Visual tab switcher — Mises/Chrome-style card grid.
 *
 * - 2-column grid of cards with scaled page thumbnails (captured once per
 *   rendered page into [TabThumbnailStore], max 360x800 — never live).
 * - Top: tab count badge + "Search tabs" filter (title/URL).
 * - Bottom: + adds a new blank tab to the overview so its card can be selected.
 * - Incognito tabs never have thumbnails: lock placeholder instead.
 * - Proper item keys + LRU-cached bitmaps keep scrolling smooth.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabSwitcherScreen(
    tabs: List<TabItem>,
    activeTabIndex: Int,
    theme: ModeTheme,
    thumbnails: Map<String, Bitmap>,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onClose: () -> Unit,
    groups: List<TabGroup> = emptyList(),
    onCloseAllTabs: () -> Unit = {},
    onOpenRecentlyClosed: () -> Unit = {},
    animationsEnabled: Boolean = true,
    // Settings → Tabs: "grid" (default card grid) or "list" (compact rows).
    layout: String = "grid"
) {
    var query by remember { mutableStateOf("") }
    // id → position in the unfiltered list, built once per tab-list change
    // instead of an O(n) indexOfFirst per item composition (Kilo, PR #282).
    // Keyed on the tab IDs, never on the list object itself: `tabs` is a
    // SnapshotStateList that keeps its identity while tabs come and go, so a
    // map frozen at first composition resolves every later tab to idx -1 —
    // a silently disabled card tap (Prince, 2026-12-03: "New tab per click
    // hee nahi ho raha"). Selection and close ALSO resolve the live index at
    // action time below, so a stale map can never dead-end a tap again.
    val tabIds = tabs.map { it.id }
    val tabIndexById = remember(tabIds) {
        tabIds.mapIndexed { index, id -> id to index }.toMap()
    }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    val filtered = remember(tabs, query, groups, selectedGroupId) {
        val bySearch = if (query.isBlank()) tabs
        else tabs.filter {
            it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
        }
        val visibleIds = TabGroupFilter.visibleTabIds(groups, selectedGroupId)
        if (visibleIds == null) bySearch else bySearch.filter { it.id in visibleIds }
    }
    // Premium UI v2: staggered card entry + animated close.
    val animScope = rememberCoroutineScope()
    var closingTabId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = theme.background,
        topBar = {
            TopAppBar(
                title = {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "${tabs.size} tabs",
                            color = theme.onBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = theme.onBackground)
                    }
                },
                actions = {
                    var menuOpen by remember { mutableStateOf(false) }
                    var confirmCloseAll by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = theme.onBackground)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Recently closed") },
                                onClick = { menuOpen = false; onOpenRecentlyClosed() }
                            )
                            DropdownMenuItem(
                                text = { Text("Close all tabs") },
                                onClick = { menuOpen = false; confirmCloseAll = true }
                            )
                        }
                    }
                    if (confirmCloseAll) {
                        AlertDialog(
                            onDismissRequest = { confirmCloseAll = false },
                            title = { Text(if (tabs.size == 1) "Close 1 tab?" else "Close all ${tabs.size} tabs?") },
                            text = { Text("Recently closed keeps only the 10 most recent tabs, so with more tabs open the oldest ones can't be recovered (private tabs are never saved).") },
                            confirmButton = {
                                TextButton(onClick = { confirmCloseAll = false; onCloseAllTabs() }) {
                                    Text("Close all")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmCloseAll = false }) { Text("Cancel") }
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = theme.topBarBg)
            )
        },
        bottomBar = {
            Surface(color = theme.topBarBg, tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Swipe a tab to close", color = theme.onSurface.copy(alpha = 0.58f), fontSize = 11.sp)
                    Surface(
                        color = theme.primary,
                        shape = RoundedCornerShape(28.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                query = ""
                                onNewTab()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("New tab", color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp)
        ) {
            // Search tabs
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                placeholder = { Text("Search your tabs", fontSize = 14.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.primary.copy(alpha = 0.6f),
                    unfocusedBorderColor = theme.onSurface.copy(alpha = 0.2f),
                    focusedContainerColor = theme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedContainerColor = theme.surfaceVariant.copy(alpha = 0.5f),
                    cursorColor = theme.primary
                )
            )

            // Group filter chips (only when the user actually has groups):
            // "All" plus one chip per group with its colour and open count.
            if (groups.isNotEmpty()) {
                val openIds = tabs.map { it.id }.toSet()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allSelected = TabGroupFilter.visibleTabIds(groups, selectedGroupId) == null
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (allSelected) theme.primary else theme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.clickable { selectedGroupId = null }
                    ) {
                        Text(
                            "All tabs",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (allSelected) androidx.compose.ui.graphics.Color.White else theme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    groups.forEach { group ->
                        val selected = group.id == selectedGroupId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) theme.primary else theme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.clickable { selectedGroupId = group.id }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(androidx.compose.ui.graphics.Color(group.color))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${group.name} · ${TabGroupFilter.openCount(group, openIds)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) androidx.compose.ui.graphics.Color.White else theme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            if (filtered.isEmpty() && selectedGroupId != null && query.isBlank()) {
                Text(
                    "No open tabs in this group.",
                    color = theme.onSurface.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }

            if (filtered.isEmpty() && query.isNotBlank()) {
                EmptyState(
                    icon = Icons.Default.Search,
                    title = "No tabs match your search",
                    subtitle = "Try a different title or site name.",
                    actionLabel = "Clear search",
                    onAction = { query = "" },
                    accent = theme.primary,
                    contentColor = theme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            } else if (layout == "list") {
                // Compact list layout (Settings → Tabs): one row per tab —
                // small thumbnail, title + URL, close button. Same data and
                // callbacks as the grid; no swipe/animation layer here.
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 8.dp)
                ) {
                    items(filtered.size, key = { i -> filtered[i].id }) { index ->
                        val tab = filtered[index]
                        val idx = tabIndexById[tab.id] ?: -1
                        val isActive = idx == activeTabIndex
                        val thumb = thumbnails[tab.id]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val liveIdx = tabs.indexOfFirst { it.id == tab.id }
                                    if (liveIdx >= 0) onSelectTab(liveIdx)
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = theme.surface),
                            border = if (isActive) androidx.compose.foundation.BorderStroke(
                                2.dp, theme.primary
                            ) else null,
                            elevation = CardDefaults.cardElevation(
                                defaultElevation = if (isActive) 6.dp else 2.dp
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(theme.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumb != null && !tab.isIncognito) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            if (tab.isIncognito) Icons.Default.Lock else Icons.Default.Web,
                                            contentDescription = null,
                                            tint = theme.onSurface.copy(alpha = 0.3f),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = tab.title.ifBlank { "New Tab" },
                                        fontSize = 14.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isActive) theme.primary else theme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = tabHostLabel(tab.url),
                                        fontSize = 11.sp,
                                        color = theme.onSurface.copy(alpha = 0.55f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { if (idx >= 0) onCloseTab(idx) }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Close tab",
                                        tint = theme.onSurface.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
            // Compact tab cards (Prince, 2026-11-28: "tabs ki size kam
            // karo"; 29 Nov follow-up: the 2-across pass still read as
            // full-size — "size chhoti nahin hui"): an adaptive grid now
            // fits three cards across on a phone, with tighter spacing —
            // cards are visibly smaller and more tabs fit per screen.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 118.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 8.dp)
            ) {
                itemsIndexed(filtered, key = { _, tab -> tab.id }) { index, tab ->
                    val idx = tabIndexById[tab.id] ?: -1
                    val isActive = idx == activeTabIndex
                    val thumb = thumbnails[tab.id]
                    // Entry is driven by the staggered enter spec alone: each
                    // card's transition starts hidden and targets visible, so it
                    // plays on first composition (no LaunchedEffect needed).
                    val cardVisibility = remember {
                        MutableTransitionState(false).apply { targetState = true }
                    }
                    // Premium UI v2: staggered fade+slide entry (~70ms), and
                    // animated close (scale-down + slide-out, ~300ms).
                    val stagger = (index % 10) * 70
                    // Durations collapse to 0 when the animations flag is off —
                    // single source of truth so the values can't drift apart.
                    val enterMs = if (animationsEnabled) 380 else 0
                    val enterDelayMs = if (animationsEnabled) stagger else 0
                    val exitMs = if (animationsEnabled) 180 else 0
                    val exitScaleMs = if (animationsEnabled) 300 else 0
                    // Shared close flow (X button + swipe): plays the exit
                    // animation, then removes the tab. Delay collapses to 0
                    // when animations are off so close stays instant.
                    fun animatedClose() {
                        val liveIdx = tabs.indexOfFirst { it.id == tab.id }
                        if (liveIdx >= 0 && closingTabId == null) {
                            closingTabId = tab.id
                            cardVisibility.targetState = false
                            animScope.launch {
                                try {
                                    delay(if (animationsEnabled) 300 else 0)
                                    onCloseTab(liveIdx)
                                } finally {
                                    closingTabId = null
                                }
                            }
                        }
                    }
                    // Swipe-to-dismiss: drag reveals a red delete background;
                    // on release past the threshold the card plays the same
                    // animated close as the X button.
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            val swiped = value == SwipeToDismissBoxValue.StartToEnd ||
                                    value == SwipeToDismissBoxValue.EndToStart
                            if (swiped) animatedClose()
                            // False: our AnimatedVisibility exit owns the close
                            // animation; the box only provides drag + background.
                            false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        // The select tap lives on this OUTER container, not on
                        // the Card buried inside the dismiss + visibility
                        // layers: a tap Prince makes must reach it directly
                        // (2026-12-03 dead-tap report). Drag still drives the
                        // swipe-to-close underneath.
                        modifier = (if (animationsEnabled) Modifier.animateItem() else Modifier)
                            .clickable {
                                val liveIdx = tabs.indexOfFirst { it.id == tab.id }
                                if (liveIdx >= 0) onSelectTab(liveIdx)
                            },
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Color(0xFFD32F2F)
                                            .copy(alpha = 0.85f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Close tab",
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        },
                        enableDismissFromStartToEnd = true,
                        enableDismissFromEndToStart = true,
                    ) {
                    AnimatedVisibility(
                        visibleState = cardVisibility,
                        enter = fadeIn(tween(enterMs, delayMillis = enterDelayMs)) +
                                slideInVertically(
                                    initialOffsetY = { it / 8 },
                                    animationSpec = tween(enterMs, delayMillis = enterDelayMs)
                                ) +
                                scaleIn(
                                    initialScale = 0.94f,
                                    animationSpec = tween(enterMs, delayMillis = enterDelayMs)
                                ),
                        exit = fadeOut(tween(exitMs)) + scaleOut(tween(exitScaleMs), 0.7f),
                    ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = theme.surface
                        ),
                        border = if (isActive) androidx.compose.foundation.BorderStroke(
                            2.dp,
                            theme.primary
                        ) else null,
                        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 2.dp)
                    ) {
                        Column {
                            // Thumbnail
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.0f)
                                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                    .background(theme.background)
                            ) {
                                if (thumb != null && !tab.isIncognito) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    // Shimmer loading placeholder: animated
                                    // alpha pulse while the thumbnail loads,
                                    // instead of a static tinted box.
                                    val shimmer = rememberInfiniteTransition(label = "tabThumbShimmer")
                                    val shimmerAlpha by shimmer.animateFloat(
                                        initialValue = 0.12f,
                                        targetValue = 0.30f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(900),
                                            repeatMode = RepeatMode.Reverse
                                        ),
                                        label = "tabThumbShimmerAlpha"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(theme.onSurface.copy(alpha = shimmerAlpha)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (tab.isIncognito) Icons.Default.Lock else Icons.Default.Web,
                                            contentDescription = null,
                                            tint = theme.onSurface.copy(alpha = 0.25f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                                // Close X (top-right, like Mises) — Premium UI v2:
                                // plays the slide/scale-out animation, then removes.
                                IconButton(
                                    onClick = { animatedClose() },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .background(
                                            theme.background.copy(alpha = 0.75f),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Close tab",
                                        tint = theme.onSurface.copy(alpha = 0.8f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (tab.isIncognito) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = theme.primary.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            "Private",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = theme.background,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                TabGroupFilter.groupOf(groups, tab.id)?.let { group ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = androidx.compose.ui.graphics.Color(group.color).copy(alpha = 0.9f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            group.name,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = androidx.compose.ui.graphics.Color.White,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            // Title + URL
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text(
                                    text = tab.title.ifBlank { "New Tab" },
                                    fontSize = 12.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isActive) theme.primary else theme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tabHostLabel(tab.url),
                                    fontSize = 10.sp,
                                    color = theme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    } // AnimatedVisibility
                    } // SwipeToDismissBox
                }
            }
            } // end grid layout branch
        }
    }
}

/**
 * Card URL line: host only (same clean label as the address bar), or
 * "New tab" for a blank tab — never the raw full URL / about:blank.
 */
private fun tabHostLabel(url: String): String {
    val trimmed = url.trim()
    return if (trimmed.isEmpty() || trimmed.equals("about:blank", ignoreCase = true)) {
        "New tab"
    } else {
        displayUrlForBar(trimmed)
    }
}
