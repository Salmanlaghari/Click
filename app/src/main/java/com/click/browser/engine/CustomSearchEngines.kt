package com.click.browser.engine

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** A user-added search engine: [template] is a search URL containing `%s`. */
data class CustomSearchEngine(
    val name: String,
    val template: String
)

/**
 * Custom search engines (parity: Firefox/Chrome both let users add their
 * own). Stored per profile in the same DataStore that holds the selected
 * engine, as one JSON array. All validation/encoding lives here as pure
 * functions so it is unit-testable; the store functions are thin wrappers.
 */
object CustomSearchEngines {
    val KEY = stringPreferencesKey("custom_search_engines")
    const val MAX_CUSTOM = 20
    const val PLACEHOLDER = "%s"

    /**
     * Returns a user-readable error, or null when [name]+[template] can be
     * added alongside [existing]. A name may not shadow a built-in engine or
     * another custom engine (selection is by name, so names must be unique).
     */
    fun validate(name: String, template: String, existing: List<CustomSearchEngine>): String? {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return "Give the engine a name."
        if (ModePersonalization.allSearchEngines.any { it.equals(trimmedName, ignoreCase = true) }) {
            return "\"$trimmedName\" is already a built-in engine."
        }
        if (existing.any { it.name.equals(trimmedName, ignoreCase = true) }) {
            return "You already have an engine named \"$trimmedName\"."
        }
        if (existing.size >= MAX_CUSTOM) return "You can add at most $MAX_CUSTOM custom engines."
        val trimmedTemplate = template.trim()
        if (!trimmedTemplate.contains(PLACEHOLDER)) {
            return "The URL must contain $PLACEHOLDER where the search words go."
        }
        val uri = try {
            URI(trimmedTemplate.replace(PLACEHOLDER, "test"))
        } catch (_: Exception) {
            return "That URL doesn't look valid."
        }
        if (uri.scheme != "https" && uri.scheme != "http") {
            return "The URL must start with https:// (or http://)."
        }
        if (uri.host.isNullOrBlank()) return "The URL is missing a website host."
        return null
    }

    /** Substitutes the (already URL-encoded) query into the template. */
    fun buildUrl(template: String, encodedQuery: String): String =
        template.replace(PLACEHOLDER, encodedQuery)

    fun encode(engines: List<CustomSearchEngine>): String {
        val arr = JSONArray()
        engines.forEach { e ->
            arr.put(JSONObject().put("name", e.name).put("template", e.template))
        }
        return arr.toString()
    }

    /** Tolerant decode: malformed entries are skipped, garbage yields empty. */
    fun decode(json: String?): List<CustomSearchEngine> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val out = ArrayList<CustomSearchEngine>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                val template = o.optString("template").trim()
                if (name.isNotEmpty() && template.contains(PLACEHOLDER)) {
                    out.add(CustomSearchEngine(name, template))
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun flow(context: Context, mode: BrowserMode): Flow<List<CustomSearchEngine>> =
        context.profileDataStoreFor(mode).data.map { prefs -> decode(prefs[KEY]) }

    suspend fun add(context: Context, mode: BrowserMode, engine: CustomSearchEngine) {
        context.profileDataStoreFor(mode).edit { prefs ->
            val current = decode(prefs[KEY])
            if (current.none { it.name.equals(engine.name, ignoreCase = true) }) {
                prefs[KEY] = encode(current + engine)
            }
        }
    }

    suspend fun remove(context: Context, mode: BrowserMode, name: String) {
        context.profileDataStoreFor(mode).edit { prefs ->
            prefs[KEY] = encode(decode(prefs[KEY]).filterNot { it.name.equals(name, ignoreCase = true) })
        }
    }
}
