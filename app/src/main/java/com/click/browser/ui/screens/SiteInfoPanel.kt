package com.click.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.ConnectionSecurityInfo
import com.click.browser.engine.ConnectionSecurityStatus
import com.click.browser.extensions.PremiumPanelPalette

/**
 * Short display name for a certificate issuer: the organization (O=) from
 * the X.500 principal GeckoView reports (e.g. "CN=Amazon RSA 2048 M04,
 * O=Amazon, C=US" -> "Amazon"), falling back to the common name (CN=).
 */
internal fun certificateIssuerShortName(issuer: String?): String? {
    if (issuer.isNullOrBlank()) return null
    val parts = issuer.split(',').map { it.trim() }
    val organization = parts.firstOrNull { it.startsWith("O=") }?.removePrefix("O=")
    if (!organization.isNullOrBlank()) return organization
    val commonName = parts.firstOrNull { it.startsWith("CN=") }?.removePrefix("CN=")
    return commonName?.takeIf { it.isNotBlank() }
}

/**
 * The site information panel behind the address-bar shield (Prince's
 * request, 2026-11-30, with the locked "Click Premium dark" Option C
 * design): who this site is, whether the connection is really secure and
 * who verified its certificate, how much tracking protection blocked on
 * this page, a real per-site tracking-protection toggle (GeckoView's own
 * PERMISSION_TRACKING permission, flipped through StorageController), and
 * a per-site data clear. Every number shown comes from the
 * engine — the tracker count is GeckoView's own content-blocking tally
 * for the current page, never an estimate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteInfoPanel(
    host: String,
    securityInfo: ConnectionSecurityInfo,
    trackersBlocked: Int,
    protectionOn: Boolean,
    protectionLevelLabel: String,
    siteProtectionEnabled: Boolean,
    onToggleSiteProtection: (Boolean) -> Unit,
    onClearSiteData: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onOpenPrivacyGuards: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = PremiumPanelPalette
    var confirmClear by remember { mutableStateOf(false) }

    val (statusText, statusColor, statusIcon) = when (securityInfo.status) {
        ConnectionSecurityStatus.SECURE_HTTPS ->
            Triple("Secure connection · HTTPS", palette.WorkingText, Icons.Default.Lock)
        ConnectionSecurityStatus.SECURE_WITH_MIXED_CONTENT ->
            Triple("Secure connection · some content was not secure", palette.Gold, Icons.Default.Lock)
        ConnectionSecurityStatus.UNENCRYPTED_HTTP ->
            Triple("Not secure · HTTP", palette.Danger, Icons.Default.LockOpen)
        ConnectionSecurityStatus.CERTIFICATE_WARNING ->
            Triple("Certificate warning", palette.Danger, Icons.Default.Warning)
        ConnectionSecurityStatus.CHECKING ->
            Triple("Checking connection…", palette.TextMuted, Icons.Default.Shield)
        ConnectionSecurityStatus.UNKNOWN ->
            Triple("Connection details unavailable", palette.TextMuted, Icons.Default.Shield)
    }
    val issuerShort = certificateIssuerShortName(securityInfo.certificateIssuer)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(palette.Gold, palette.GoldDeep))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = palette.SheetBackground,
                        modifier = Modifier.size(27.dp)
                    )
                }
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        host,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            statusText,
                            fontSize = 13.5.sp,
                            color = statusColor,
                            modifier = Modifier.padding(start = 5.dp)
                        )
                    }
                }
            }
            securityInfo.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                if (securityInfo.status == ConnectionSecurityStatus.CERTIFICATE_WARNING ||
                    securityInfo.status == ConnectionSecurityStatus.UNKNOWN
                ) {
                    Text(detail, color = palette.TextMuted, fontSize = 12.5.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                SiteInfoChip(
                    value = trackersBlocked.toString(),
                    label = "Trackers blocked",
                    modifier = Modifier.weight(1f)
                )
                SiteInfoChip(
                    value = issuerShort
                        ?: if (securityInfo.status == ConnectionSecurityStatus.UNENCRYPTED_HTTP) "None" else "—",
                    label = "Certificate verified by",
                    modifier = Modifier.weight(1f)
                )
            }

            // Real per-site toggle: it flips the PERMISSION_TRACKING content
            // permission GeckoView itself stores for this site (VALUE_ALLOW
            // grants the site a tracking exception; VALUE_DENY restores
            // protection) and reloads the page. When protection is off
            // globally the switch cannot invent it, so it stays disabled
            // and the row leads to Privacy Guards instead.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (!protectionOn) Modifier.clickable(onClick = onOpenPrivacyGuards)
                        else Modifier
                    )
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = null,
                    tint = palette.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f).padding(start = 13.dp)) {
                    Text("Tracking Protection", color = palette.TextPrimary, fontSize = 15.sp)
                    Text(
                        when {
                            !protectionOn ->
                                "Off globally · $protectionLevelLabel — tap to open Privacy Guards"
                            siteProtectionEnabled -> "On for this site · $protectionLevelLabel"
                            else -> "Off for this site · $protectionLevelLabel"
                        },
                        color = palette.TextMuted,
                        fontSize = 12.5.sp
                    )
                }
                Switch(
                    checked = protectionOn && siteProtectionEnabled,
                    onCheckedChange = onToggleSiteProtection,
                    enabled = protectionOn,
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

            Spacer(modifier = Modifier.height(2.dp))
            if (!confirmClear) {
                Button(
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.Gold,
                        contentColor = palette.SheetBackground
                    )
                ) {
                    Text(
                        "Clear cookies & site data",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Clear cookies & site data for $host? You will be signed out of this site.",
                        color = palette.TextPrimary,
                        fontSize = 13.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onClearSiteData,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.Gold,
                                contentColor = palette.SheetBackground
                            )
                        ) {
                            Text("Clear", fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { confirmClear = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = palette.TextMuted)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "All site settings",
                    color = Color(0xFF8FB4E8),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenSiteSettings)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/** One stat card of the panel's chips row (trackers blocked / certificate). */
@Composable
private fun SiteInfoChip(value: String, label: String, modifier: Modifier = Modifier) {
    val palette = PremiumPanelPalette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(palette.CardBackground)
            .border(1.dp, palette.CardBorder, RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.Gold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(label, fontSize = 12.sp, color = palette.TextMuted)
    }
}
