@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import android.content.Context
import android.os.Build
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librehu.ota.R
import org.librehu.ota.ui.CarColors
import org.librehu.ota.ui.CarPalette

/*
 * The store look of LibreHU Apps (DESIGN_RULES.md at the root of the repository): Material 3 Expressive, laid out like
 * an app store. Two sizes: the head unit (76 dp targets, nothing under 20 sp, from the Google Design for Driving
 * minimums) and phones / tablets (Material's 48 dp and type scale). The colours follow LibreHU Launcher (light / dark
 * and accent), else the wallpaper on Android 12 and later, else a blue seed scheme (the one of LibreHU-service).
 */

/** Spacing scale of the store (Material's 4 dp grid). Every gap and padding of the store screens comes from here. */
object Space {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp
}

/** Layout breakpoints of the store. */
object Layout {
    /** Widest a column of text gets on a large screen, so lines stay short enough to read. */
    val textColumnMax: Dp = 840.dp

    /** Narrowest column of the app lists: one column on a phone, two on the head unit and tablets. */
    val listColumnMin: Dp = 420.dp
}

/** Width of the focus outline (steering-wheel and front keys), as in the LibreHU kit. */
val FocusRing: Dp = 3.dp

/** Corner radius scale of Material 3 Expressive (m3.material.io, Shape › Corner radius scale). */
object Corner {
    val small = RoundedCornerShape(8.dp)
    val medium = RoundedCornerShape(12.dp)
    val large = RoundedCornerShape(16.dp)
    val largeIncreased = RoundedCornerShape(20.dp)
    val extraLarge = RoundedCornerShape(28.dp)
    val full = RoundedCornerShape(50)
}

/**
 * Settings blocks as LibreHU-service draws them (the grouped lists of Android 16 Settings): rows of one block rounded
 * outside ([outer]), nearly square between rows ([inner]), [gap] apart. Corners of the Material 3 Expressive segmented
 * list (m3.material.io, Lists › Specs: 16 dp outer, 4 dp inner).
 */
object Group {
    val outer: Dp = 16.dp
    val inner: Dp = 4.dp
    val gap: Dp = 2.dp

    /** Shape of row [i] of [count] in a block. */
    fun shape(
        i: Int,
        count: Int,
    ): Shape {
        val top = if (i == 0) outer else inner
        val bottom = if (i == count - 1) outer else inner
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }

    /** A block of one row. */
    val single: Shape = RoundedCornerShape(outer)
}

/** Sizes that differ between the head unit and a phone or tablet. */
@Immutable
data class StoreDims(
    /** On the head unit: car minimums (headunit-car-ux). */
    val car: Boolean,
    /** Smallest touch target: 76 dp in the car (Design for Driving), 48 dp elsewhere (Material). */
    val target: Dp,
    /** Side margin of the pages. */
    val gutter: Dp,
    /** App icon in a list row. */
    val rowIcon: Dp,
    /** App icon of a tile in a carousel. */
    val tileIcon: Dp,
    /** Width of a tile in a carousel (icon and its name under it). */
    val tileWidth: Dp,
    /** App icon at the top of an app's page. */
    val heroIcon: Dp,
    /** Height of a screenshot in an app's page. */
    val shotHeight: Dp,
    /** Height of the main buttons of an app's page (Material 3 Expressive button sizes: large in the car, medium else). */
    val heroButton: Dp,
    /** Width of a large item of the featured carousel (its height is 9 / 16 of it, as the screenshots). */
    val featureWidth: Dp,
    /** Smallest row of a settings block (88 dp in the car, as LibreHU-service; Material's one-line list item else). */
    val settingRow: Dp,
    /** Inner padding of a settings row, sides and top / bottom (LibreHU-service: 24 and 14 dp in the car). */
    val rowPadH: Dp,
    val rowPadV: Dp,
    /** Tonal circle of a row's symbol, and the arrow of a row that opens a page (LibreHU-service: 52 and 32 dp). */
    val rowBadge: Dp,
    val rowArrow: Dp,
    /**
     * Height of the buttons that are not the page's main action, from the Material 3 Expressive button sizes
     * (m3.material.io, Buttons › Specs): M (56 dp) in the car, S (40 dp) else. The touch area around them is
     * [target] (LocalMinimumInteractiveComponentSize), so they stay easy to hit while keeping the spec's size.
     */
    val button: Dp,
) {
    companion object {
        val Car = StoreDims(car = true, target = 76.dp, gutter = 24.dp, rowIcon = 64.dp, tileIcon = 96.dp, tileWidth = 160.dp, heroIcon = 112.dp, shotHeight = 240.dp, heroButton = 96.dp, featureWidth = 440.dp, settingRow = 88.dp, rowPadH = 24.dp, rowPadV = 14.dp, rowBadge = 52.dp, rowArrow = 32.dp, button = ButtonDefaults.MediumContainerHeight)
        val Phone = StoreDims(car = false, target = 48.dp, gutter = 16.dp, rowIcon = 48.dp, tileIcon = 72.dp, tileWidth = 120.dp, heroIcon = 72.dp, shotHeight = 200.dp, heroButton = 56.dp, featureWidth = 320.dp, settingRow = 56.dp, rowPadH = 16.dp, rowPadV = 12.dp, rowBadge = 40.dp, rowArrow = 24.dp, button = ButtonDefaults.MinHeight)
    }
}

val LocalStoreDims = staticCompositionLocalOf { StoreDims.Phone }

/** True under [StoreTheme]: the pages shared with the car styles then take the store's type scale and targets. */
val LocalInStore = staticCompositionLocalOf { false }

/**
 * The head unit: LibreHU-service or the stock Jancar services installed, or an Autochips AC8257 / AC8227L board.
 * Elsewhere (phone, tablet) the store keeps Material's sizes, which are already readable at arm's length.
 */
fun isHeadUnit(context: Context): Boolean {
    val pm = context.packageManager
    val installed = { pkg: String -> runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess }
    if (installed("org.librehu.service") || installed("com.jancar.services")) return true
    val ids = listOf(Build.DEVICE, Build.PRODUCT, Build.BOARD, Build.HARDWARE).joinToString(" ").lowercase()
    return "ac8257" in ids || "ac8227" in ids
}

private val SeedDark =
    darkColorScheme(
        primary = Color(0xFF94CDF7),
        onPrimary = Color(0xFF00344F),
        primaryContainer = Color(0xFF004C70),
        onPrimaryContainer = Color(0xFFCAE6FF),
        secondary = Color(0xFFB6C9D8),
        onSecondary = Color(0xFF21323E),
        secondaryContainer = Color(0xFF374955),
        onSecondaryContainer = Color(0xFFD2E5F5),
        tertiary = Color(0xFFE9BF8F),
        onTertiary = Color(0xFF442B07),
        tertiaryContainer = Color(0xFF5E411B),
        onTertiaryContainer = Color(0xFFFFDDB8),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF0F1417),
        onBackground = Color(0xFFDFE3E7),
        surface = Color(0xFF0F1417),
        onSurface = Color(0xFFDFE3E7),
        surfaceVariant = Color(0xFF41484D),
        onSurfaceVariant = Color(0xFFC1C7CE),
        outline = Color(0xFF8B9198),
        outlineVariant = Color(0xFF41484D),
        inverseSurface = Color(0xFFDFE3E7),
        inverseOnSurface = Color(0xFF2C3134),
        inversePrimary = Color(0xFF2A6A92),
        surfaceDim = Color(0xFF0F1417),
        surfaceBright = Color(0xFF353A3D),
        surfaceContainerLowest = Color(0xFF0A0F12),
        surfaceContainerLow = Color(0xFF171C20),
        surfaceContainer = Color(0xFF1B2024),
        surfaceContainerHigh = Color(0xFF262B2E),
        surfaceContainerHighest = Color(0xFF303539),
    )

private val SeedLight =
    lightColorScheme(
        primary = Color(0xFF2A6A92),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCAE6FF),
        onPrimaryContainer = Color(0xFF001E30),
        secondary = Color(0xFF4F6170),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD2E5F5),
        onSecondaryContainer = Color(0xFF0B1D29),
        tertiary = Color(0xFF775A2F),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB8),
        onTertiaryContainer = Color(0xFF2A1800),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF6FAFE),
        onBackground = Color(0xFF171C20),
        surface = Color(0xFFF6FAFE),
        onSurface = Color(0xFF171C20),
        surfaceVariant = Color(0xFFDDE3EA),
        onSurfaceVariant = Color(0xFF41484D),
        outline = Color(0xFF71787E),
        outlineVariant = Color(0xFFC1C7CE),
        inverseSurface = Color(0xFF2C3134),
        inverseOnSurface = Color(0xFFEDF1F5),
        inversePrimary = Color(0xFF94CDF7),
        surfaceDim = Color(0xFFD6DADF),
        surfaceBright = Color(0xFFF6FAFE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F4F8),
        surfaceContainer = Color(0xFFEAEEF2),
        surfaceContainerHigh = Color(0xFFE4E9ED),
        surfaceContainerHighest = Color(0xFFDFE3E7),
    )

/**
 * [base] with its primary roles taken from the launcher's [accent] (as in LibreHU-service): the accent on a dark
 * theme, a darker shade on a light one so text on it stays readable, containers mixed with the surface.
 */
private fun withAccent(
    base: ColorScheme,
    accent: Color,
    dark: Boolean,
): ColorScheme {
    val primary = if (dark) accent else lerp(accent, Color.Black, 0.35f)
    val onPrimary = if (primary.luminance() > 0.45f) Color.Black else Color.White
    val container = lerp(accent, base.surface, if (dark) 0.62f else 0.78f)
    val onContainer = if (dark) lerp(accent, Color.White, 0.75f) else lerp(accent, Color.Black, 0.7f)
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        inversePrimary = if (dark) lerp(accent, Color.Black, 0.35f) else accent,
        surfaceTint = primary,
    )
}

private fun flex(w: Int) = Font(R.font.google_sans_flex, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Google Sans Flex (SIL OFL 1.1, third_party/GoogleSansFlex-OFL.txt), as in LibreHU-service. */
private val GoogleSansFlex = FontFamily(flex(400), flex(500), flex(600), flex(700))

/** Material's type scale (with its emphasized styles) in Google Sans Flex: phones and tablets. */
private val PhoneTypography: Typography = Typography().withFamily(GoogleSansFlex)

/**
 * The same scale enlarged for a screen read from the driver's seat: body 24 sp, nothing under 20 sp
 * (headunit-car-ux). Weights, emphasized weights and letter spacing stay Material's.
 */
private val CarTypography: Typography =
    Typography().withFamily(GoogleSansFlex).let { t ->
        fun TextStyle.at(size: Int, line: Int) = copy(fontSize = size.sp, lineHeight = line.sp)
        Typography(
            displayLarge = t.displayLarge.at(72, 80),
            displayMedium = t.displayMedium.at(60, 68),
            displaySmall = t.displaySmall.at(52, 60),
            headlineLarge = t.headlineLarge.at(44, 52),
            headlineMedium = t.headlineMedium.at(36, 44),
            headlineSmall = t.headlineSmall.at(30, 38),
            titleLarge = t.titleLarge.at(28, 36),
            titleMedium = t.titleMedium.at(26, 32),
            titleSmall = t.titleSmall.at(24, 30),
            bodyLarge = t.bodyLarge.at(24, 32),
            bodyMedium = t.bodyMedium.at(22, 30),
            bodySmall = t.bodySmall.at(20, 28),
            labelLarge = t.labelLarge.at(22, 28),
            labelMedium = t.labelMedium.at(20, 26),
            labelSmall = t.labelSmall.at(20, 26),
            displayLargeEmphasized = t.displayLargeEmphasized.at(72, 80),
            displayMediumEmphasized = t.displayMediumEmphasized.at(60, 68),
            displaySmallEmphasized = t.displaySmallEmphasized.at(52, 60),
            headlineLargeEmphasized = t.headlineLargeEmphasized.at(44, 52),
            headlineMediumEmphasized = t.headlineMediumEmphasized.at(36, 44),
            headlineSmallEmphasized = t.headlineSmallEmphasized.at(30, 38),
            titleLargeEmphasized = t.titleLargeEmphasized.at(28, 36),
            titleMediumEmphasized = t.titleMediumEmphasized.at(26, 32),
            titleSmallEmphasized = t.titleSmallEmphasized.at(24, 30),
            bodyLargeEmphasized = t.bodyLargeEmphasized.at(24, 32),
            bodyMediumEmphasized = t.bodyMediumEmphasized.at(22, 30),
            bodySmallEmphasized = t.bodySmallEmphasized.at(20, 28),
            labelLargeEmphasized = t.labelLargeEmphasized.at(22, 28),
            labelMediumEmphasized = t.labelMediumEmphasized.at(20, 26),
            labelSmallEmphasized = t.labelSmallEmphasized.at(20, 26),
        )
    }

/** Every style of [this] (emphasized ones too) in [family]. */
private fun Typography.withFamily(family: FontFamily): Typography =
    Typography(
        displayLarge = displayLarge.copy(fontFamily = family),
        displayMedium = displayMedium.copy(fontFamily = family),
        displaySmall = displaySmall.copy(fontFamily = family),
        headlineLarge = headlineLarge.copy(fontFamily = family),
        headlineMedium = headlineMedium.copy(fontFamily = family),
        headlineSmall = headlineSmall.copy(fontFamily = family),
        titleLarge = titleLarge.copy(fontFamily = family),
        titleMedium = titleMedium.copy(fontFamily = family),
        titleSmall = titleSmall.copy(fontFamily = family),
        bodyLarge = bodyLarge.copy(fontFamily = family),
        bodyMedium = bodyMedium.copy(fontFamily = family),
        bodySmall = bodySmall.copy(fontFamily = family),
        labelLarge = labelLarge.copy(fontFamily = family),
        labelMedium = labelMedium.copy(fontFamily = family),
        labelSmall = labelSmall.copy(fontFamily = family),
        displayLargeEmphasized = displayLargeEmphasized.copy(fontFamily = family),
        displayMediumEmphasized = displayMediumEmphasized.copy(fontFamily = family),
        displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = family),
        headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = family),
        headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = family),
        headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = family),
        titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = family),
        titleMediumEmphasized = titleMediumEmphasized.copy(fontFamily = family),
        titleSmallEmphasized = titleSmallEmphasized.copy(fontFamily = family),
        bodyLargeEmphasized = bodyLargeEmphasized.copy(fontFamily = family),
        bodyMediumEmphasized = bodyMediumEmphasized.copy(fontFamily = family),
        bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = family),
        labelLargeEmphasized = labelLargeEmphasized.copy(fontFamily = family),
        labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = family),
        labelSmallEmphasized = labelSmallEmphasized.copy(fontFamily = family),
    )

/**
 * The store's theme over [content]. Colours: the launcher's light / dark and accent ([CarColors.source]), the
 * wallpaper's scheme on Android 12+ when the launcher gives no accent, the seed scheme otherwise. While shown, the
 * pages shared with the car styles (zips, settings…) read the same colours through [CarColors.store].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StoreTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val source = CarColors.source
    val dark = source.dark
    val default = if (dark) CarPalette.DEFAULT_ACCENT_DARK else CarPalette.DEFAULT_ACCENT_LIGHT
    val accent = source.accent.takeIf { it != default }
    val scheme =
        remember(dark, accent, preview) {
            val base =
                when {
                    Build.VERSION.SDK_INT >= 31 && !preview -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    dark -> SeedDark
                    else -> SeedLight
                }
            if (accent != null) withAccent(base, accent, dark) else base
        }
    val car = remember { !preview && isHeadUnit(context) }
    val palette =
        remember(scheme, dark) {
            CarPalette(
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
    DisposableEffect(palette) {
        CarColors.store = palette
        onDispose { CarColors.store = null }
    }
    // Edge-to-edge while the store is shown (Android's and Material's rule): the bars draw over the app, the store's
    // app bars and navigation take the insets. Back to the system bars for the car styles, whose frames are fixed.
    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity, dark) {
        activity?.let { a ->
            val style =
                if (dark) {
                    androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
            a.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
        onDispose { activity?.window?.let { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, true) } }
    }
    val dims = if (car) StoreDims.Car else StoreDims.Phone
    CompositionLocalProvider(LocalStoreDims provides dims, LocalInStore provides true) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = if (car) CarTypography else PhoneTypography,
        ) {
            // Touch area of every Material component: 76 dp in the car (Design for Driving), 48 dp else. Components
            // keep their Material 3 Expressive size (button M, icon button M…) inside it.
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides dims.target, content = content)
        }
    }
}
