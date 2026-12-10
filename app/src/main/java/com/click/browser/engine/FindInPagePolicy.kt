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
     * stale count can never render nonsense. A non-positive
     * [oneBasedCurrent] with matches present means no match is active yet,
     * so no position is claimed — only the count is shown.
     */
    fun matchLabel(oneBasedCurrent: Int, total: Int): String =
        when {
            total <= 0 -> "No results"
            oneBasedCurrent < 1 -> "$total matches"
            else -> "${oneBasedCurrent.coerceIn(1, total)} of $total"
        }

    /**
     * Label for the find dialog while a search for the current query is
     * still in flight: a pending state is shown instead of whatever stale
     * or zero counts the previous query left behind.
     */
    fun statusLabel(oneBasedCurrent: Int, total: Int, pending: Boolean): String =
        if (pending) "Searching..." else matchLabel(oneBasedCurrent, total)
}
