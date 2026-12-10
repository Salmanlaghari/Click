package com.click.browser.engine

internal sealed class FindInPageAction {
    data class Search(val query: String) : FindInPageAction()
    object Clear : FindInPageAction()
}

/** Keeps engine highlights and the dialog lifecycle in sync. */
internal object FindInPagePolicy {

    fun actionForQuery(query: String): FindInPageAction =
        if (query.isBlank()) FindInPageAction.Clear else FindInPageAction.Search(query)

    fun dismiss(clearMatches: () -> Unit, hideDialog: () -> Unit) {
        try {
            clearMatches()
        } finally {
            hideDialog()
        }
    }

    /**
     * "3 of 12"-style position label. [oneBasedCurrent] is the active match
     * as a 1-based index (callers normalise their engine's convention:
     * WebView's find listener reports 0-based ordinals, GeckoView's
     * FinderResult reports 1-based). Out-of-range values are clamped so a
     * stale count can never render nonsense.
     */
    fun matchLabel(oneBasedCurrent: Int, total: Int): String =
        if (total <= 0) "No results"
        else "${oneBasedCurrent.coerceIn(1, total)} of $total"
}
