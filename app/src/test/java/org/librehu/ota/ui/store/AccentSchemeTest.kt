package org.librehu.ota.ui.store

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scheme drawn from the launcher's colour: always readable, and really the launcher's colour. */
class AccentSchemeTest {
    /** LibreHU Launcher's colours as it publishes them (dark, light), then any colour of its RGB picker. */
    private val presets =
        listOf(
            0xFF8AB4F8 to 0xFF1A73E8,
            0xFF78D9EC to 0xFF12858F,
            0xFF81C995 to 0xFF188038,
            0xFFFDD663 to 0xFFB06000,
            0xFFFCAD70 to 0xFFE8710A,
            0xFFF28B82 to 0xFFD93025,
            0xFFFF8BCB to 0xFFC5221F,
            0xFFC58AF9 to 0xFF9334E6,
        )
    private val custom = listOf(0xFFFF9800, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFF1A237E, 0xFFFFFFFF, 0xFF000000, 0xFF808080)

    private fun scheme(
        argb: Long,
        dark: Boolean,
    ) = accentScheme(if (dark) darkColorScheme() else lightColorScheme(), Color(argb), dark)

    @Test
    fun textIsReadableOnEveryRoleWhateverTheColour() {
        for (dark in listOf(true, false)) {
            for (argb in presets.map { if (dark) it.first else it.second } + custom) {
                val s = scheme(argb, dark)
                val surfaces = listOf(s.background, s.surface, s.surfaceContainerLowest, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest)
                val pairs =
                    listOf(
                        "onPrimary" to (s.onPrimary to s.primary),
                        "onPrimaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
                        "onSecondary" to (s.onSecondary to s.secondary),
                        "onSecondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
                        "onSurfaceVariant on secondaryContainer" to (s.onSurfaceVariant to s.secondaryContainer),
                        "onTertiary" to (s.onTertiary to s.tertiary),
                        "onTertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
                        "inverseOnSurface" to (s.inverseOnSurface to s.inverseSurface),
                    ) + surfaces.flatMap { listOf("primary" to (s.primary to it), "onSurface" to (s.onSurface to it), "onSurfaceVariant" to (s.onSurfaceVariant to it)) }
                for ((name, p) in pairs) {
                    val c = contrast(p.first, p.second)
                    assertTrue("$name ${"%08X".format(argb)} dark=$dark: $c", c >= 4.5f)
                }
            }
        }
    }

    @Test
    fun theLauncherColourIsKeptAsItIs() {
        for ((dark, _) in presets) assertEquals(Color(dark), scheme(dark, true).primary)
        assertEquals(Color(0xFFFF9800), scheme(0xFFFF9800, true).primary)
    }

    @Test
    fun menusAndBackgroundsFollowTheColourToo() {
        // Red: the selected row and the surfaces lean to red, nothing stays blue.
        for (dark in listOf(true, false)) {
            val s = scheme(if (dark) 0xFFF28B82 else 0xFFD93025, dark)
            for (c in listOf(s.primary, s.primaryContainer, s.secondary, s.secondaryContainer, s.surfaceContainerHigh, s.outline)) assertTrue("$c dark=$dark", c.red > c.blue)
        }
        val blue = scheme(0xFF8AB4F8, true)
        assertTrue(blue.secondaryContainer.blue > blue.secondaryContainer.red)
    }

    @Test
    fun tonesFollowMaterial() {
        val s = scheme(0xFF81C995, true)
        assertEquals(30f, toneOf(s.primaryContainer), 0.6f)
        assertEquals(30f, toneOf(s.secondaryContainer), 0.6f)
        assertEquals(12f, toneOf(s.surfaceContainer), 0.6f)
        assertEquals(90f, toneOf(s.onSurface), 0.6f)
        assertEquals(100f, toneOf(scheme(0xFF188038, false).onPrimary), 0.1f)
    }
}
