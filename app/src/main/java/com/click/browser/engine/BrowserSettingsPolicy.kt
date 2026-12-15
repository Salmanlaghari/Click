package com.click.browser.engine

import java.net.IDN
import java.net.Inet6Address
import java.net.InetAddress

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
     * Trims, lowercases, strips scheme/path/port and a trailing dot.
     * A leading "www." is intentionally NOT stripped here: canonical
     * comparison strips exactly one "www." on both sides, so storing
     * "www.example.com" (and even "www.www.example.com") is idempotent
     * and double-www hosts match themselves but not the bare host.
     * Unicode IDN labels are converted to punycode (IDN.toASCII, no
     * ALLOW_UNASSIGNED) so unicode and xn-- forms are equivalent.
     * Labels containing '_' are accepted consistently in both normalize
     * and canonical forms (e.g. _dmarc.example.com), so they can match.
     * Accepts valid IPv4 and bracketed/bare IPv6 (returned bracketed,
     * canonical/compressed). Rejects oversized labels/totals, all-numeric
     * TLDs, invalid/alternate IPv4 forms.
     */
    fun normalizeExceptionHost(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim().lowercase()
        if (trimmed.isBlank()) return null
        if (trimmed.any { it.isWhitespace() }) return null

        val stripped = stripSchemeAndAuthority(trimmed)
        if (stripped.isBlank()) return null

        // IPv6 (bracketed from stripSchemeAndAuthority, incl. bare input).
        if (stripped.startsWith("[") && stripped.endsWith("]")) {
            val inside = stripped.substring(1, stripped.length - 1)
            val canonical = canonicalIpv6(inside) ?: return null
            return "[$canonical]"
        }
        if (stripped.contains(':')) return null

        var host = stripped.removeSuffix(".")
        if (host.isBlank()) return null
        if (host.any { it.isWhitespace() }) return null

        // A dot is required (after the one www. that canonical strips,
        // so "localhost"/"www.localhost" are rejected but
        // "www.example.com" and "www.www.example.com" are accepted).
        val withoutWww = host.removePrefix("www.")
        if (!withoutWww.contains('.')) return null

        val rawLabels = host.split('.')
        if (rawLabels.any { it.isEmpty() }) return null

        // IDNA-convert each label to punycode/ASCII.
        val labels = mutableListOf<String>()
        for (label in rawLabels) {
            val ascii = toAsciiLabel(label) ?: return null
            labels.add(ascii)
        }
        host = labels.joinToString(".")

        if (host.length > 253) return null
        if (labels.any { it.isEmpty() || it.length > 63 }) return null

        val isValidLabelChars = labels.all { label ->
            !label.startsWith('-') &&
                !label.endsWith('-') &&
                label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
        }
        if (!isValidLabelChars) return null

        // Alternate / invalid numeric IP forms.
        val allNumericOrHex = labels.all { label ->
            label.all { it in '0'..'9' } || label.matches(Regex("0x[0-9a-f]+"))
        }
        val hasHexLabel = labels.any { it.matches(Regex("0x[0-9a-f]+")) }
        val isValidIpv4 = labels.size == 4 && labels.all { label ->
            label.all { it in '0'..'9' } &&
                (label.length == 1 || !label.startsWith("0")) &&
                (label.toIntOrNull()?.let { it in 0..255 } == true)
        }
        if (hasHexLabel && allNumericOrHex) return null
        if (labels.all { it.all { c -> c in '0'..'9' } } && !isValidIpv4) return null
        if (isValidIpv4) return host

        // Reject all-numeric TLD (valid IPv4 already returned above).
        if (labels.last().all { it in '0'..'9' }) return null

        return host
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
        if (trimmed.any { it.isWhitespace() }) return null
        val stripped = stripSchemeAndAuthority(trimmed)
        if (stripped.isBlank()) return null

        if (stripped.startsWith("[") && stripped.endsWith("]")) {
            val inside = stripped.substring(1, stripped.length - 1)
            val canonical = canonicalIpv6(inside) ?: return null
            return "[$canonical]"
        }
        if (stripped.contains(':')) return null

        var host = stripped.removeSuffix(".")
        if (host.isBlank()) return null

        // IDNA-convert each label so unicode and punycode match.
        val labels = host.split('.')
        val asciiLabels = mutableListOf<String>()
        for (label in labels) {
            if (label.isEmpty()) return null
            asciiLabels.add(toAsciiLabel(label) ?: return null)
        }
        host = asciiLabels.joinToString(".")
        if (host.length > 253) return null

        // Strip exactly one leading www. on both sides (idempotent
        // w.r.t. stored normalized exceptions, which keep www.).
        host = host.removePrefix("www.")
        host = host.removeSuffix(".")
        return host.takeIf { it.isNotBlank() && !it.startsWith('.') && !it.endsWith('.') }
    }

    /**
     * Strips any scheme:// prefix (validated scheme pattern), path/query/
     * fragment, userinfo (last '@'), and a validated numeric port.
     * Bracketed IPv6 keeps brackets (port outside brackets stripped);
     * bare IPv6 (2+ colons) is returned bracketed. Returns "" for an
     * invalid port / malformed bracketed authority (fail-closed).
     */
    private fun stripSchemeAndAuthority(input: String): String {
        var result = input
        val schemeMatch = Regex("^[a-z][a-z0-9+.-]*://").find(result)
        if (schemeMatch != null) result = result.substring(schemeMatch.value.length)

        val pathStart = result.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (pathStart >= 0) result = result.substring(0, pathStart)

        val at = result.lastIndexOf('@')
        if (at >= 0) result = result.substring(at + 1)

        if (result.startsWith("[")) {
            val close = result.indexOf(']')
            if (close < 0) return ""
            val inside = result.substring(1, close)
            val rest = result.substring(close + 1)
            if (rest.isNotEmpty()) {
                if (!rest.startsWith(":") || rest.length < 2 || !rest.substring(1).all { it in '0'..'9' }) {
                    return ""
                }
            }
            return "[$inside]"
        }

        val colonCount = result.count { it == ':' }
        if (colonCount >= 2) {
            // Bare IPv6 literal.
            return "[$result]"
        }
        if (colonCount == 1) {
            val colon = result.indexOf(':')
            val port = result.substring(colon + 1)
            if (port.isEmpty() || !port.all { it in '0'..'9' }) return ""
            result = result.substring(0, colon)
        }
        return result
    }

    private fun toAsciiLabel(label: String): String? {
        if (label.isEmpty()) return null
        return try {
            IDN.toASCII(label, 0).lowercase()
        } catch (e: IllegalArgumentException) {
            // Fallback for ASCII labels IDN rejects (e.g. containing '_'):
            // keep them verbatim if they are otherwise valid label chars.
            if (label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }) label else null
        }
    }

    private fun canonicalIpv6(inside: String): String? {
        if (inside.isBlank() || !inside.contains(':')) return null
        if (inside.any { !(it in '0'..'9' || it in 'a'..'f' || it == ':' || it == '.') }) return null
        return try {
            val addr = InetAddress.getByName(inside)
            if (addr !is Inet6Address) return null
            val bytes = addr.address
            if (bytes.size != 16) return null
            val groups = List(8) { i ->
                ((bytes[2 * i].toInt() and 0xFF) shl 8) or (bytes[2 * i + 1].toInt() and 0xFF)
            }
            // RFC 5952: longest run of >= 2 zero groups -> "::", first longest wins.
            var bestStart = -1
            var bestLen = 0
            var curStart = -1
            var curLen = 0
            for (i in groups.indices) {
                if (groups[i] == 0) {
                    if (curLen == 0) curStart = i
                    curLen++
                    if (curLen > bestLen) {
                        bestLen = curLen
                        bestStart = curStart
                    }
                } else {
                    curStart = -1
                    curLen = 0
                }
            }
            if (bestLen < 2) bestStart = -1
            val sb = StringBuilder()
            var i = 0
            while (i < 8) {
                if (i == bestStart) {
                    if (sb.isEmpty() || !sb.endsWith(':')) sb.append(':')
                    sb.append(':')
                    i += bestLen
                } else {
                    if (sb.isNotEmpty() && !sb.endsWith(':')) sb.append(':')
                    sb.append(groups[i].toString(16))
                    i++
                }
            }
            if (sb.isEmpty()) "::" else sb.toString()
        } catch (e: Exception) {
            null
        }
    }
}
