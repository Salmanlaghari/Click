package com.click.browser.engine.vpn

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.click.browser.engine.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * Storage-only controller for manual VPN servers.
 *
 * No tunnel connection, no built-in servers, no V9 Shield conflict checks.
 * Servers are persisted in DataStore under [KEY_SELECTED_SERVER] and
 * [KEY_CUSTOM_SERVERS].
 */
object VpnController {

    private const val TAG = "VpnCtrl"

    private val KEY_SELECTED_SERVER = stringPreferencesKey("vpn_selected_server_id")
    private val KEY_CUSTOM_SERVERS = stringPreferencesKey("vpn_custom_servers_json")

    /** Returns only user-added custom servers (no built-in entries). */
    suspend fun getServers(context: Context): List<VpnServer> = getCustomServers(context)

    suspend fun getSelectedServer(context: Context): VpnServer? = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val id = prefs[KEY_SELECTED_SERVER]
        val servers = getServers(context)
        servers.find { it.id == id } ?: servers.firstOrNull()
    }

    suspend fun selectServer(context: Context, id: String) {
        withContext(Dispatchers.IO) {
            context.dataStore.edit { it[KEY_SELECTED_SERVER] = id }
        }
    }

    suspend fun addCustomServer(
        context: Context, name: String, proxyUrl: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isSupportedCustomServerLink(proxyUrl)) return@withContext false
        val server = VpnServer(
            id = "custom-${System.currentTimeMillis()}",
            name = name.ifBlank { "Custom server" },
            countryCode = "",
            flagEmoji = "\uD83C\uDF10",
            kind = VpnServer.ServerKind.CUSTOM,
            config = proxyUrl,
        )
        val updated = getCustomServers(context) + server
        saveCustomServers(context, updated)
        true
    }

    /**
     * Replaces the name/config of an existing custom server. Returns false
     * when the id is unknown or the new link is not supported.
     */
    suspend fun updateCustomServer(
        context: Context, id: String, name: String, proxyUrl: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isSupportedCustomServerLink(proxyUrl)) return@withContext false
        val current = getCustomServers(context)
        if (current.none { it.id == id }) return@withContext false
        val updated = current.map { server ->
            if (server.id == id) {
                server.copy(
                    name = name.ifBlank { server.name },
                    config = proxyUrl,
                )
            } else server
        }
        saveCustomServers(context, updated)
        true
    }

    suspend fun removeCustomServer(context: Context, id: String) {
        withContext(Dispatchers.IO) {
            val updated = getCustomServers(context).filter { it.id != id }
            saveCustomServers(context, updated)
            val prefs = context.dataStore.data.first()
            if (prefs[KEY_SELECTED_SERVER] == id) {
                val nextId = updated.firstOrNull()?.id
                context.dataStore.edit {
                    if (nextId == null) {
                        it.remove(KEY_SELECTED_SERVER)
                    } else {
                        it[KEY_SELECTED_SERVER] = nextId
                    }
                }
            }
        }
    }

    /**
     * Quick client-side sanity check for a manual proxy link.
     * vless://: VlessLink.parse succeeds; reality needs publicKey.
     * trojan://: host, userinfo present, and port optional (defaults to 443).
     * vmess:// / ss://: payload after :// is at least 8 chars, no spaces.
     * anything else: false.
     */
    fun isSupportedCustomServerLink(link: String): Boolean {
        val trimmed = link.trim()
        return when {
            trimmed.startsWith("vless://", ignoreCase = true) -> {
                val parsed = VlessLink.parse(trimmed)
                parsed != null && (parsed.security != "reality" || parsed.publicKey.isNotBlank())
            }
            trimmed.startsWith("trojan://", ignoreCase = true) -> {
                try {
                    val uri = URI(trimmed)
                    !uri.host.isNullOrBlank() && (uri.port == -1 || uri.port in 1..65535) && !uri.userInfo.isNullOrBlank()
                } catch (_: Exception) {
                    false
                }
            }
            trimmed.startsWith("vmess://", ignoreCase = true) || trimmed.startsWith("ss://", ignoreCase = true) -> {
                val payload = trimmed.substringAfter("://")
                payload.length >= 8 && !payload.contains(' ')
            }
            else -> false
        }
    }

    private suspend fun getCustomServers(context: Context): List<VpnServer> {
        return try {
            val prefs = context.dataStore.data.first()
            val raw = prefs[KEY_CUSTOM_SERVERS].orEmpty()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            List(arr.length()) { VpnServer.fromJson(arr.getJSONObject(it)) }
        } catch (t: Throwable) {
            Log.w(TAG, "Custom servers parse failed", t)
            emptyList()
        }
    }

    private suspend fun saveCustomServers(context: Context, servers: List<VpnServer>) {
        val arr = JSONArray()
        servers.forEach { arr.put(it.toJson()) }
        context.dataStore.edit { prefs ->
            prefs[KEY_CUSTOM_SERVERS] = arr.toString()
        }
    }
}
