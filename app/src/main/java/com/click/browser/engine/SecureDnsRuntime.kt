package com.click.browser.engine

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoRuntime

/** Immutable snapshot of the user's Secure DNS choice. */
data class SecureDnsState(
    val provider: String = SecureDnsProviders.OFF,
    val customUri: String = ""
)

/**
 * Secure DNS (DNS-over-HTTPS) providers for web traffic inside Click.
 *
 * Pure mapping layer: a provider id resolves to a resolver URI, and the
 * pair (provider, custom URI) resolves to the Gecko engine values —
 * `GeckoRuntimeSettings.setTrustedRecursiveResolverMode` uses the
 * network.trr.mode values (0 = off, 2 = first: DoH first with a native
 * fallback, 3 = only). Click always uses FIRST so a dead resolver can
 * never take browsing down with it.
 *
 * This is deliberately separate from the V9 DNS Shield: the Shield is a
 * system-wide, VPN-based DNS changer; Secure DNS here only affects name
 * resolution inside Click's Gecko engine and uses no VPN slot.
 */
object SecureDnsProviders {
    const val OFF = "off"
    const val CLOUDFLARE = "cloudflare"
    const val GOOGLE = "google"
    const val NEXTDNS = "nextdns"
    const val CUSTOM = "custom"

    val ALL: List<String> = listOf(OFF, CLOUDFLARE, GOOGLE, NEXTDNS, CUSTOM)

    fun normalize(id: String?): String =
        id?.trim()?.lowercase()?.takeIf { it in ALL } ?: OFF

    fun label(id: String): String = when (normalize(id)) {
        CLOUDFLARE -> "Cloudflare"
        GOOGLE -> "Google"
        NEXTDNS -> "NextDNS"
        CUSTOM -> "Custom"
        else -> "Off"
    }

    /** The DNS-over-HTTPS resolver URI for [state], or null when Secure
     *  DNS is off (or the custom URI is not a usable https endpoint). */
    fun resolverUri(state: SecureDnsState): String? = when (normalize(state.provider)) {
        CLOUDFLARE -> "https://cloudflare-dns.com/dns-query"
        GOOGLE -> "https://dns.google/dns-query"
        NEXTDNS -> "https://dns.nextdns.io/dns-query"
        CUSTOM -> state.customUri.trim().takeIf { isUsableResolverUri(it) }
        else -> null
    }

    /** A custom resolver must be an https URL with a host — anything else
     *  would silently break name resolution, so it is treated as off. */
    fun isUsableResolverUri(uri: String): Boolean {
        if (!uri.startsWith("https://")) return false
        val authority = uri.removePrefix("https://").substringBefore('/')
        if (authority.any { it.isWhitespace() }) return false
        if (authority.startsWith("[")) {
            // IPv6 literal, e.g. https://[2001:db8::1]/dns-query — the
            // dot rule for hostnames must not reject it (Kilo
            // suggestion on PR #282, verified here).
            return authority.substringAfter("[").substringBefore("]").contains(':')
        }
        return authority.substringBefore(':').contains('.')
    }

    /** network.trr.mode for [state]: FIRST (2) when a resolver is
     *  configured, OFF (0) otherwise. */
    fun trrMode(state: SecureDnsState): Int = if (resolverUri(state) != null) 2 else 0
}

/**
 * Owns the live Secure DNS state and pushes it into the Gecko engine.
 * Mirrors [ProtectionRuntime]: the runtime is seeded from [current] at
 * creation (see ExtensionBrowserRuntime), persisted values are read on
 * IO only and applied live when they land, and every later change goes
 * through the same live setters — no runtime restart.
 */
object SecureDnsRuntime {

    private const val TAG = "SecureDnsRuntime"

    @Volatile
    var current: SecureDnsState = SecureDnsState()
        private set

    @Volatile
    var persistedLoaded: Boolean = false
        private set

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val loadLock = Any()
    private var loadInFlight = false
    private val pendingLoadCallbacks = mutableListOf<(SecureDnsState) -> Unit>()

    fun update(state: SecureDnsState) {
        current = state
        persistedLoaded = true
    }

    /** Maps one DataStore snapshot to a [SecureDnsState]. */
    internal fun stateFrom(prefs: Preferences?): SecureDnsState = SecureDnsState(
        provider = SecureDnsProviders.normalize(prefs?.get(AppSettings.SECURE_DNS_PROVIDER)),
        customUri = prefs?.get(AppSettings.SECURE_DNS_CUSTOM_URI) ?: ""
    )

    /** Reads the persisted Secure DNS choice from disk (suspending; IO). */
    suspend fun loadPersisted(context: Context): SecureDnsState {
        val prefs = runCatching { context.dataStore.data.first() }.getOrNull()
        return stateFrom(prefs)
    }

    /** Applies [state] to an already-running runtime via the live setters. */
    fun applyToRuntime(runtime: GeckoRuntime, state: SecureDnsState) {
        runCatching {
            val settings = runtime.settings
            settings.setTrustedRecursiveResolverMode(SecureDnsProviders.trrMode(state))
            SecureDnsProviders.resolverUri(state)?.let { uri ->
                settings.setTrustedRecursiveResolverUri(uri)
            }
        }
    }

    /**
     * Makes sure the persisted choice is loaded, without ever blocking
     * the caller. Concurrent callers coalesce; callbacks run on an IO
     * thread — hop to the main thread before touching Gecko state.
     */
    fun ensurePersistedLoaded(context: Context, onLoaded: (SecureDnsState) -> Unit = {}) {
        if (persistedLoaded) {
            onLoaded(current)
            return
        }
        val shouldStart = synchronized(loadLock) {
            pendingLoadCallbacks += onLoaded
            if (loadInFlight) {
                false
            } else {
                loadInFlight = true
                true
            }
        }
        if (!shouldStart) return
        val appContext = context.applicationContext
        ioScope.launch {
            val state = runCatching { loadPersisted(appContext) }.getOrElse { current }
            if (!persistedLoaded) update(state)
            val callbacks = synchronized(loadLock) {
                loadInFlight = false
                pendingLoadCallbacks.toList().also { pendingLoadCallbacks.clear() }
            }
            val effective = current
            callbacks.forEach { callback ->
                runCatching { callback(effective) }
                    .onFailure { Log.w(TAG, "Persisted-load callback failed", it) }
            }
        }
    }
}
