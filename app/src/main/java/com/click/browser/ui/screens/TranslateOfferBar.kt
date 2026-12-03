package com.click.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.click.browser.engine.ModeTheme
import com.click.browser.engine.PageTranslateState
import com.click.browser.engine.pageTranslateOfferTag
import java.util.Locale

/** Display name for a BCP-47 language tag, e.g. "vi" -> "Vietnamese". */
internal fun translateLanguageDisplayName(tag: String): String {
    val normalized = tag.trim().lowercase()
    if (normalized.isBlank()) return "Unknown"
    fun displayName(candidate: String): String = runCatching {
        Locale.forLanguageTag(candidate).getDisplayLanguage(Locale.ENGLISH)
    }.getOrNull().orEmpty()
    val full = displayName(normalized)
    if (full.isNotBlank() && !full.equals(normalized, ignoreCase = true)) return full
    // Regional tags ("zh-Hant-TW") can miss a display name where the
    // bare language ("zh") has one — try the language subtag before
    // falling back to the raw tag (Kilo suggestion on PR #282).
    val languageOnly = normalized.substringBefore('-')
    if (languageOnly != normalized) {
        val languageName = displayName(languageOnly)
        if (languageName.isNotBlank() &&
            !languageName.equals(languageOnly, ignoreCase = true)
        ) {
            return languageName
        }
    }
    return normalized.replaceFirstChar { it.uppercase() }
}

/**
 * Chrome-style translate bar for Gecko tabs, docked above the browsing
 * bottom bar (Prince, 2 Dec 2026). Driven by GeckoView's on-device
 * translations engine through [PageTranslateState]: it appears when the
 * engine detects a page language different from the user's target, shows
 * progress while the language model downloads / the page translates, and
 * offers "Original" once translated. Renders nothing when there is
 * nothing to say.
 */
@Composable
internal fun TranslateOfferBar(
    theme: ModeTheme,
    state: PageTranslateState,
    targetLanguageTag: String,
    onTranslate: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offerTag = pageTranslateOfferTag(state.detectedLanguageTag, targetLanguageTag)
    if (!state.isBusy && !state.isTranslated && state.error == null && offerTag == null) {
        return
    }
    Surface(
        color = theme.topBarBg,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.Translate,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(20.dp)
            )
            when {
                state.isBusy -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = theme.primary,
                        strokeWidth = 2.dp
                    )
                    Text(
                        "Translating page… the language model downloads on first use",
                        color = theme.onTopBar,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                state.error != null -> {
                    Text(
                        state.error,
                        color = theme.onTopBar,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                state.isTranslated -> {
                    Text(
                        "Translated from " +
                            translateLanguageDisplayName(
                                state.translatedFromTag ?: state.detectedLanguageTag ?: ""
                            ),
                        color = theme.onTopBar,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRestore) {
                        Text("Original", color = theme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
                else -> {
                    Text(
                        "Page is in ${translateLanguageDisplayName(offerTag ?: "")}",
                        color = theme.onTopBar,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onTranslate,
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primary)
                    ) {
                        Text("Translate to ${translateLanguageDisplayName(targetLanguageTag)}")
                    }
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Dismiss translate bar",
                    tint = theme.onTopBar,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
