package com.click.browser.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.webkit.WebViewFeature
import com.click.browser.BuildConfig
import com.click.browser.engine.ExperimentalFlags
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.SafeBrowsingManager
import com.click.browser.engine.SecureDnsProviders
import com.click.browser.engine.SecureDnsState
import com.click.browser.engine.SafetyCheck
import com.click.browser.engine.TamperCheck
import com.click.browser.engine.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSecurityScreen(
    theme: ModeTheme,
    onOpenSiteSettings: () -> Unit,
    onClose: () -> Unit,
    onFixApplied: (String) -> Unit,
    secureDnsProvider: String = SecureDnsProviders.OFF,
    secureDnsCustomUri: String = "",
    onSecureDnsChange: (String, String) -> Unit = { _, _ -> },
    trackersBlockedTotal: Long = 0,
    trackersBlockedToday: Long = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val supported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)
    }
    val threatsBlocked by SafeBrowsingManager.threatsBlocked.collectAsState(initial = 0)
    val pendingHit by SafeBrowsingManager.pendingHit.collectAsState(initial = null)

    var checks by remember { mutableStateOf<List<SafetyCheck.Check>?>(null) }
    var checking by remember { mutableStateOf(false) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var safeBrowsingEnabled by remember { mutableStateOf<Boolean?>(null) }
    var signatureValid by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        safeBrowsingEnabled = try {
            ExperimentalFlags.load(context.dataStore.data.first()).safeBrowsing
        } catch (_: Exception) {
            null
        }
        signatureValid = TamperCheck.isReleaseSignatureValid(context)
    }

    fun runSafetyCheck() {
        scope.launch {
            checking = true
            checkError = null
            try {
                checks = SafetyCheck.run(context)
            } catch (e: Exception) {
                checkError = "Safety Check couldn't run: ${(e.message ?: "unknown error").take(100)}"
                checks = null
            } finally {
                checking = false
            }
        }
    }

    fun applySafetyFix(checkId: String, label: String) {
        scope.launch {
            checking = true
            checkError = null
            try {
                if (SafetyCheck.applyFix(context, checkId)) {
                    onFixApplied(checkId)
                    checks = SafetyCheck.run(context)
                } else {
                    checkError = "Couldn't apply '$label'. Change this setting in Settings, then run Safety Check again."
                }
            } catch (e: Exception) {
                checkError = "Couldn't apply '$label': ${(e.message ?: "unknown error").take(100)}"
            } finally {
                checking = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Advanced Security", fontWeight = FontWeight.Bold, color = theme.onSurface) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = theme.onSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = theme.topBarBg)
            )
        },
        containerColor = theme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecurityCard(theme) {
                SecurityTitle("Safety Check", Icons.Default.VerifiedUser, theme)
                Text(
                    "Run the browser's on-device checks for Safe Browsing, HTTPS, password storage, tracker-link stripping and updates.",
                    fontSize = 12.sp,
                    color = theme.onSurface.copy(alpha = 0.65f)
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = ::runSafetyCheck, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                    if (checking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(if (checking) "Checking…" else if (checks == null && checkError != null) "Retry Safety Check" else "Run Safety Check")
                }
                checkError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
                checks?.let { results ->
                    Spacer(Modifier.height(8.dp))
                    val protectionChecks = SafetyCheck.protectionChecks(results)
                    val passed = protectionChecks.count { it.passed }
                    val informationalCount = results.count { it.informational }
                    Text(
                        "$passed of ${protectionChecks.size} protection checks passed" +
                            if (informationalCount > 0) " · $informationalCount informational" else "",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = if (passed == protectionChecks.size) theme.primary else MaterialTheme.colorScheme.error
                    )
                    results.forEach { check ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            val icon = when {
                                check.informational -> Icons.Default.Info
                                check.passed -> Icons.Default.CheckCircle
                                else -> Icons.Default.Error
                            }
                            val iconTint = when {
                                check.informational -> theme.onSurface.copy(alpha = 0.55f)
                                check.passed -> theme.primary
                                else -> MaterialTheme.colorScheme.error
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = if (check.informational) "Information" else if (check.passed) "Passed" else "Needs attention",
                                tint = iconTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(check.title, color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(check.description, color = theme.onSurface.copy(alpha = 0.65f), fontSize = 11.sp)
                                if (!check.passed && !check.informational) {
                                    check.fixLabel?.let { label ->
                                        OutlinedButton(
                                            onClick = { applySafetyFix(check.id, label) },
                                            enabled = !checking
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                                check.actionLabel?.let { label ->
                                    OutlinedButton(
                                        onClick = { SafetyCheck.openPlayListing(context) },
                                        enabled = !checking
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SecurityCard(theme) {
                SecurityTitle("Safe Browsing", Icons.Default.Shield, theme)
                val status = when {
                    !supported -> "Not supported by this WebView"
                    safeBrowsingEnabled == null -> "Status unavailable"
                    safeBrowsingEnabled == false -> "Disabled in browser configuration"
                    else -> "Enabled on this supported WebView"
                }
                Text(status, color = theme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    when {
                        !supported -> "This WebView does not expose the Safe Browsing setting."
                        safeBrowsingEnabled == false -> "The browser's saved configuration has Safe Browsing turned off."
                        safeBrowsingEnabled == null -> "The saved browser configuration could not be read."
                        else -> "WebView Safe Browsing is configured on. Click handles any warning through its safety interstitial."
                    },
                    color = theme.onSurface.copy(alpha = 0.65f), fontSize = 12.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (pendingHit != null) "A Safe Browsing warning is waiting for your choice."
                    else "$threatsBlocked warning${if (threatsBlocked == 1) "" else "s"} reported this app session.",
                    color = theme.onSurface.copy(alpha = 0.75f), fontSize = 12.sp
                )
            }

            SecurityCard(theme) {
                SecurityTitle("Secure DNS", Icons.Default.Dns, theme)
                Text(
                    "Encrypt DNS lookups for pages inside Click (DNS-over-HTTPS). This is separate from the V9 DNS Shield, which changes DNS for the whole device over a VPN connection.",
                    fontSize = 12.sp,
                    color = theme.onSurface.copy(alpha = 0.65f)
                )
                Spacer(Modifier.height(6.dp))
                SecureDnsProviders.ALL.forEach { providerId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSecureDnsChange(providerId, secureDnsCustomUri) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = secureDnsProvider == providerId,
                            onClick = { onSecureDnsChange(providerId, secureDnsCustomUri) }
                        )
                        Column(Modifier.padding(start = 6.dp)) {
                            Text(
                                SecureDnsProviders.label(providerId),
                                color = theme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            SecureDnsProviders.resolverUri(
                                SecureDnsState(providerId, secureDnsCustomUri)
                            )?.let { uri ->
                                Text(uri, color = theme.onSurface.copy(alpha = 0.55f), fontSize = 11.sp)
                            }
                        }
                    }
                }
                if (secureDnsProvider == SecureDnsProviders.CUSTOM) {
                    OutlinedTextField(
                        value = secureDnsCustomUri,
                        onValueChange = { onSecureDnsChange(SecureDnsProviders.CUSTOM, it) },
                        label = { Text("Custom resolver (https://…)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (secureDnsCustomUri.isNotBlank() &&
                        !SecureDnsProviders.isUsableResolverUri(secureDnsCustomUri.trim())
                    ) {
                        Text(
                            "That address can't be used — until it is a valid https resolver, Secure DNS stays off.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (SecureDnsProviders.resolverUri(
                            SecureDnsState(secureDnsProvider, secureDnsCustomUri)
                        ) != null
                    ) {
                        "On — lookups go to the selected resolver first, with the device DNS as a fallback."
                    } else {
                        "Off — pages use the device's normal DNS."
                    },
                    fontSize = 12.sp,
                    color = theme.onSurface.copy(alpha = 0.75f)
                )
            }

            SecurityCard(theme) {
                SecurityTitle("Privacy totals", Icons.Default.Shield, theme)
                Text(
                    "$trackersBlockedTotal trackers blocked in total · $trackersBlockedToday today",
                    color = theme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    "Counted by the engine across all tabs. The count for the page you are on right now is in the address bar's shield panel.",
                    color = theme.onSurface.copy(alpha = 0.65f), fontSize = 12.sp
                )
            }

            SecurityCard(theme) {
                SecurityTitle("Per-site settings", Icons.Default.Shield, theme)
                Text(
                    "Review saved site choices for the current browser mode.",
                    color = theme.onSurface.copy(alpha = 0.65f), fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSiteSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Open site settings")
                }
            }

            SecurityCard(theme) {
                SecurityTitle("App integrity", Icons.Default.VerifiedUser, theme)
                val signatureStatus = when {
                    signatureValid == null -> "Checking installation signature…"
                    BuildConfig.DEBUG -> "Debug build — the release signature check is bypassed by design."
                    signatureValid == true -> "Recognized application signing certificate."
                    else -> "The application signature failed verification or could not be checked."
                }
                Text(signatureStatus, color = theme.onSurface, fontSize = 13.sp)
                Text(
                    "This is the app's existing signing-certificate check; it is not a guarantee against every form of tampering.",
                    color = theme.onSurface.copy(alpha = 0.65f), fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SecurityCard(theme: ModeTheme, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = theme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

@Composable
private fun SecurityTitle(title: String, icon: ImageVector, theme: ModeTheme) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
        Text(title, modifier = Modifier.padding(start = 8.dp), color = theme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
