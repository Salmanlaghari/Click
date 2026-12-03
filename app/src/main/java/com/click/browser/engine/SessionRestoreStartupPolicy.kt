package com.click.browser.engine

/** The UI action to take for the current profile's saved session at startup. */
internal enum class SessionRestoreStartupAction {
    NONE,
    AUTOMATIC_RESTORE
}

/** Restore the current profile's saved tabs; explicit clear-on-exit remains
 * authoritative, and the user's restore-on-startup preference (Settings →
 * Tabs, default ON) gates the whole restore. */
internal fun sessionRestoreStartupAction(
    savedTabCount: Int,
    clearOnExit: Boolean,
    restoreEnabled: Boolean = true
): SessionRestoreStartupAction =
    if (!restoreEnabled || clearOnExit || savedTabCount <= 0) {
        SessionRestoreStartupAction.NONE
    } else {
        SessionRestoreStartupAction.AUTOMATIC_RESTORE
    }

/**
 * On a plain launch (no external link), the restored tab list gets the
 * mode's home tab ("about:blank") prepended, so the dashboard is always
 * present as the first tab and one tap away via the Home button.
 *
 * The home tab is PREPENDED, not selected: the previously active restored
 * tab stays in front, so a returning user lands back on the page they
 * left (Chrome parity; Prince's device report, 29 Nov 2026). An earlier
 * design selected the home tab at every launch (the 1.7.0 fix: restored
 * pages hid the dashboards entirely, because a home tab can never be
 * part of a saved snapshot — SessionRestore only persists http/https
 * URLs) — but that read as "my page is gone" whenever the app was
 * relaunched after a minimise, so selection now stays with the user's
 * tab. An external link that explicitly opened Click ([startViewUrl]
 * != null) gets no home tab prepended; the link lands in front instead.
 */
internal fun shouldPrependHomeTab(startViewUrl: String?): Boolean =
    startViewUrl == null
