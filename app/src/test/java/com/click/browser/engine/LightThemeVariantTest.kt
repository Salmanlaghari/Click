package com.click.browser.engine

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class LightThemeVariantTest {
    @Test
    fun variantsHaveUniqueStableIdsAndLabels() {
        val variants = LightThemeVariant.values().toList()

        assertEquals(
            listOf(LightThemeVariant.CREAM, LightThemeVariant.SAGE, LightThemeVariant.SKY, LightThemeVariant.ROSE),
            variants
        )
        assertEquals(variants.size, variants.map { it.id }.distinct().size)
        assertEquals(variants.size, variants.map { it.label }.distinct().size)
        variants.forEach { assertEquals(it, LightThemeVariant.fromId(it.id)) }
    }

    @Test
    fun unknownPaletteIdsFallBackToCream() {
        assertEquals(LightThemeVariant.CREAM, LightThemeVariant.fromId(null))
        assertEquals(LightThemeVariant.CREAM, LightThemeVariant.fromId("legacy-palette"))
        assertEquals(LightThemeVariant.SAGE, LightThemeVariant.fromId(" SAGE "))
    }

    @Test
    fun autoRotationAdvancesExactlyOnePaletteAndWraps() {
        val variants = LightThemeVariant.values()

        variants.forEachIndexed { index, variant ->
            val expectedNext = variants[(index + 1) % variants.size]
            assertEquals(expectedNext, ThemeController.variantForLaunch(variant.id, autoRotate = true))
        }
    }

    @Test
    fun rotationOffKeepsTheLastAppliedPalette() {
        assertEquals(
            LightThemeVariant.SKY,
            ThemeController.variantForLaunch("sky", autoRotate = false)
        )
        assertEquals(
            LightThemeVariant.CREAM,
            ThemeController.variantForLaunch(null, autoRotate = false)
        )
    }

    @Test
    fun variantsAreGenuinelyDistinctTintsInEveryLightMode() {
        // Prince, 2026-11-30: changing the colour in Settings changed
        // almost nothing on the homepage — the variants only restyled
        // ADVANCED, inside one warm-ivory family. Now every light mode is
        // tinted by the selected variant, and each variant is a genuinely
        // different tint: CREAM warm (red ≥ green ≥ blue), SAGE green-led,
        // SKY blue-led, ROSE red-led.
        val variants = LightThemeVariant.values().toList()
        val lightModes = listOf(BrowserMode.SIMPLE, BrowserMode.HACK, BrowserMode.ADVANCED)
        lightModes.forEach { mode ->
            val themes = variants.map { variant ->
                ModeThemes.forMode(mode, dark = false, lightVariant = variant)
            }
            assertEquals(
                "$mode variant backgrounds are all different",
                variants.size, themes.map { it.background }.distinct().size
            )
            assertEquals(
                "$mode variant surfaceVariants are all different",
                variants.size, themes.map { it.surfaceVariant }.distinct().size
            )
            themes.zip(variants).forEach { (theme, variant) ->
                assertFalse("$mode remains light", theme.dark)
                assertTrue(theme.background.red > 0.85f)
                assertTrue(theme.background.green > 0.85f)
                assertTrue(theme.background.blue > 0.85f)
                assertTrue(theme.surface.red > 0.95f)
                assertTrue(theme.surface.green > 0.95f)
                assertTrue(theme.surface.blue > 0.95f)
                val bg = theme.background
                when (variant) {
                    LightThemeVariant.CREAM ->
                        assertTrue("CREAM is warm", bg.red >= bg.green && bg.green >= bg.blue)
                    LightThemeVariant.SAGE ->
                        assertTrue("SAGE is green-led", bg.green > bg.red && bg.green > bg.blue)
                    LightThemeVariant.SKY ->
                        assertTrue("SKY is blue-led", bg.blue > bg.red && bg.blue > bg.green)
                    LightThemeVariant.ROSE ->
                        assertTrue("ROSE is red-led", bg.red > bg.green && bg.red > bg.blue)
                }
            }
        }
        // ADVANCED keeps its exact premium palettes per variant.
        val advanced = variants.map { variant ->
            ModeThemes.forMode(BrowserMode.ADVANCED, dark = false, lightVariant = variant)
        }
        assertEquals(
            listOf(Color(0xFFFBF8F1), Color(0xFFF1F6ED), Color(0xFFEDF3FA), Color(0xFFFAF0F2)),
            advanced.map { it.background }
        )
        assertEquals(
            listOf(Color(0xFFFFFEFB), Color(0xFFFCFEFA), Color(0xFFFAFCFF), Color(0xFFFFFAFB)),
            advanced.map { it.surface }
        )
        assertEquals(
            listOf(Color(0xFFF2EBDD), Color(0xFFE0EBD8), Color(0xFFD9E5F3), Color(0xFFF2DBE0)),
            advanced.map { it.surfaceVariant }
        )
        // Dark palettes are never tinted by the light variants.
        BrowserMode.values().forEach { mode ->
            val darkBackgrounds = variants.map { variant ->
                ModeThemes.forMode(mode, dark = true, lightVariant = variant).background
            }
            assertEquals("$mode dark background ignores variants", 1, darkBackgrounds.distinct().size)
        }
    }

    @Test
    fun everyModeHasAGenuinelyDistinctVisualIdentity() {
        // Prince's 2026-11-11 directive supersedes the old "all modes share
        // one light palette" design: each mode now has its own palette,
        // accent pair, address-bar style and (for Developer) dark surfaces.
        val modes = BrowserMode.values().toList()
        val themes = modes.map { mode ->
            ModeThemes.forMode(mode, dark = false, lightVariant = LightThemeVariant.CREAM)
        }
        val expectedBackgrounds = listOf(
            Color(0xFFFAF6EE), // Simple: CREAM variant tint (default variant)
            Color(0xFF0D1117), // Developer: dark technical
            Color(0xFFF7F2E9), // Power: CREAM variant tint
            Color(0xFFFBF8F1)  // Advance: warm cream (selected variant)
        )
        val expectedPrimaries = listOf(
            Color(0xFF0B6E8C),
            Color(0xFF3FB950),
            Color(0xFF4338CA),
            Color(0xFF594738)
        )
        val expectedSecondaries = listOf(
            Color(0xFF2563EB),
            Color(0xFF58A6FF),
            Color(0xFF0F766E),
            Color(0xFF80684E)
        )
        val expectedStyles = listOf(
            ModeAddressBarStyle.PILL_LARGE,
            ModeAddressBarStyle.TECHNICAL,
            ModeAddressBarStyle.DESKTOP,
            ModeAddressBarStyle.STANDARD
        )

        assertEquals(expectedBackgrounds, themes.map { it.background })
        assertEquals(expectedPrimaries, themes.map { it.primary })
        assertEquals(expectedSecondaries, themes.map { it.secondary })
        assertEquals(expectedStyles, themes.map { it.addressBarStyle })
        assertEquals(modes.size, themes.map { it.background }.distinct().size)
        assertEquals(modes.size, themes.map { it.primary }.distinct().size)
        assertEquals(modes.size, themes.map { it.modePillText }.distinct().size)

        modes.zip(themes).forEach { (mode, theme) ->
            assertEquals(mode, theme.mode)
            // Developer is the one dark mode; the rest stay light.
            if (mode == BrowserMode.DEVELOPER) {
                assertTrue("Developer is dark", theme.dark)
            } else {
                assertFalse("$mode stays light", theme.dark)
            }
            assertEquals(theme.primary, theme.modeAccent)
            assertTrue("$mode primary contrast", contrastRatio(theme.primary, theme.background) >= 4.5)
            assertTrue("$mode secondary contrast", contrastRatio(theme.secondary, theme.background) >= 4.5)
            assertTrue(theme.modePillText.isNotBlank())
        }
    }

    @Test
    fun themeModeNormalizationAndResolution() {
        assertEquals(ThemeController.MODE_LIGHT, ThemeController.normalize("light"))
        assertEquals(ThemeController.MODE_DARK, ThemeController.normalize(" DARK "))
        assertEquals(ThemeController.MODE_AUTO, ThemeController.normalize("auto"))
        // Legacy scheduled behaved like follow-system; unknown values too.
        assertEquals(ThemeController.MODE_AUTO, ThemeController.normalize("scheduled"))
        assertEquals(ThemeController.MODE_AUTO, ThemeController.normalize(null))
        assertEquals(ThemeController.MODE_AUTO, ThemeController.normalize("legacy-value"))

        assertFalse(ThemeController.resolveDark(ThemeController.MODE_LIGHT, systemDark = true))
        assertFalse(ThemeController.resolveDark(ThemeController.MODE_LIGHT, systemDark = false))
        assertTrue(ThemeController.resolveDark(ThemeController.MODE_DARK, systemDark = false))
        assertTrue(ThemeController.resolveDark(ThemeController.MODE_AUTO, systemDark = true))
        assertFalse(ThemeController.resolveDark(ThemeController.MODE_AUTO, systemDark = false))

        assertEquals("Light", ThemeController.displayName(ThemeController.MODE_LIGHT))
        assertEquals("Dark", ThemeController.displayName(ThemeController.MODE_DARK))
        assertEquals("Follow system", ThemeController.displayName(ThemeController.MODE_AUTO))
    }

    @Test
    fun darkPalettesAreGenuinelyDarkDistinctAndReadable() {
        val modes = BrowserMode.values().toList()
        val themes = modes.map { mode ->
            ModeThemes.forMode(mode, dark = true, lightVariant = LightThemeVariant.CREAM)
        }

        assertEquals(modes.size, themes.map { it.background }.distinct().size)
        assertEquals(modes.size, themes.map { it.primary }.distinct().size)
        modes.zip(themes).forEach { (mode, theme) ->
            assertEquals(mode, theme.mode)
            assertTrue("$mode is dark when dark is requested", theme.dark)
            assertTrue("$mode background is dark", theme.background.red < 0.25f)
            assertTrue("$mode background is dark", theme.background.green < 0.25f)
            assertTrue("$mode background is dark", theme.background.blue < 0.25f)
            assertEquals(theme.primary, theme.modeAccent)
            assertTrue("$mode primary contrast", contrastRatio(theme.primary, theme.background) >= 4.5)
            assertTrue("$mode secondary contrast", contrastRatio(theme.secondary, theme.background) >= 4.5)
            assertTrue("$mode text contrast", contrastRatio(theme.onBackground, theme.background) >= 4.5)
        }
        // Developer keeps its single dark identity in both theme choices.
        assertEquals(
            ModeThemes.forMode(BrowserMode.DEVELOPER, dark = false).background,
            ModeThemes.forMode(BrowserMode.DEVELOPER, dark = true).background
        )
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val lighter = maxOf(relativeLuminance(foreground), relativeLuminance(background))
        val darker = minOf(relativeLuminance(foreground), relativeLuminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

    private fun linearize(channel: Float): Double {
        val value = channel.toDouble()
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
}
