package com.click.browser.engine.vpn

import org.json.JSONObject

/**
 * A VPN server entry — manual custom servers only.
 *
 * Servers are stored on this device only. There is no built-in server
 * and connecting is not supported in this build yet.
 */
data class VpnServer(
    val id: String,
    val name: String,
    val countryCode: String, // ISO 3166-1 alpha-2, or "" when unknown
    val flagEmoji: String,
    val kind: ServerKind,
    /** The raw config: the user's proxy URL. */
    val config: String,
) {
    enum class ServerKind { CUSTOM }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("cc", countryCode)
        .put("flag", flagEmoji)
        .put("kind", kind.name)
        .put("config", config)

    companion object {
        fun fromJson(o: JSONObject): VpnServer = VpnServer(
            id = o.getString("id"),
            name = o.getString("name"),
            countryCode = o.optString("cc", ""),
            flagEmoji = o.optString("flag", "\uD83C\uDF10"),
            kind = try {
                ServerKind.valueOf(o.getString("kind"))
            } catch (_: Exception) {
                ServerKind.CUSTOM
            },
            config = o.getString("config"),
        )
    }
}
