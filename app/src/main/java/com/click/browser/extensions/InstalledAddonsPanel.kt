package com.click.browser.extensions

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class InstalledAddonPanelAction(
    val label: String,
    val pageAction: Boolean
)

internal data class InstalledAddonPanelItem(
    val id: String,
    val name: String,
    val version: String,
    val enabled: Boolean,
    val policyBlockers: List<String>,
    val description: String? = null,
    val optionsPageUrl: String? = null,
    val optionsPageBaseUrl: String? = null,
    val hasDeclaredOptionsPage: Boolean = optionsPageUrl != null,
    val toolbarAction: InstalledAddonPanelAction? = null,
    /** True for the extensions Click ships pre-installed in the APK. */
    val builtIn: Boolean = false,
    /** The add-on's own icon inside the APK assets (pre-installed add-ons only). */
    val iconAssetPath: String? = null
) {
    val statusLabel: String
        get() = when {
            policyBlockers.isNotEmpty() -> "Blocked by Click safety policy"
            enabled -> "Enabled"
            else -> "Disabled"
        }

    /** Actually usable right now: switched on and not held back by policy. */
    val isWorking: Boolean
        get() = enabled && policyBlockers.isEmpty()

    val canOpenAction: Boolean
        get() = enabled && policyBlockers.isEmpty() && toolbarAction != null

    val canOpenOptions: Boolean
        get() = enabled && policyBlockers.isEmpty() && optionsPageUrl != null && optionsPageBaseUrl != null

    val hasNoSeparateWindow: Boolean
        get() = enabled && policyBlockers.isEmpty() && toolbarAction == null && optionsPageUrl == null
}

internal fun safeBuildInstalledAddonPanelItems(
    buildItems: () -> List<InstalledAddonPanelItem>
): Result<List<InstalledAddonPanelItem>> = try {
    Result.success(buildItems())
} catch (exception: Exception) {
    Result.failure(exception)
}

/** One row of the panel list: a section header or an add-on card. */
internal sealed interface InstalledAddonPanelRow {
    data class Header(val title: String) : InstalledAddonPanelRow
    data class Entry(val item: InstalledAddonPanelItem) : InstalledAddonPanelRow
}

/**
 * Panel order: the pre-installed extensions first, under an "Already
 * installed" header so the user sees they came with Click and are ready to
 * use; the user's own add-ons follow under their own header. When nothing
 * is pre-installed the list renders exactly as before (no headers).
 */
internal fun installedAddonPanelRows(
    addOns: List<InstalledAddonPanelItem>
): List<InstalledAddonPanelRow> {
    val builtIns = addOns.filter { it.builtIn }
    val userAddOns = addOns.filterNot { it.builtIn }
    if (builtIns.isEmpty()) {
        return userAddOns.map { InstalledAddonPanelRow.Entry(it) }
    }
    return buildList {
        add(InstalledAddonPanelRow.Header("Already installed — ready to use"))
        builtIns.mapTo(this) { InstalledAddonPanelRow.Entry(it) }
        if (userAddOns.isNotEmpty()) {
            add(InstalledAddonPanelRow.Header("Installed by you"))
            userAddOns.mapTo(this) { InstalledAddonPanelRow.Entry(it) }
        }
    }
}


/** One render block of the add-ons grid: a section header or one tile row. */
internal sealed interface AddonPanelBlock {
    data class Header(val title: String) : AddonPanelBlock
    data class TileRow(val items: List<InstalledAddonPanelItem>) : AddonPanelBlock
}

/**
 * Groups panel rows into grid blocks: entries accumulate into tile rows of
 * [columns]; a header flushes the pending entries and starts a new section.
 * Pure data shaping (no composables) so the panel can emit blocks with
 * plain loops inside the sheet's own scroll.
 */
internal fun addonPanelBlocks(
    rows: List<InstalledAddonPanelRow>,
    columns: Int
): List<AddonPanelBlock> {
    val blocks = mutableListOf<AddonPanelBlock>()
    var pending = mutableListOf<InstalledAddonPanelItem>()
    fun flush() {
        pending.chunked(columns).forEach { chunk ->
            blocks += AddonPanelBlock.TileRow(chunk)
        }
        pending = mutableListOf()
    }
    rows.forEach { row ->
        when (row) {
            is InstalledAddonPanelRow.Header -> {
                flush()
                blocks += AddonPanelBlock.Header(row.title)
            }
            is InstalledAddonPanelRow.Entry -> pending += row.item
        }
    }
    flush()
    return blocks
}

/**
 * Header status for the panel: every installed add-on working, or how many
 * still need attention (off or policy-blocked). Null when there is nothing
 * installed to judge.
 */
internal fun addonPanelWorkingSummary(addOns: List<InstalledAddonPanelItem>): String? {
    if (addOns.isEmpty()) return null
    val needingAttention = addOns.count { !it.isWorking }
    return if (needingAttention == 0) "All working"
    else "$needingAttention need${if (needingAttention == 1) "s" else ""} attention"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InstalledAddonsPanel(
    addOns: List<InstalledAddonPanelItem>,
    isLoading: Boolean,
    errorMessage: String?,
    warningMessage: String? = null,
    onRefresh: () -> Unit,
    onOpenAction: (String) -> Unit,
    onOpenOptions: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onOpenStore: () -> Unit,
    onOpenManager: () -> Unit = {},
    currentTabUsesGecko: Boolean,
    currentPageSupportsActions: Boolean,
    onDismiss: () -> Unit
) {
    // Click Premium dark (Prince's design lock, 2026-11-30, extensions
    // Option A): the panel always wears the premium identity — deep navy
    // sheet, gold accents, status dots that tell the truth about whether
    // each add-on is actually working.
    val palette = PremiumPanelPalette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.Handle) },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = palette.SheetBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The sheet's content must scroll itself: with several
                // add-ons the grid + detail card + store button are taller
                // than the sheet, and an unscrolled Column just clips the
                // overflow away (tiles and controls unreachable).
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(palette.Gold, palette.GoldDeep)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Extension,
                        contentDescription = null,
                        tint = palette.SheetBackground,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        "Extensions",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = palette.TextPrimary
                    )
                    Text(
                        if (isLoading) "Checking installed add-ons…"
                        else "${addOns.size} installed · tap to open",
                        color = palette.TextMuted,
                        fontSize = 12.sp
                    )
                }
                addonPanelWorkingSummary(addOns)?.let { summary ->
                    val allWorking = addOns.all { it.isWorking }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.CardBackground)
                            .border(1.dp, palette.CardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            summary,
                            color = if (allWorking) palette.WorkingText else palette.Gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh installed add-ons",
                        tint = palette.TextMuted
                    )
                }
            }

            Text(
                ExtensionUiGuidance.enabledDoesNotMeanPopup,
                color = palette.TextMuted,
                fontSize = 12.sp
            )
            if (!currentTabUsesGecko) {
                Text(
                    ExtensionUiGuidance.webViewTabNotice,
                    color = palette.Danger,
                    fontSize = 12.sp
                )
            }
            if (warningMessage != null) {
                Text(
                    warningMessage,
                    color = palette.Danger,
                    fontSize = 12.sp
                )
            }

            when {
                isLoading -> Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = palette.Gold)
                }
                errorMessage != null -> Text(
                    errorMessage,
                    color = palette.Danger,
                    fontSize = 13.sp
                )
                addOns.isEmpty() -> Text(
                    "No add-ons are installed yet.",
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = palette.TextMuted
                )
                else -> {
                    // Small-icon grid access (Prince, 2026-11-28: extensions
                    // in a grid of small icons). Tapping a tile selects the
                    // add-on; its full controls (enable switch, action,
                    // options, guidance) appear once in the detail card
                    // under the grid — the same controls the old full-width
                    // cards repeated for every add-on.
                    //
                    // The grid is plain Rows inside the sheet's own scroll
                    // (no nested LazyVerticalGrid) and the column count
                    // adapts to the sheet width, so narrow screens,
                    // split-screen and foldables get usable tiles
                    // (Kilo WARNINGs on PR #271, 2026-11-28).
                    var selectedId by remember { mutableStateOf<String?>(null) }
                    val selected = addOns.firstOrNull { it.id == selectedId }
                        ?: addOns.firstOrNull()
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val columns = (maxWidth / 88.dp).toInt().coerceIn(3, 5)
                        val blocks = addonPanelBlocks(
                            installedAddonPanelRows(addOns),
                            columns
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (block in blocks) {
                                when (block) {
                                    is AddonPanelBlock.Header -> Text(
                                        block.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = palette.TextMuted,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                    is AddonPanelBlock.TileRow -> Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (item in block.items) {
                                            AddonGridTile(
                                                addOn = item,
                                                selected = selected?.id == item.id,
                                                onClick = { selectedId = item.id },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(columns - block.items.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    selected?.let { addOn ->
                        AddonDetailCard(
                            addOn = addOn,
                            currentPageSupportsActions = currentPageSupportsActions,
                            onOpenAction = onOpenAction,
                            onOpenOptions = onOpenOptions,
                            onToggleEnabled = onToggleEnabled
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.Divider)
            )
            PanelNavRow(
                icon = { Icon(Icons.Default.Settings, contentDescription = null, tint = palette.TextPrimary, modifier = Modifier.size(20.dp)) },
                title = "Manage extensions",
                subtitle = "On / off, options, remove",
                onClick = onOpenManager
            )
            PanelNavRow(
                icon = { Icon(Icons.Default.Extension, contentDescription = null, tint = palette.TextPrimary, modifier = Modifier.size(20.dp)) },
                title = "Add more extensions",
                subtitle = if (FirefoxAmoCatalog.entries.isNotEmpty()) {
                    "${FirefoxAmoCatalog.entries.size} available in catalogue"
                } else {
                    "Mozilla Add-ons catalogue"
                },
                onClick = onOpenStore
            )
        }
    }
}

/** One full-width navigation row at the panel's foot (Manage / Add more). */
@Composable
private fun PanelNavRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = PremiumPanelPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Column(modifier = Modifier.weight(1f).padding(start = 13.dp)) {
            Text(title, color = palette.TextPrimary, fontSize = 15.sp)
            Text(subtitle, color = palette.TextMuted, fontSize = 12.5.sp)
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = palette.TextFaint,
            modifier = Modifier.size(20.dp)
        )
    }
}


/**
 * One add-on in the small-icon access grid: its icon with a status dot
 * (green working, grey off, red policy-blocked) at the corner and its
 * name underneath. An add-on that is off renders dimmed, like the locked
 * mockup (Prince, 2026-11-30).
 */
@Composable
private fun AddonGridTile(
    addOn: InstalledAddonPanelItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = PremiumPanelPalette
    val dotColor = when {
        addOn.policyBlockers.isNotEmpty() -> palette.Danger
        addOn.enabled -> palette.WorkingGreen
        else -> palette.TextFaint
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.CardBackground)
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, palette.Gold, RoundedCornerShape(16.dp))
                } else {
                    Modifier.border(1.dp, palette.CardBorder, RoundedCornerShape(16.dp))
                }
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription =
                    "${if (selected) "Selected" else "Not selected"}, ${addOn.statusLabel}"
                contentDescription = addOn.name
            }
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(modifier = Modifier.alpha(if (addOn.isWorking || addOn.policyBlockers.isNotEmpty()) 1f else 0.38f)) {
            AddonPanelIcon(addOn, size = 44.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(2.dp, palette.CardBackground, CircleShape)
            )
        }
        Text(
            addOn.name,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = if (addOn.enabled) palette.TextPrimary else palette.TextFaint
        )
    }
}

/**
 * The selected add-on's full controls — the exact content the old
 * full-width list cards carried (status, description, guidance,
 * enable switch, action/options buttons), shown once under the grid.
 */
@Composable
private fun AddonDetailCard(
    addOn: InstalledAddonPanelItem,
    currentPageSupportsActions: Boolean,
    onOpenAction: (String) -> Unit,
    onOpenOptions: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit
) {
    val palette = PremiumPanelPalette
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.CardBorder, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.CardBackground)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AddonPanelIcon(addOn)
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        addOn.name,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.TextPrimary
                    )
                    Text(
                        "Version ${addOn.version} · ${addOn.statusLabel}",
                        color = if (addOn.policyBlockers.isNotEmpty()) palette.Danger
                        else palette.TextMuted,
                        fontSize = 12.sp
                    )
                }
                if (addOn.policyBlockers.isEmpty()) {
                    Switch(
                        checked = addOn.enabled,
                        onCheckedChange = { enabled -> onToggleEnabled(addOn.id, enabled) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.SheetBackground,
                            checkedTrackColor = palette.Gold,
                            checkedBorderColor = palette.Gold,
                            uncheckedThumbColor = palette.TextMuted,
                            uncheckedTrackColor = palette.CardBorder,
                            uncheckedBorderColor = palette.CardBorder
                        )
                    )
                }
            }
            addOn.description?.takeIf(String::isNotBlank)?.let { description ->
                Text(
                    description,
                    color = palette.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (addOn.policyBlockers.isNotEmpty()) {
                Text(
                    addOn.policyBlockers.joinToString(),
                    color = palette.Danger,
                    fontSize = 11.sp
                )
            } else if (!addOn.enabled) {
                Text(
                    "Enable this add-on before opening its action or settings.",
                    color = palette.TextMuted,
                    fontSize = 12.sp
                )
            } else {
                if (addOn.toolbarAction != null) {
                    Text(
                        if (!currentPageSupportsActions) {
                            "Add-on actions are available on ordinary HTTP(S) website tabs, not on add-on settings pages."
                        } else if (addOn.toolbarAction.pageAction) {
                            "A page action is available on this tab."
                        } else {
                            "A toolbar action is available. If it declares a popup, it opens here; otherwise it may run in the background."
                        },
                        color = palette.TextMuted,
                        fontSize = 11.sp
                    )
                } else if (addOn.optionsPageUrl != null) {
                    Text(
                        "No toolbar action is available on this tab; you can still open the add-on's options.",
                        color = palette.TextMuted,
                        fontSize = 11.sp
                    )
                } else if (addOn.hasDeclaredOptionsPage) {
                    Text(
                        "Options were not opened because the page could not be verified as belonging to this add-on.",
                        color = palette.Danger,
                        fontSize = 11.sp
                    )
                } else if (addOn.hasNoSeparateWindow) {
                    Text(
                        ExtensionUiGuidance.noActionOrOptions,
                        color = palette.TextMuted,
                        fontSize = 11.sp
                    )
                }

                if ((addOn.canOpenAction && currentPageSupportsActions) || addOn.canOpenOptions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (addOn.canOpenAction && currentPageSupportsActions) {
                            Button(
                                onClick = { onOpenAction(addOn.id) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.Gold,
                                    contentColor = palette.SheetBackground
                                )
                            ) {
                                Text("Open action", maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (addOn.canOpenOptions) {
                            OutlinedButton(
                                onClick = { onOpenOptions(addOn.id) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = palette.Gold
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, palette.Gold)
                            ) {
                                Text("Options", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The add-on's own icon. Pre-installed add-ons bundle their manifest icon
 * PNG inside the APK assets, so it renders with no network and no store
 * round-trip; anything without a bundled icon gets a letter avatar.
 */
@Composable
private fun AddonPanelIcon(addOn: InstalledAddonPanelItem, size: Dp = 30.dp) {
    val context = LocalContext.current
    val iconPath = addOn.iconAssetPath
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
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = addOn.name,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.27f))
        )
    } else {
        // No bundled icon asset (add-ons installed from the store): a
        // letter avatar gives every extension its own distinct visual
        // identity instead of the same generic puzzle glyph (Prince,
        // 29 Nov 2026: the extension list must show extension icons).
        val palette = listOf(
            Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFF059669),
            Color(0xFFD97706), Color(0xFFDC2626), Color(0xFF0891B2),
            Color(0xFF0E7C86), Color(0xFF2E7D32)
        )
        val avatarColor = palette[addOn.name.hashCode().mod(palette.size)]
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.27f))
                .background(avatarColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = addOn.name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.45f).sp
            )
        }
    }
}
