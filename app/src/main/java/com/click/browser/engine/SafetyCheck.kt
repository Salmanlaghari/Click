package com.click.browser.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Safety Check: a local, honest health scan of the browser's protections.
 *
 * Everything here is verified ON-DEVICE from real settings state — nothing
 * is guessed and nothing phones home. The update check does NOT silently
 * query the network: it opens the Play Store listing so the user sees the
 * real state themselves.
 */
object SafetyCheck {

    private const val TAG = "SafetyCheck"
    private const val PLAY_STORE_URL =
        "https://play.google.com/store/apps/details?id=com.teampkai.clickbrowser"

    data class Check(
        val id: String,
        val title: String,
        val description: String,
        val passed: Boolean,
        /** Fix button label; null = no automatic fix (manual action instead). */
        val fixLabel: String?,
        /** Manual action label when fixLabel is null. */
        val actionLabel: String? = null,
        /** Informational actions are not counted as a protection check. */
        val informational: Boolean = false
    )

    /** Protection checks only; informational links are never counted as passes. */
    fun protectionChecks(checks: List<Check>): List<Check> =
        checks.filterNot { it.informational }

    suspend fun run(context: Context): List<Check> {
        val prefs = context.dataStore.data.first()
        val checks = ArrayList<Check>()

        // 1. Safe Browsing (WebView-level malware/phishing protection).
        val sbSupported =
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)
        // Use the canonical parser/default used by click://flags and WebView setup.
        val sbEnabled = ExperimentalFlags.load(prefs).safeBrowsing
        checks.add(
            Check(
                id = "safe_browsing",
                title = "Safe Browsing",
                description = when {
                    !sbSupported -> "This WebView build doesn't expose Safe Browsing controls."
                    !sbEnabled -> "Safe Browsing is disabled in the browser configuration."
                    else -> "WebView Safe Browsing is enabled — malicious and deceptive sites are blocked."
                },
                passed = sbSupported && sbEnabled,
                fixLabel = null
            )
        )

        // 2. HTTPS mode.
        val httpsMode = AppSettings.normalizeMode(prefs[AppSettings.HTTPS_MODE])
        checks.add(
            Check(
                id = "https",
                title = "HTTPS protection",
                description = when (httpsMode) {
                    "strict" -> "Strict: plain-http pages are blocked entirely."
                    "standard" -> "Standard: http pages are upgraded to https automatically."
                    else -> "Off: plain-http pages load unencrypted."
                },
                passed = httpsMode != "off",
                fixLabel = if (httpsMode == "off") "Turn on Standard" else null
            )
        )

        // 2b. Secure DNS (Advanced Safety, 1.9.3). A preference, not a
        // pass/fail protection: when off it is reported as informational
        // so it never drags the protection score.
        val dnsState = SecureDnsRuntime.stateFrom(prefs)
        val dnsUri = SecureDnsProviders.resolverUri(dnsState)
        checks.add(
            Check(
                id = "secure_dns",
                title = "Secure DNS",
                description = if (dnsUri != null)
                    "DNS lookups for pages are encrypted (DNS-over-HTTPS via ${SecureDnsProviders.label(dnsState.provider)})."
                else
                    "Off: pages use the device's normal DNS. Turn on a provider under Secure DNS on this screen to encrypt lookups.",
                passed = dnsUri != null,
                fixLabel = null,
                informational = dnsUri == null
            )
        )

        // 3. Password manager. Fail CLOSED: if the check itself throws
        // (DataStore corruption, keystore failure), we must NOT report
        // "passed" — an unverifiable protection is reported as failing so
        // the user sees it and can re-enable.
        val pmOn = try {
            PasswordManager.isEnabled(context)
        } catch (e: Exception) {
            Log.w(TAG, "password-manager check failed", e)
            false
        }
        checks.add(
            Check(
                id = "password_manager",
                title = "Password manager",
                description = if (pmOn)
                    "Click's encrypted password manager is on — logins are saved with a hardware-backed key."
                else
                    "Password manager is off — you won't be offered to save logins.",
                passed = pmOn,
                fixLabel = if (!pmOn) "Turn on" else null
            )
        )

        // Tracking-param stripping.
        val stripOn = prefs[AppSettings.STRIP_TRACKING_PARAMS] ?: true
        checks.add(
            Check(
                id = "strip_params",
                title = "Tracker stripping",
                description = if (stripOn)
                    "utm_*, gclid, fbclid and other tracking parameters are removed from URLs."
                else
                    "Tracking parameters stay in URLs when you open links.",
                passed = stripOn,
                fixLabel = if (!stripOn) "Turn on" else null
            )
        )

        // App updates (manual — opens the real Play listing).
        checks.add(
            Check(
                id = "updates",
                title = "App updates",
                description = "Click can't check versions silently — open the Play Store to see if an update is waiting.",
                passed = true,
                fixLabel = null,
                actionLabel = "Open Play Store",
                informational = true
            )
        )

        return checks
    }

    /** Applies the one-tap fix for a failed check. Returns false if unknown. */
    suspend fun applyFix(context: Context, checkId: String): Boolean {
        return try {
            when (checkId) {
                "https" -> context.dataStore.edit { it[AppSettings.HTTPS_MODE] = "standard" }
                "password_manager" -> {
                    // setEnabled reports success — verify it, don't assume.
                    if (!PasswordManager.setEnabled(context, true)) return false
                }
                "strip_params" -> context.dataStore.edit { it[AppSettings.STRIP_TRACKING_PARAMS] = true }
                else -> return false
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "applyFix($checkId) failed", e)
            false
        }
    }

    fun openPlayListing(context: Context) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "openPlayListing failed", e)
            Toast.makeText(context, "Couldn't open the Play Store", Toast.LENGTH_SHORT).show()
        }
    }
}
