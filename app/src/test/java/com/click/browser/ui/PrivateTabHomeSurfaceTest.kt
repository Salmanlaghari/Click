package com.click.browser.ui

import com.click.browser.ui.screens.HomeSurface
import com.click.browser.ui.screens.homeSurfaceFor
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateTabHomeSurfaceTest {

    @Test
    fun aboutBlankIncognito_isPrivateHome() {
        assertEquals(
            HomeSurface.PRIVATE_HOME,
            homeSurfaceFor(url = "about:blank", isIncognito = true)
        )
    }

    @Test
    fun aboutBlankNormal_isNormalHome() {
        assertEquals(
            HomeSurface.NORMAL_HOME,
            homeSurfaceFor(url = "about:blank", isIncognito = false)
        )
    }

    @Test
    fun blankAndCaseVariantsIncognito_isPrivateHome() {
        assertEquals(HomeSurface.PRIVATE_HOME, homeSurfaceFor(url = "", isIncognito = true))
        assertEquals(HomeSurface.PRIVATE_HOME, homeSurfaceFor(url = "About:Blank", isIncognito = true))
        assertEquals(HomeSurface.NORMAL_HOME, homeSurfaceFor(url = "", isIncognito = false))
    }

    @Test
    fun realUrlNormal_isWebPage() {
        assertEquals(
            HomeSurface.WEB_PAGE,
            homeSurfaceFor(url = "https://example.com", isIncognito = false)
        )
    }

    @Test
    fun realUrlIncognito_isWebPage() {
        assertEquals(
            HomeSurface.WEB_PAGE,
            homeSurfaceFor(url = "https://example.com", isIncognito = true)
        )
    }
}
