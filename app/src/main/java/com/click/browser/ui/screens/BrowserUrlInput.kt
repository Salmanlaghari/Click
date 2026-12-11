package com.click.browser.ui.screens

import java.net.URLEncoder

/** Formats address-bar text while preserving explicit HTTP(S) URLs exactly as entered. */
internal fun formatBrowserInputUrl(
    input: String,
    searchEngine: String,
    buildSearchUrl: (engine: String, encodedQuery: String) -> String
): String {
    val trimmed = input.trim()
    if (trimmed.startsWith("click://", ignoreCase = true)) {
        return trimmed.lowercase()
    }
    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        return trimmed
    }
    if (trimmed.contains(".") && !trimmed.contains(" ")) {
        return "https://$trimmed"
    }
    val query = URLEncoder.encode(trimmed, "UTF-8")
    return buildSearchUrl(searchEngine, query)
}

/**
 * Display form of [url] for the address bar when it is NOT being edited:
 * host only (scheme, path, query and a leading "www." are dropped; a
 * non-default port stays, since it is part of where the page lives), so the
 * site name is the whole label — the locked clean address bar. Non-HTTP(S)
 * values (blank, about:, click://…) pass through unchanged. Tapping the bar
 * switches back to the full URL for editing — this function is display-only
 * and never used to navigate.
 */
internal fun displayUrlForBar(url: String): String {
    val trimmed = url.trim()
    val schemeEnd = trimmed.indexOf("://")
    if (schemeEnd < 0) return trimmed
    val scheme = trimmed.substring(0, schemeEnd)
    // Extension pages carry an opaque moz-extension://<uuid>/… URL that is
    // pure noise in the bar (Prince, 30 Nov 2026: "address bar clean nahi
    // hai"). The bar shows a clean label instead; CompactBrowseBar prefers
    // the caller-supplied pageLabel (the extension's name) when it has one.
    if (scheme.equals("moz-extension", ignoreCase = true)) return "Extension"
    if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
        return trimmed
    }
    val rest = trimmed.substring(schemeEnd + 3)
    // Authority = up to the first path/query/fragment delimiter; drop any
    // userinfo ("user@host") so only the host (plus port) is shown.
    val authority = rest.takeWhile { it != '/' && it != '?' && it != '#' }
    val host = authority.substringAfterLast('@')
    return if (host.startsWith("www.", ignoreCase = true)) host.substring(4) else host
}
