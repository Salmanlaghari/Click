package com.click.browser.ui.screens

/** User-facing storage copy for the browser's per-profile tab-engine policy. */
internal object PrivateBrowsingDisclosurePolicy {

    const val profileWebViewStorageScopeDescription =
        "this Click profile's Android System WebView storage"

    const val cookieManagerScopeDescription =
        "WebView cookies · current profile only"

    fun engineDefaultsDescription(): String =
        "Simple profile tabs use Chromium (Android System WebView) by default; " +
            "Advance, Developer and Power tabs use Firefox (GeckoView). " +
            "Private tabs run in GeckoView private mode in every profile."

    // Private tabs run as Gecko private sessions (1.8.7 overhaul, A-list #4):
    // their storage is a separate temporary store that the engine discards
    // when the private session ends — unlike the old shared WebView profile
    // storage, which closing a tab never cleared.
    val privateTabStorageDescription: String =
        "Private-tab visits are not recorded in local history; private tabs are excluded from session restore and Recent tabs. " +
            "Private tabs run in GeckoView private mode with their own temporary storage, separate from regular tabs. " +
            "Cookies and site data from private tabs are discarded when the private session ends. " +
            "Marking an existing tab private does not remove history or site data recorded before it was marked. " +
            "Websites and network providers may still observe parts of your activity; private tabs are not anonymous."

    val aboutPrivateTabStorageDescription: String =
        "Private tabs run in GeckoView private mode; their cookies and site data are kept separate from regular tabs and discarded when the private session ends."
}
