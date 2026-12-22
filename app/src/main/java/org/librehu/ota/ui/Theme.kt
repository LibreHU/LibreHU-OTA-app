package org.librehu.ota.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Colours the pages read directly ([CarColors]): derived from the Material scheme of the moment (store/StoreTheme). */
data class CarPalette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val textDim: Color,
) {
    companion object {
        fun from(
            scheme: ColorScheme,
            dark: Boolean,
        ) = CarPalette(
            dark = dark,
            background = scheme.surface,
            surface = scheme.surfaceContainer,
            surfaceHigh = scheme.surfaceContainerHighest,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            text = scheme.onSurface,
            textDim = scheme.onSurfaceVariant,
        )
    }
}

/** Light / dark and accent from [ThemeFollower] (headlights → night mode, or the launcher's theme). */
object CarThemeState {
    var dark: Boolean by mutableStateOf(true)

    /** Accent chosen in LibreHU Launcher (ARGB), 0 without the launcher: then the wallpaper's or the seed colours. */
    var accent: Int by mutableIntStateOf(0)
}

/** The palette of the moment, set by StoreTheme; snapshot state so the UI recomposes on theme changes. */
object CarColors {
    var palette: CarPalette by mutableStateOf(CarPalette.from(org.librehu.ota.ui.store.SeedDark, true))

    val SurfaceHigh: Color get() = palette.surfaceHigh
    val Accent: Color get() = palette.accent
    val OnAccent: Color get() = palette.onAccent
    val Text: Color get() = palette.text
    val TextDim: Color get() = palette.textDim
    val Background: Color get() = palette.background
    val Surface: Color get() = palette.surface
}
