package com.click.browser.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.click.browser.BuildConfig
import java.security.MessageDigest

/**
 * Runtime tamper detection — the user-visible part of the "decompile guard".
 *
 * On app start, RELEASE builds compare the APK's actual signing certificate
 * (SHA-256) against the known-good fingerprints below. On mismatch the app
 * shows a blocking warning and disables the AI chat entry point.
 *
 * Honest notes:
 * - This does NOT stop a determined reverser: they can patch this check out
 *   or re-sign and the app can't tell. It raises the bar and, most usefully,
 *   warns honest users who installed a repackaged copy from an untrusted
 *   source.
 * - Debug builds always pass (BuildConfig.DEBUG) — developers are not "tamperers".
 * - IMPORTANT — Play App Signing now uses THREE keys (quantum-ready hybrid
 *   signing, verified 2026-12-11 against a Play-generated APK for
 *   versionCode 40 downloaded via the Play Developer API):
 *   1. Classical app-signing key — signs the v2/v3 blocks; this is the
 *      signer Android reports on pre-Android-17 devices.
 *   2. A NEW classical RSA key inside the APK Signature Scheme v3.2 block
 *      (0x70e1c89f) — Android 17+ verifies/reports this signer instead.
 *   3. A post-quantum ML-DSA-65 key, also in the v3.2 block.
 *   ALL of these fingerprints must stay accepted. 1.9.8 shipped with only
 *   key 1 listed, so genuine Play installs on Android 17 false-positived
 *   ("appears modified or repackaged", AI disabled) — fixed in 1.9.9.
 * - If the signature cannot be read at all (exception / no signing info),
 *   the check FAILS OPEN: a read failure is not evidence of tampering, and
 *   blocking honest users is the worse failure. A definite fingerprint
 *   mismatch still blocks.
 *
 * Fingerprint runbook (keep these current or installs will false-positive):
 * - Play rotates/upgrades any app signing key, or the upload keystore
 *   (click-browser.p12) is ever replaced → update the constants below and
 *   ship a new release BEFORE the next Play upload.
 * - Source of truth: Play Console → Setup → App integrity (all listed
 *   app-signing certificates), the upload keystore's own SHA-256, or —
 *   most reliably — the certificates inside a Play-generated APK
 *   (Play Developer API `generatedApks/{versionCode}` download).
 * - After pasting, verify each 64-hex-char value character-by-character;
 *   the runtime comparison is case- and colon-insensitive.
 */
object TamperCheck {

    /** Prince's release upload keystore (click-browser.p12, alias "click"). */
    private const val UPLOAD_SHA256 =
        "c8c42cd7f04e0b38719f2a0276c124cdce41349ed70a53c8f9307b736c4dda2c"

    /**
     * Play App Signing classical certificate SHA-256 — signer reported on
     * pre-Android-17 devices (v2/v3 blocks). Filled 2026-10-09 from Play
     * Console; re-verified 2026-12-11 in the Play-generated APK.
     */
    private const val PLAY_SIGNING_SHA256 =
        "6b2d6ded06c011150c416efeedd74a384a9d56872d1c62944451f861cc68f312"

    /**
     * Play hybrid-signing classical RSA certificate SHA-256 (v3.2 block) —
     * signer reported on Android 17+. Extracted 2026-12-11 from the
     * Play-generated APK for versionCode 40 (Play Developer API).
     */
    private const val PLAY_HYBRID_CLASSICAL_SHA256 =
        "1962f5facdf9cc5959f5e17d8c378340d03d6bbf48d1f38106a4658ed97608a7"

    /**
     * Play hybrid-signing post-quantum ML-DSA-65 certificate SHA-256
     * (v3.2 block). Extracted 2026-12-11 from the same Play-generated APK.
     */
    private const val PLAY_HYBRID_MLDSA_SHA256 =
        "e9f537c7f9045e204c88382f6c52c7a1f3778d3c2012de8c52a9925485e0d57e"

    /**
     * Accepted signing-certificate SHA-256 fingerprints (hex, colons optional).
     */
    internal val ACCEPTED_SHA256: Set<String> = setOf(
        UPLOAD_SHA256,
        PLAY_SIGNING_SHA256,
        PLAY_HYBRID_CLASSICAL_SHA256,
        PLAY_HYBRID_MLDSA_SHA256,
    ).filter { it.isNotBlank() }.toSet()

    /** Normalise a fingerprint for comparison: lowercase, colons stripped. */
    internal fun normalizeFingerprint(value: String): String =
        value.lowercase().replace(":", "").trim()

    /** True when [hex] (a signing-cert SHA-256, any case, colons optional) is known-good. */
    internal fun isAcceptedFingerprint(hex: String): Boolean {
        val normalized = normalizeFingerprint(hex)
        if (normalized.isEmpty()) return false
        return ACCEPTED_SHA256.any { normalizeFingerprint(it) == normalized }
    }

    /**
     * True when the running APK's signature matches a known-good certificate
     * (or this is a debug build, which is never treated as tampered).
     * Fails open when the signature cannot be read at all.
     */
    fun isReleaseSignatureValid(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)?.signatures
            }
            // No signing info readable: not evidence of tampering — fail open.
            if (signatures.isNullOrEmpty()) return true
            val digest = MessageDigest.getInstance("SHA-256")
            signatures.any { sig ->
                val hex = digest.digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                isAcceptedFingerprint(hex)
            }
        } catch (_: Exception) {
            // Read failure must never block honest users — fail open.
            true
        }
    }
}
