package com.click.browser.engine

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color

/**
 * Home-screen icon choices (Settings → App Icon).
 *
 * Each choice is an activity-alias in the manifest pointing at MainActivity
 * with its own adaptive icon; exactly one alias is enabled at a time.
 * Switching uses [PackageManager.setComponentEnabledSetting] with
 * DONT_KILL_APP, so the change applies without restarting Click. The
 * "default" alias is the manifest-enabled one — until the user picks
 * another icon, no explicit component state exists and [currentChoice]
 * falls back to it.
 */
object AppIconManager {

    data class IconChoice(
        val id: String,
        val label: String,
        /** Manifest alias class, relative to the application package. */
        val aliasClass: String,
        /** Picker swatch — the variant's launcher background colour. */
        val swatch: Color
    )

    val CHOICES: List<IconChoice> = listOf(
        IconChoice("default", "Click Default", ".icon.LauncherDefault", Color(0xFF0A0A1A)),
        IconChoice("gold", "Gold", ".icon.LauncherGold", Color(0xFFC9A227)),
        IconChoice("ocean", "Ocean", ".icon.LauncherOcean", Color(0xFF0F4C81)),
        IconChoice("crimson", "Crimson", ".icon.LauncherCrimson", Color(0xFF7A1F2B))
    )

    private fun component(context: Context, choice: IconChoice): ComponentName =
        ComponentName(context.packageName, context.packageName + choice.aliasClass)

    fun currentChoice(context: Context): IconChoice {
        val pm = context.packageManager
        return CHOICES.firstOrNull { choice ->
            pm.getComponentEnabledSetting(component(context, choice)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: CHOICES.first()
    }

    fun apply(context: Context, choice: IconChoice) {
        val pm = context.packageManager
        CHOICES.forEach { candidate ->
            pm.setComponentEnabledSetting(
                component(context, candidate),
                if (candidate.id == choice.id) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
