package org.librehu.ota.ui.store

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * The whole Material 3 colour scheme from one colour: the accent chosen in LibreHU Launcher. The same file in every
 * LibreHU app that follows it. Every role keeps the accent's hue at the tone Material gives it (m3.material.io,
 * Styles › Color › Roles), so buttons, menus, sliders and backgrounds go together and the text on them stays readable
 * whatever the colour. The launcher gives only this colour and light / dark, nothing else of its look.
 */

/** Tone (CIE L*) from which a colour reads at 4.5:1 on the lightest surface of a dark theme (tone 22). */
private const val DARK_PRIMARY_MIN = 65f

/** Tone up to which a colour reads at 4.5:1 on the darkest surface of a light theme (tone 90). */
private const val LIGHT_PRIMARY_MAX = 42f

// Chroma (OKLCh) of each palette, close to Material's tonal spot scheme; a greyer accent keeps its own.
private const val CONTAINER = 0.10f
private const val SECONDARY = 0.045f
private const val TERTIARY = 0.075f
private const val NEUTRAL = 0.008f
private const val NEUTRAL_VARIANT = 0.014f

/** [base] (its error colours are kept) redrawn from [accent]: the accent itself as primary when it is readable. */
internal fun accentScheme(
    base: ColorScheme,
    accent: Color,
    dark: Boolean,
): ColorScheme {
    val seed = Seed.of(accent.copy(alpha = 1f))

    fun main(tone: Int) = seed.at(tone.toFloat(), CONTAINER)

    fun second(tone: Int) = seed.at(tone.toFloat(), SECONDARY)

    fun third(tone: Int) = seed.turned(60f).at(tone.toFloat(), TERTIARY)

    fun grey(tone: Int) = seed.at(tone.toFloat(), NEUTRAL)

    fun greyVariant(tone: Int) = seed.at(tone.toFloat(), NEUTRAL_VARIANT)
    val tone = toneOf(seed.color)
    val primary =
        when {
            dark && tone < DARK_PRIMARY_MIN -> seed.at(DARK_PRIMARY_MIN, seed.chroma)
            !dark && tone > LIGHT_PRIMARY_MAX -> seed.at(LIGHT_PRIMARY_MAX, seed.chroma)
            else -> seed.color
        }

    fun pick(
        inDark: Int,
        inLight: Int,
    ) = if (dark) inDark else inLight
    return base.copy(
        primary = primary,
        onPrimary = main(pick(20, 100)),
        primaryContainer = main(pick(30, 90)),
        onPrimaryContainer = main(pick(90, 10)),
        inversePrimary = main(pick(40, 80)),
        secondary = second(pick(80, 40)),
        onSecondary = second(pick(20, 100)),
        secondaryContainer = second(pick(30, 90)),
        onSecondaryContainer = second(pick(90, 10)),
        tertiary = third(pick(80, 40)),
        onTertiary = third(pick(20, 100)),
        tertiaryContainer = third(pick(30, 90)),
        onTertiaryContainer = third(pick(90, 10)),
        background = grey(pick(6, 98)),
        onBackground = grey(pick(90, 10)),
        surface = grey(pick(6, 98)),
        onSurface = grey(pick(90, 10)),
        surfaceVariant = greyVariant(pick(30, 90)),
        onSurfaceVariant = greyVariant(pick(80, 30)),
        surfaceTint = primary,
        inverseSurface = grey(pick(90, 20)),
        inverseOnSurface = grey(pick(20, 95)),
        outline = greyVariant(pick(60, 50)),
        outlineVariant = greyVariant(pick(30, 80)),
        surfaceBright = grey(pick(24, 98)),
        surfaceDim = grey(pick(6, 87)),
        surfaceContainerLowest = grey(pick(4, 100)),
        surfaceContainerLow = grey(pick(10, 96)),
        surfaceContainer = grey(pick(12, 94)),
        surfaceContainerHigh = grey(pick(17, 92)),
        surfaceContainerHighest = grey(pick(22, 90)),
    )
}

/** WCAG contrast ratio of two opaque colours. */
internal fun contrast(
    a: Color,
    b: Color,
): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (min(x, y) + 0.05f)
}

/** Material's tone of [c]: its CIE L*, 0 (black) to 100 (white). */
internal fun toneOf(c: Color): Float {
    val y = c.luminance()
    return if (y <= 216f / 24389f) y * 24389f / 27f else 116f * cbrt(y) - 16f
}

/** A colour, its hue (radians) and its chroma in OKLCh. */
private class Seed(
    val color: Color,
    val hue: Float,
    val chroma: Float,
) {
    fun turned(degrees: Float) = Seed(color, hue + Math.toRadians(degrees.toDouble()).toFloat(), chroma)

    /** This hue at [tone], with [maxChroma] at most and no more than sRGB can show there. */
    fun at(
        tone: Float,
        maxChroma: Float,
    ): Color {
        val luminance = if (tone > 8f) ((tone + 16f) / 116f).pow(3) else tone * 27f / 24389f
        var c = min(chroma, maxChroma)
        repeat(40) {
            val rgb = solve(luminance, c)
            if (rgb.all { it in -0.0005f..1.0005f }) return Color(rgb[0].coerceIn(0f, 1f), rgb[1].coerceIn(0f, 1f), rgb[2].coerceIn(0f, 1f), 1f, ColorSpaces.LinearSrgb).convert(ColorSpaces.Srgb)
            c *= 0.88f
        }
        return Color(luminance, luminance, luminance, 1f, ColorSpaces.LinearSrgb).convert(ColorSpaces.Srgb)
    }

    /** Linear sRGB of this hue at chroma [c] whose luminance is [target] (found by halving). */
    private fun solve(
        target: Float,
        c: Float,
    ): FloatArray {
        var low = 0f
        var high = 1f
        var rgb = FloatArray(3)
        repeat(18) {
            val mid = (low + high) / 2f
            rgb = linearRgb(mid, c * cos(hue), c * sin(hue))
            if (0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2] < target) low = mid else high = mid
        }
        return rgb
    }

    companion object {
        /** OKLab (Björn Ottosson, public domain) of [c]. */
        fun of(c: Color): Seed {
            val l = c.convert(ColorSpaces.LinearSrgb)
            val x = cbrt(0.4122214708f * l.red + 0.5363325363f * l.green + 0.0514459929f * l.blue)
            val y = cbrt(0.2119034982f * l.red + 0.6806995451f * l.green + 0.1073969566f * l.blue)
            val z = cbrt(0.0883024619f * l.red + 0.2817188376f * l.green + 0.6299787005f * l.blue)
            val a = 1.9779984951f * x - 2.4285922050f * y + 0.4505937099f * z
            val b = 0.0259040371f * x + 0.7827717662f * y - 0.8086757660f * z
            return Seed(c, kotlin.math.atan2(b, a), hypot(a, b))
        }

        fun linearRgb(
            l: Float,
            a: Float,
            b: Float,
        ): FloatArray {
            val x = (l + 0.3963377774f * a + 0.2158037573f * b).pow(3)
            val y = (l - 0.1055613458f * a - 0.0638541728f * b).pow(3)
            val z = (l - 0.0894841775f * a - 1.2914855480f * b).pow(3)
            return floatArrayOf(
                4.0767416621f * x - 3.3077115913f * y + 0.2309699292f * z,
                -1.2684380046f * x + 2.6097574011f * y - 0.3413193965f * z,
                -0.0041960863f * x - 0.7034186147f * y + 1.7076147010f * z,
            )
        }
    }
}
