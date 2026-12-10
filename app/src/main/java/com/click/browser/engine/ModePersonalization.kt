package com.click.browser.engine

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-mode personalization for the four browser-data profiles.
 *
 * Each profile can have its own home shortcuts and search preference:
 * - its own home quick-sites (Simple = everyday sites, Developer = dev tools,
 *   Power = general browsing and productivity sites,
 *   Advance = minimal fresh-space starter set)
 * - its own default search engine (user-changeable per mode)
 *
 * Storage is per-profile (see [profileDataStoreFor]): Simple / Developer /
 * Power share the legacy store keyed by mode, Advance has its own store that
 * starts from these defaults.
 *
 * Quick sites are fully user-customizable (add / edit / remove); the stored
 * list is seeded from the per-mode defaults on first run.
 */
data class QuickSiteDef(
    val label: String,
    val url: String,
    val bgArgb: Long,
    val glyph: String,
    val glyphColorArgb: Long
)

object ModePersonalization {

    // ------------------------------------------------------------------
    // Search engines
    // ------------------------------------------------------------------

    /** Sensible default search engine per mode (Prince's requirement). */
    fun defaultSearchEngine(mode: BrowserMode): String = when (mode) {
        BrowserMode.SIMPLE -> "Google"
        BrowserMode.DEVELOPER -> "DuckDuckGo"
        BrowserMode.HACK -> "Brave Search"
        BrowserMode.ADVANCED -> "Perplexity"
    }

    /**
     * Every search engine Click knows how to query, across all modes.
     * The address-bar engine picker offers this full list (Prince, 13 Nov:
     * tapping the engine icon must show ALL engines); Settings keeps the
     * shorter per-mode shortlist below.
     */
    val allSearchEngines: List<String> = listOf(
        "Google", "Bing", "Yahoo", "DuckDuckGo", "Yandex",
        "Baidu", "Brave Search", "Startpage", "Perplexity"
    )

    /** Engines offered per mode in Settings (default first). */
    fun searchEngines(mode: BrowserMode): List<String> = when (mode) {
        BrowserMode.SIMPLE -> listOf("Google", "Bing", "Yahoo", "DuckDuckGo")
        BrowserMode.DEVELOPER -> listOf("DuckDuckGo", "Google", "Bing", "Yandex")
        BrowserMode.HACK -> listOf("Brave Search", "Startpage", "DuckDuckGo", "Perplexity")
        BrowserMode.ADVANCED -> listOf("Perplexity", "Google", "Brave Search", "Startpage")
    }

    /**
     * Builds the search URL for an engine name, resolving user-added custom
     * engines from [customs] first. [encodedQuery] must already be
     * URL-encoded. Legacy names from earlier builds are mapped too.
     */
    fun searchUrl(
        engine: String,
        encodedQuery: String,
        customs: List<CustomSearchEngine> = emptyList()
    ): String {
        // Case-insensitive to match validation/add/remove in
        // CustomSearchEngines: a saved selection whose casing differs from
        // the stored engine name must still resolve to that engine.
        customs.firstOrNull { it.name.equals(engine, ignoreCase = true) }?.let {
            return CustomSearchEngines.buildUrl(it.template, encodedQuery)
        }
        return builtinSearchUrl(engine, encodedQuery)
    }

    private fun builtinSearchUrl(engine: String, encodedQuery: String): String = when (engine) {
        "Google" -> "https://www.google.com/search?q=$encodedQuery"
        "Bing" -> "https://www.bing.com/search?q=$encodedQuery"
        "Yahoo" -> "https://search.yahoo.com/search?p=$encodedQuery"
        "DuckDuckGo" -> "https://duckduckgo.com/?q=$encodedQuery"
        "Yandex" -> "https://yandex.com/search/?text=$encodedQuery"
        "Baidu" -> "https://www.baidu.com/s?wd=$encodedQuery"
        "Brave Search" -> "https://search.brave.com/search?q=$encodedQuery"
        "Startpage", "Deep Search" -> "https://www.startpage.com/sp/search?query=$encodedQuery"
        "Perplexity", "AI Search", "integrated AI search" -> "https://www.perplexity.ai/search?q=$encodedQuery"
        else -> "https://www.google.com/search?q=$encodedQuery"
    }

    // ------------------------------------------------------------------
    // Default quick sites per mode
    // ------------------------------------------------------------------

    fun defaultQuickSites(mode: BrowserMode): List<QuickSiteDef> = when (mode) {
        BrowserMode.SIMPLE -> listOf(
            QuickSiteDef("Google", "https://google.com", 0xFF4285F4, "G", 0xFFFFFFFF),
            QuickSiteDef("YouTube", "https://youtube.com", 0xFFFF0000, "▶", 0xFFFFFFFF),
            QuickSiteDef("Facebook", "https://facebook.com", 0xFF1877F2, "f", 0xFFFFFFFF),
            QuickSiteDef("Wikipedia", "https://wikipedia.org", 0xFFF5F5F5, "W", 0xFF333333),
            QuickSiteDef("Amazon", "https://amazon.com", 0xFF232F3E, "a", 0xFFFF9900),
            QuickSiteDef("Instagram", "https://instagram.com", 0xFFE4405F, "◉", 0xFFFFFFFF),
            QuickSiteDef("X", "https://x.com", 0xFF111111, "𝕏", 0xFFFFFFFF)
        )
        BrowserMode.DEVELOPER -> listOf(
            QuickSiteDef("GitHub", "https://github.com", 0xFF24292F, "G", 0xFFFFFFFF),
            QuickSiteDef("Stack Overflow", "https://stackoverflow.com", 0xFFF48024, "S", 0xFFFFFFFF),
            QuickSiteDef("MDN", "https://developer.mozilla.org", 0xFF1B1B1B, "M", 0xFFFFFFFF),
            QuickSiteDef("Android", "https://developer.android.com", 0xFF3DDC84, "A", 0xFF111111),
            QuickSiteDef("Kotlin", "https://kotlinlang.org", 0xFF7F52FF, "K", 0xFFFFFFFF),
            QuickSiteDef("Android Studio", "https://developer.android.com/studio", 0xFF3DDC84, "A", 0xFF111111),
            QuickSiteDef("CodePen", "https://codepen.io", 0xFF131417, "C", 0xFFFFFFFF)
        )
        // Power mode uses general-purpose productivity and learning shortcuts.
        BrowserMode.HACK -> listOf(
            QuickSiteDef("Google", "https://google.com", 0xFF4285F4, "G", 0xFFFFFFFF),
            QuickSiteDef("DuckDuckGo", "https://duckduckgo.com", 0xFFDE5833, "D", 0xFFFFFFFF),
            QuickSiteDef("GitHub", "https://github.com", 0xFF24292F, "G", 0xFFFFFFFF),
            QuickSiteDef("Wikipedia", "https://wikipedia.org", 0xFFF5F5F5, "W", 0xFF333333),
            QuickSiteDef("MDN", "https://developer.mozilla.org", 0xFF1B1B1B, "M", 0xFFFFFFFF),
            QuickSiteDef("YouTube", "https://youtube.com", 0xFFFF0000, "▶", 0xFFFFFFFF),
            QuickSiteDef("Stack Overflow", "https://stackoverflow.com", 0xFFF48024, "S", 0xFFFFFFFF)
        )
        // Click Advance: minimal fresh-space starter set for research and study.
        BrowserMode.ADVANCED -> listOf(
            QuickSiteDef("arXiv", "https://arxiv.org", 0xFFB31B1B, "a", 0xFFFFFFFF),
            QuickSiteDef("Perplexity", "https://www.perplexity.ai", 0xFF202020, "P", 0xFFFFFFFF),
            QuickSiteDef("GitHub", "https://github.com", 0xFF24292F, "G", 0xFFFFFFFF),
            QuickSiteDef("Wikipedia", "https://wikipedia.org", 0xFFF5F5F5, "W", 0xFF333333)
        )
    }

    // ------------------------------------------------------------------
    // Persistence (DataStore)
    // ------------------------------------------------------------------

    private fun sitesKey(mode: BrowserMode) =
        stringPreferencesKey("quick_sites_${mode.name.lowercase()}")

    private fun engineKey(mode: BrowserMode) =
        stringPreferencesKey("search_engine_${mode.name.lowercase()}")

    private fun encode(sites: List<QuickSiteDef>): String {
        val arr = JSONArray()
        for (s in sites) {
            arr.put(
                JSONObject()
                    .put("label", s.label)
                    .put("url", s.url)
                    .put("bg", s.bgArgb)
                    .put("glyph", s.glyph)
                    .put("fg", s.glyphColorArgb)
            )
        }
        return arr.toString()
    }

    private fun decode(json: String?): List<QuickSiteDef>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                QuickSiteDef(
                    label = o.getString("label"),
                    url = o.getString("url"),
                    bgArgb = o.getLong("bg"),
                    glyph = o.optString("glyph", "?"),
                    glyphColorArgb = o.optLong("fg", 0xFFFFFFFF)
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Reactive per-mode quick sites (seeded from defaults on first run). */
    fun quickSitesFlow(context: Context, mode: BrowserMode): Flow<List<QuickSiteDef>> =
        context.profileDataStoreFor(mode).data.map { prefs ->
            decode(prefs[sitesKey(mode)]) ?: defaultQuickSites(mode)
        }

    private suspend fun saveSites(context: Context, mode: BrowserMode, sites: List<QuickSiteDef>) {
        context.profileDataStoreFor(mode).edit { prefs -> prefs[sitesKey(mode)] = encode(sites) }
    }

    private suspend fun currentSites(context: Context, mode: BrowserMode): List<QuickSiteDef> =
        decode(context.profileDataStoreFor(mode).data.first()[sitesKey(mode)]) ?: defaultQuickSites(mode)

    suspend fun addQuickSite(context: Context, mode: BrowserMode, site: QuickSiteDef) {
        val sites = currentSites(context, mode).toMutableList()
        // Replace same-label entry, else append.
        val idx = sites.indexOfFirst { it.label.equals(site.label, ignoreCase = true) }
        if (idx >= 0) sites[idx] = site else sites.add(site)
        saveSites(context, mode, sites)
    }

    suspend fun removeQuickSite(context: Context, mode: BrowserMode, label: String) {
        saveSites(context, mode, currentSites(context, mode).filterNot {
            it.label.equals(label, ignoreCase = true)
        })
    }

    suspend fun resetQuickSites(context: Context, mode: BrowserMode) {
        saveSites(context, mode, defaultQuickSites(mode))
    }

    /** Reactive per-mode search engine. */
    fun searchEngineFlow(context: Context, mode: BrowserMode): Flow<String> =
        context.profileDataStoreFor(mode).data.map { prefs ->
            val saved = prefs[engineKey(mode)]
            // Any known engine is honoured (the address-bar picker offers
            // the full list, not just this mode's Settings shortlist). A
            // user-added custom engine name is honoured too.
            val customs = CustomSearchEngines.decode(prefs[CustomSearchEngines.KEY])
            if (saved != null &&
                (allSearchEngines.contains(saved) || customs.any { it.name == saved })
            ) saved
            else defaultSearchEngine(mode)
        }

    suspend fun getSearchEngine(context: Context, mode: BrowserMode): String =
        searchEngineFlow(context, mode).first()

    suspend fun setSearchEngine(context: Context, mode: BrowserMode, engine: String) {
        context.profileDataStoreFor(mode).edit { prefs -> prefs[engineKey(mode)] = engine }
    }
}
