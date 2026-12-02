package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The translate-offer decision behind the auto page-translate bar
 * (Prince's report, 2 Dec 2026: a Vietnamese page opened in Click and
 * nothing offered to translate it). An offer only makes sense when the
 * engine detected a real page language that differs from the target.
 */
class PageTranslatePolicyTest {

    @Test
    fun foreignPageOffersItsDetectedTag() {
        assertEquals("vi", pageTranslateOfferTag("vi", "en"))
        assertEquals("ur", pageTranslateOfferTag("ur", "en"))
        assertEquals("zh-cn", pageTranslateOfferTag("zh-CN", "en"))
    }

    @Test
    fun pageAlreadyInTargetLanguageOffersNothing() {
        assertNull(pageTranslateOfferTag("en", "en"))
        assertNull(pageTranslateOfferTag("en-US", "en"))
        assertNull(pageTranslateOfferTag("en", "en-GB"))
    }

    @Test
    fun undetectedOrUnknownLanguageOffersNothing() {
        assertNull(pageTranslateOfferTag(null, "en"))
        assertNull(pageTranslateOfferTag("", "en"))
        assertNull(pageTranslateOfferTag("und", "en"))
    }

    @Test
    fun blankTargetFallsBackToOfferingAnyDetectedLanguage() {
        assertEquals("vi", pageTranslateOfferTag("vi", ""))
    }

    @Test
    fun nonEnglishTargetsWorkTheSameWay() {
        assertEquals("en", pageTranslateOfferTag("en", "ur"))
        assertNull(pageTranslateOfferTag("ur", "ur"))
    }
}
