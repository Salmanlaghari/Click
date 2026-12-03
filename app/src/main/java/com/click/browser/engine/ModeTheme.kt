package com.click.browser.engine

import androidx.compose.ui.graphics.Color

/**
 * How a mode's address bar / chrome is styled (Prince's 2026-11-11 rule:
 * every mode must LOOK different — bar style, colours, visible features).
 */
enum class ModeAddressBarStyle {
    /** Simple: extra-tall pill at the top, minimal buttons, large touch targets. */
    PILL_LARGE,
    /** Advance: the standard premium floating bar. */
    STANDARD,
    /** Power: desktop-style chrome (tab strip stays visible while browsing). */
    DESKTOP,
    /** Developer: dark technical bar with extra info (dev tools entry). */
    TECHNICAL
}

/**
 * Mode-aware appearance. Since Prince's 2026-11-11 directive each mode has a
 * genuinely distinct visual identity (previously all modes shared one light
 * palette with near-identical bronze accents, which he rejected):
 * - SIMPLE: clean light sky/teal, top pill bar, minimal.
 * - DEVELOPER: dark technical (the one dark mode), green/blue accents.
 * - HACK (Power): cool slate desktop chrome, indigo accent, tab strip.
 * - ADVANCED: the previous warm-cream premium look, still driven by the
 *   selectable [LightThemeVariant] palettes.
 */
data class ModeTheme(
    val mode: BrowserMode,
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val secondary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val topBarBg: Color,
    val onTopBar: Color,
    val modeAccent: Color,
    val glow: Color,
    val modePillText: String,
    val addressBarStyle: ModeAddressBarStyle
)

enum class LightThemeVariant(val id: String, val label: String) {
    CREAM("cream", "Cream"),
    SAGE("sage", "Sage"),
    SKY("sky", "Sky"),
    ROSE("rose", "Rose");

    companion object {
        /** Unknown or legacy palette IDs safely fall back to the original Cream palette. */
        fun fromId(id: String?): LightThemeVariant =
            values().firstOrNull { it.id == id?.trim()?.lowercase() } ?: CREAM
    }
}

private data class LightPalette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onBackground: Color,
    val onSurface: Color,
    val topBarBg: Color,
    val onTopBar: Color,
    val glow: Color
)

private data class ModeAccent(
    val primary: Color,
    val secondary: Color
)

/**
 * The light palette a selectable [LightThemeVariant] gives a mode in light
 * mode. Each mode keeps its own family (so modes stay visibly different
 * from each other under every variant), and each variant is a genuinely
 * different tint: CREAM warm ivory, SAGE green, SKY blue, ROSE pink.
 * (Dark palettes are never tinted — the variants are a light-theme choice.)
 */
private fun lightPaletteFor(mode: BrowserMode, variant: LightThemeVariant): LightPalette =
    when (mode) {
        BrowserMode.SIMPLE -> when (variant) {
            LightThemeVariant.CREAM -> LightPalette(
                background = Color(0xFFFAF6EE), surface = Color(0xFFFFFEFB),
                surfaceVariant = Color(0xFFEFE7D6), onBackground = Color(0xFF16303C),
                onSurface = Color(0xFF1D3A47), topBarBg = Color(0xFFFFFEFB),
                onTopBar = Color(0xFF17455C), glow = Color(0xFFD8C49A)
            )
            LightThemeVariant.SAGE -> LightPalette(
                background = Color(0xFFEFF6ED), surface = Color(0xFFFBFDF8),
                surfaceVariant = Color(0xFFDDEBD9), onBackground = Color(0xFF16303C),
                onSurface = Color(0xFF1D3A47), topBarBg = Color(0xFFFBFDF8),
                onTopBar = Color(0xFF17455C), glow = Color(0xFFA9CFA4)
            )
            LightThemeVariant.SKY -> LightPalette(
                background = Color(0xFFF4F9FC), surface = Color(0xFFFFFFFF),
                surfaceVariant = Color(0xFFE1EDF5), onBackground = Color(0xFF16303C),
                onSurface = Color(0xFF1D3A47), topBarBg = Color(0xFFFFFFFF),
                onTopBar = Color(0xFF17455C), glow = Color(0xFF7FB8D8)
            )
            LightThemeVariant.ROSE -> LightPalette(
                background = Color(0xFFFBF1F3), surface = Color(0xFFFFFBFC),
                surfaceVariant = Color(0xFFF2DCE1), onBackground = Color(0xFF16303C),
                onSurface = Color(0xFF1D3A47), topBarBg = Color(0xFFFFFBFC),
                onTopBar = Color(0xFF17455C), glow = Color(0xFFDFA9B8)
            )
        }
        BrowserMode.HACK -> when (variant) {
            LightThemeVariant.CREAM -> LightPalette(
                background = Color(0xFFF7F2E9), surface = Color(0xFFFFFEFB),
                surfaceVariant = Color(0xFFEAE0CC), onBackground = Color(0xFF1C2733),
                onSurface = Color(0xFF243447), topBarBg = Color(0xFFFFFEFB),
                onTopBar = Color(0xFF1E293B), glow = Color(0xFFC9B18A)
            )
            LightThemeVariant.SAGE -> LightPalette(
                background = Color(0xFFEDF4EA), surface = Color(0xFFFBFDF8),
                surfaceVariant = Color(0xFFDAE7D2), onBackground = Color(0xFF1C2733),
                onSurface = Color(0xFF243447), topBarBg = Color(0xFFFBFDF8),
                onTopBar = Color(0xFF1E293B), glow = Color(0xFFA4C69C)
            )
            LightThemeVariant.SKY -> LightPalette(
                background = Color(0xFFEBF1FA), surface = Color(0xFFFAFCFF),
                surfaceVariant = Color(0xFFD5E1F2), onBackground = Color(0xFF1C2733),
                onSurface = Color(0xFF243447), topBarBg = Color(0xFFFAFCFF),
                onTopBar = Color(0xFF1E293B), glow = Color(0xFF93B4E0)
            )
            LightThemeVariant.ROSE -> LightPalette(
                background = Color(0xFFF9EEF1), surface = Color(0xFFFFFBFC),
                surfaceVariant = Color(0xFFEFD6DD), onBackground = Color(0xFF1C2733),
                onSurface = Color(0xFF243447), topBarBg = Color(0xFFFFFBFC),
                onTopBar = Color(0xFF1E293B), glow = Color(0xFFD69FB2)
            )
        }
        else -> when (variant) {
            // ADVANCED (and any future light mode): the full warm-premium
            // palette in the variant's tint, text colours included.
            LightThemeVariant.CREAM -> LightPalette(
                background = Color(0xFFFBF8F1), surface = Color(0xFFFFFEFB),
                surfaceVariant = Color(0xFFF2EBDD), onBackground = Color(0xFF302A22),
                onSurface = Color(0xFF393228), topBarBg = Color(0xFFFFFEFB),
                onTopBar = Color(0xFF514534), glow = Color(0xFFC7AE8A)
            )
            LightThemeVariant.SAGE -> LightPalette(
                background = Color(0xFFF1F6ED), surface = Color(0xFFFCFEFA),
                surfaceVariant = Color(0xFFE0EBD8), onBackground = Color(0xFF2A332A),
                onSurface = Color(0xFF33402F), topBarBg = Color(0xFFFCFEFA),
                onTopBar = Color(0xFF47603F), glow = Color(0xFFA9C69C)
            )
            LightThemeVariant.SKY -> LightPalette(
                background = Color(0xFFEDF3FA), surface = Color(0xFFFAFCFF),
                surfaceVariant = Color(0xFFD9E5F3), onBackground = Color(0xFF22303E),
                onSurface = Color(0xFF2A3B4C), topBarBg = Color(0xFFFAFCFF),
                onTopBar = Color(0xFF38536E), glow = Color(0xFF94B7DE)
            )
            LightThemeVariant.ROSE -> LightPalette(
                background = Color(0xFFFAF0F2), surface = Color(0xFFFFFAFB),
                surfaceVariant = Color(0xFFF2DBE0), onBackground = Color(0xFF372830),
                onSurface = Color(0xFF42303A), topBarBg = Color(0xFFFFFAFB),
                onTopBar = Color(0xFF6E4353), glow = Color(0xFFDCA5B4)
            )
        }
    }

object ModeThemes {
    /**
     * Per-mode palettes (Prince, 2026-11-11: modes must be visibly different).
     * In light mode every mode's palette is tinted by the selectable
     * [LightThemeVariant] (Prince, 2026-11-30: "homepage par halke halke
     * colour change nahi ho rahe" — the variants used to restyle only
     * ADVANCED, and only within one warm-ivory family, so changing the
     * colour in Settings changed almost nothing on the homepage; now each
     * variant is a genuinely different tint — warm cream, sage green, sky
     * blue, rose pink — and it applies to SIMPLE, POWER and ADVANCED alike,
     * while each mode keeps its own accent identity). [dark] is the user's
     * real theme choice (1.8.7 overhaul): every mode has a dark palette that
     * keeps its own accent identity. Developer is dark in both cases.
     */
    fun forMode(
        mode: BrowserMode,
        dark: Boolean,
        lightVariant: LightThemeVariant = LightThemeVariant.CREAM
    ): ModeTheme {
        val lightPalette = lightPaletteFor(mode, lightVariant)
        when (mode) {
            BrowserMode.SIMPLE -> return if (dark) ModeTheme(
                mode = mode,
                dark = true,
                background = Color(0xFF0E1A21),
                surface = Color(0xFF16252E),
                surfaceVariant = Color(0xFF1E303B),
                primary = Color(0xFF4FC3E8),
                secondary = Color(0xFF7FA8F5),
                onBackground = Color(0xFFE3EEF4),
                onSurface = Color(0xFFD8E6ED),
                topBarBg = Color(0xFF0B141A),
                onTopBar = Color(0xFFD8E6ED),
                modeAccent = Color(0xFF4FC3E8),
                glow = Color(0xFF2A6E8C),
                modePillText = "SIMPLE MODE",
                addressBarStyle = ModeAddressBarStyle.PILL_LARGE
            ) else ModeTheme(
                mode = mode,
                dark = false,
                background = lightPalette.background,
                surface = lightPalette.surface,
                surfaceVariant = lightPalette.surfaceVariant,
                primary = Color(0xFF0B6E8C),
                secondary = Color(0xFF2563EB),
                onBackground = Color(0xFF16303C),
                onSurface = Color(0xFF1D3A47),
                topBarBg = lightPalette.topBarBg,
                onTopBar = Color(0xFF17455C),
                modeAccent = Color(0xFF0B6E8C),
                glow = lightPalette.glow,
                modePillText = "SIMPLE MODE",
                addressBarStyle = ModeAddressBarStyle.PILL_LARGE
            )
            BrowserMode.DEVELOPER -> return ModeTheme(
                mode = mode,
                dark = true,
                background = Color(0xFF0D1117),
                surface = Color(0xFF151B24),
                surfaceVariant = Color(0xFF1E2732),
                primary = Color(0xFF3FB950),
                secondary = Color(0xFF58A6FF),
                onBackground = Color(0xFFE6EDF3),
                onSurface = Color(0xFFD7E0E8),
                topBarBg = Color(0xFF0A0E14),
                onTopBar = Color(0xFFE6EDF3),
                modeAccent = Color(0xFF3FB950),
                glow = Color(0xFF1F6FEB),
                modePillText = "DEVELOPER MODE",
                addressBarStyle = ModeAddressBarStyle.TECHNICAL
            )
            BrowserMode.HACK -> return if (dark) ModeTheme(
                mode = mode,
                dark = true,
                background = Color(0xFF11151D),
                surface = Color(0xFF1A2029),
                surfaceVariant = Color(0xFF242C38),
                primary = Color(0xFFA5B4FC),
                secondary = Color(0xFF2DD4BF),
                onBackground = Color(0xFFE6EAF2),
                onSurface = Color(0xFFD9E0EA),
                topBarBg = Color(0xFF0D1117),
                onTopBar = Color(0xFFE6EAF2),
                modeAccent = Color(0xFFA5B4FC),
                glow = Color(0xFF4338CA),
                modePillText = "POWER MODE • ACTIVE",
                addressBarStyle = ModeAddressBarStyle.DESKTOP
            ) else ModeTheme(
                mode = mode,
                dark = false,
                background = lightPalette.background,
                surface = lightPalette.surface,
                surfaceVariant = lightPalette.surfaceVariant,
                primary = Color(0xFF4338CA),
                secondary = Color(0xFF0F766E),
                onBackground = Color(0xFF1C2733),
                onSurface = Color(0xFF243447),
                topBarBg = lightPalette.topBarBg,
                onTopBar = Color(0xFF1E293B),
                modeAccent = Color(0xFF4338CA),
                glow = lightPalette.glow,
                modePillText = "POWER MODE • ACTIVE",
                addressBarStyle = ModeAddressBarStyle.DESKTOP
            )
            BrowserMode.ADVANCED -> Unit // handled below with the variant palettes
        }
        // ADVANCED in dark: one warm dark palette (the light variants only
        // tune the light look); the bronze identity is kept. The mode check
        // is explicit so a future mode can never fall into this palette.
        if (dark && mode == BrowserMode.ADVANCED) {
            return ModeTheme(
                mode = mode,
                dark = true,
                background = Color(0xFF1D1710),
                surface = Color(0xFF282017),
                surfaceVariant = Color(0xFF352A1D),
                primary = Color(0xFFD8B98A),
                secondary = Color(0xFFC4A877),
                onBackground = Color(0xFFF0E6D6),
                onSurface = Color(0xFFE8DCC8),
                topBarBg = Color(0xFF171208),
                onTopBar = Color(0xFFF0E6D6),
                modeAccent = Color(0xFFD8B98A),
                glow = Color(0xFF80684E),
                modePillText = "ADVANCE MODE",
                addressBarStyle = ModeAddressBarStyle.STANDARD
            )
        }
        val palette = lightPalette
        // Only ADVANCED reaches here (the other modes returned above): it
        // keeps the original warm-bronze premium accent on the selected
        // variant palette.
        val accent = ModeAccent(
            primary = Color(0xFF594738),
            secondary = Color(0xFF80684E)
        )

        return ModeTheme(
            mode = mode,
            dark = false,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            primary = accent.primary,
            secondary = accent.secondary,
            onBackground = palette.onBackground,
            onSurface = palette.onSurface,
            topBarBg = palette.topBarBg,
            onTopBar = palette.onTopBar,
            modeAccent = accent.primary,
            glow = palette.glow,
            modePillText = "ADVANCE MODE",
            addressBarStyle = ModeAddressBarStyle.STANDARD
        )
    }
}
