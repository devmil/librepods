/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.widgets

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import com.materialkolor.material3.dynamicColorScheme
import me.kavishdevar.librepods.data.app.ColorStyle
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.database.widget.WidgetColorSource
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity
import me.kavishdevar.librepods.database.widget.WidgetTheme
import me.kavishdevar.librepods.presentation.design.DefaultDarkColorScheme
import me.kavishdevar.librepods.presentation.design.DefaultLightColorScheme

/**
 * The handful of colors the widget needs, resolved from a Material [ColorScheme].
 *
 * The selected listening mode always uses `primary`/`onPrimary` while unselected modes use a
 * tonal container, so the active mode stands out clearly in every theme.
 */
data class WidgetPalette(
    val background: Color,
    val onBackground: Color,
    val onBackgroundVariant: Color,
    val selected: Color,
    val onSelected: Color,
    val unselected: Color,
    val onUnselected: Color,
    val outline: Color,
)

/** Day/night aware color providers handed to Glance. */
class WidgetColors(
    val background: ColorProvider,
    val onBackground: ColorProvider,
    val onBackgroundVariant: ColorProvider,
    val selected: ColorProvider,
    val onSelected: ColorProvider,
    val unselected: ColorProvider,
    val onUnselected: ColorProvider,
    val outline: ColorProvider,
    /** Plain colors of the light palette, used when something needs a concrete color. */
    val light: WidgetPalette,
    val dark: WidgetPalette,
)

private fun ColorScheme.toWidgetPalette(appleStyle: Boolean, backgroundAlpha: Float): WidgetPalette {
    // The app's default ("Apple") scheme uses blue for both primary and secondaryContainer, which
    // would make selected and unselected buttons look alike. Use a neutral container there.
    val unselected = if (appleStyle) surfaceContainerHigh else secondaryContainer
    val onUnselected = if (appleStyle) onSurface else onSecondaryContainer

    return WidgetPalette(
        background = surfaceContainer.copy(alpha = backgroundAlpha),
        onBackground = onSurface,
        onBackgroundVariant = onSurfaceVariant,
        selected = primary,
        onSelected = onPrimary,
        unselected = unselected,
        onUnselected = onUnselected,
        outline = outline,
    )
}

private fun resolveSchemes(
    context: Context,
    config: WidgetConfigEntity,
    appSettings: AppSettingsEntity,
): Triple<ColorScheme, ColorScheme, Boolean> {
    val source = when (config.colorSource) {
        WidgetColorSource.App -> when (appSettings.colorStyle) {
            ColorStyle.Default -> null
            ColorStyle.Wallpaper -> WidgetColorSource.Wallpaper
            ColorStyle.Custom -> WidgetColorSource.Custom
        }
        else -> config.colorSource
    }

    return when (source) {
        null -> Triple(DefaultLightColorScheme, DefaultDarkColorScheme, true)
        WidgetColorSource.Wallpaper -> Triple(
            dynamicLightColorScheme(context),
            dynamicDarkColorScheme(context),
            false
        )
        else -> {
            val useAppAccent = config.colorSource == WidgetColorSource.App
            val seed = if (useAppAccent) appSettings.overrideMaterialColor else Color(config.customColor)
            val style = appSettings.paletteStyle
            val contrast = if (useAppAccent) appSettings.contrastLevel else 0.0
            Triple(
                dynamicColorScheme(seedColor = seed, isDark = false, isAmoled = false, style = style, contrastLevel = contrast),
                dynamicColorScheme(seedColor = seed, isDark = true, isAmoled = false, style = style, contrastLevel = contrast),
                false
            )
        }
    }
}

fun resolveWidgetColors(
    context: Context,
    config: WidgetConfigEntity,
    appSettings: AppSettingsEntity,
): WidgetColors {
    val (lightScheme, darkScheme, appleStyle) = resolveSchemes(context, config, appSettings)
    val alpha = config.backgroundOpacity.coerceIn(0, 100) / 100f

    val light = lightScheme.toWidgetPalette(appleStyle, alpha)
    val dark = darkScheme.toWidgetPalette(appleStyle, alpha)

    fun provider(pick: (WidgetPalette) -> Color): ColorProvider = when (config.theme) {
        WidgetTheme.System -> ColorProvider(day = pick(light), night = pick(dark))
        WidgetTheme.Light -> ColorProvider(pick(light))
        WidgetTheme.Dark -> ColorProvider(pick(dark))
    }

    return WidgetColors(
        background = provider { it.background },
        onBackground = provider { it.onBackground },
        onBackgroundVariant = provider { it.onBackgroundVariant },
        selected = provider { it.selected },
        onSelected = provider { it.onSelected },
        unselected = provider { it.unselected },
        onUnselected = provider { it.onUnselected },
        outline = provider { it.outline },
        light = light,
        dark = dark,
    )
}
