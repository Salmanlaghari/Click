package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the accepted signing-certificate list. Regression context: 1.9.8
 * listed only the pre-Android-17 Play app-signing fingerprint, so genuine
 * Play installs on Android 17 (hybrid v3.2 signing: new classical RSA key
 * + ML-DSA-65 key) false-positived as "modified or repackaged".
 */
class TamperCheckTest {

    // Upload keystore (click-browser.p12, alias "click").
    private val upload = "c8c42cd7f04e0b38719f2a0276c124cdce41349ed70a53c8f9307b736c4dda2c"

    // Play classical app-signing key (pre-Android-17 signer).
    private val playClassical = "6b2d6ded06c011150c416efeedd74a384a9d56872d1c62944451f861cc68f312"

    // Play hybrid-signing classical RSA key (Android 17+ v3.2 signer).
    private val playHybridClassical = "1962f5facdf9cc5959f5e17d8c378340d03d6bbf48d1f38106a4658ed97608a7"

    // Play hybrid-signing ML-DSA-65 key (Android 17+ v3.2 signer).
    private val playHybridMlDsa = "e9f537c7f9045e204c88382f6c52c7a1f3778d3c2012de8c52a9925485e0d57e"

    @Test
    fun allKnownGoodFingerprintsAreAccepted() {
        assertTrue(TamperCheck.isAcceptedFingerprint(upload))
        assertTrue(TamperCheck.isAcceptedFingerprint(playClassical))
        assertTrue(TamperCheck.isAcceptedFingerprint(playHybridClassical))
        assertTrue(TamperCheck.isAcceptedFingerprint(playHybridMlDsa))
    }

    @Test
    fun comparisonIsCaseAndColonInsensitive() {
        val colonUpper = playHybridClassical.uppercase().chunked(2).joinToString(":")
        assertTrue(TamperCheck.isAcceptedFingerprint(colonUpper))
        assertTrue(TamperCheck.isAcceptedFingerprint(playClassical.uppercase()))
    }

    @Test
    fun foreignCertificateIsRejected() {
        // A genuinely foreign cert (e.g. a repackager's key) must still block.
        val foreign = "aa".repeat(32)
        assertFalse(TamperCheck.isAcceptedFingerprint(foreign))
        // One-character-off from a real fingerprint must also block.
        val nearMiss = playClassical.dropLast(1) + if (playClassical.last() == '0') '1' else '0'
        assertFalse(TamperCheck.isAcceptedFingerprint(nearMiss))
    }

    @Test
    fun emptyFingerprintIsRejected() {
        assertFalse(TamperCheck.isAcceptedFingerprint(""))
        assertFalse(TamperCheck.isAcceptedFingerprint("   "))
    }

    @Test
    fun acceptedListHasFourWellFormedFingerprints() {
        assertEquals(4, TamperCheck.ACCEPTED_SHA256.size)
        TamperCheck.ACCEPTED_SHA256.forEach { fp ->
            val normalized = TamperCheck.normalizeFingerprint(fp)
            assertEquals(64, normalized.length)
            assertTrue(normalized.all { it in '0'..'9' || it in 'a'..'f' })
        }
    }
}
