package com.click.browser.engine

/**
 * Pure-Kotlin policy helpers for browser settings.
 * No Android dependencies so this can be unit-tested on the JVM.
 */
object BrowserSettingsPolicy {

    enum class SavePasswordMode { ASK, NEVER }

    fun normalizeSavePasswordMode(value: String?): SavePasswordMode =
        if (value?.trim()?.lowercase() == "never") SavePasswordMode.NEVER else SavePasswordMode.ASK

    fun savePasswordModeValue(mode: SavePasswordMode): String = when (mode) {
        SavePasswordMode.ASK -> "ask"
        SavePasswordMode.NEVER -> "never"
    }

    /**
     * Whether to offer to save a password for [host].
     * Never offered in NEVER mode, for blank hosts, or for exception hosts.
     * Host/exception comparison is case-insensitive, ignores a trailing dot,
     * and ignores a leading "www." on both sides.
     */
    fun shouldOfferPasswordSave(
        mode: SavePasswordMode,
        host: String?,
        exceptions: Set<String>
    ): Boolean {
        if (mode == SavePasswordMode.NEVER) return false
        if (host.isNullOrBlank()) return false
        val canonicalHost = canonicalForComparison(host) ?: return false
        val isExcepted = exceptions.any { canonicalForComparison(it) == canonicalHost }
        return !isExcepted
    }

    /**
     * Normalize a user-entered exception host, or return null if invalid.
     * Trims, lowercases, strips scheme/path/port and a leading "www.",
     * and strips a trailing dot. Requires at least one dot.
     */
    fun normalizeExceptionHost(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim().lowercase()
        if (trimmed.isBlank()) return null
        if (trimmed.any { it.isWhitespace() }) return null

        var host = stripSchemeAndAuthority(trimmed)
        host = host.removeSuffix(".")
        host = host.removePrefix("www.")
        host = host.removeSuffix(".")

        if (host.isBlank()) return null
        if (!host.contains('.')) return null
        if (host.any { it.isWhitespace() }) return null

        val labels = host.split('.')
        val isValid = labels.all { label ->
            label.isNotEmpty() &&
                !label.startsWith('-') &&
                !label.endsWith('-') &&
                label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }
        }
        return if (isValid) host else null
    }

    enum class OpenLinksMode { ASK, OPEN, NEVER }

    fun normalizeOpenLinksMode(value: String?): OpenLinksMode = when (value?.trim()?.lowercase()) {
        "open" -> OpenLinksMode.OPEN
        "never" -> OpenLinksMode.NEVER
        else -> OpenLinksMode.ASK
    }

    fun openLinksModeValue(mode: OpenLinksMode): String = when (mode) {
        OpenLinksMode.ASK -> "ask"
        OpenLinksMode.OPEN -> "open"
        OpenLinksMode.NEVER -> "never"
    }

    enum class LinkLaunch { LAUNCH_NOW, ASK_FIRST, BLOCK }

    fun linkLaunch(mode: OpenLinksMode, hasUserGesture: Boolean): LinkLaunch = when (mode) {
        OpenLinksMode.NEVER -> LinkLaunch.BLOCK
        OpenLinksMode.OPEN -> LinkLaunch.LAUNCH_NOW
        OpenLinksMode.ASK -> if (hasUserGesture) LinkLaunch.LAUNCH_NOW else LinkLaunch.ASK_FIRST
    }

    enum class DownloadDeleteMode { ASK, DELETE_FILE, HISTORY_ONLY }

    fun normalizeDownloadDeleteMode(value: String?): DownloadDeleteMode =
        when (value?.trim()?.lowercase()) {
            "file" -> DownloadDeleteMode.DELETE_FILE
            "history" -> DownloadDeleteMode.HISTORY_ONLY
            else -> DownloadDeleteMode.ASK
        }

    fun downloadDeleteModeValue(mode: DownloadDeleteMode): String = when (mode) {
        DownloadDeleteMode.ASK -> "ask"
        DownloadDeleteMode.DELETE_FILE -> "file"
        DownloadDeleteMode.HISTORY_ONLY -> "history"
    }

    enum class DownloadDeleteAction { ASK_USER, DELETE_FILE_AND_HISTORY, HISTORY_ONLY }

    fun downloadDeleteAction(mode: DownloadDeleteMode): DownloadDeleteAction = when (mode) {
        DownloadDeleteMode.ASK -> DownloadDeleteAction.ASK_USER
        DownloadDeleteMode.DELETE_FILE -> DownloadDeleteAction.DELETE_FILE_AND_HISTORY
        DownloadDeleteMode.HISTORY_ONLY -> DownloadDeleteAction.HISTORY_ONLY
    }

    /** Canonical form used only for exception comparison (dot not required). */
    private fun canonicalForComparison(raw: String): String? {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isBlank()) return null
        var host = stripSchemeAndAuthority(trimmed)
        host = host.removeSuffix(".")
        host = host.removePrefix("www.")
        host = host.removeSuffix(".")
        return host.takeIf { it.isNotBlank() }
    }

    /** Strips scheme, path/query/fragment, userinfo, and port from a host-like string. */
    private fun stripSchemeAndAuthority(input: String): String {
        var result = input
        result = when {
            result.startsWith("http://") -> result.removePrefix("http://")
            result.startsWith("https://") -> result.removePrefix("https://")
            else -> result
        }
        val pathStart = result.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (pathStart >= 0) result = result.substring(0, pathStart)
        val at = result.lastIndexOf('@')
        if (at >= 0) result = result.substring(at + 1)
        val colon = result.indexOf(':')
        if (colon >= 0) result = result.substring(0, colon)
        return result
    }
}
