@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.annotation.StringRes
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import org.librehu.ota.R
import org.librehu.ota.data.AppState

/** Shelves of the home page, in this order; an app missing from [CATEGORY] goes to [OTHER]. */
enum class Shelf(
    @StringRes val title: Int,
) {
    ESSENTIALS(R.string.store_cat_essentials),
    MEDIA(R.string.store_cat_media),
    PROJECTION(R.string.store_cat_projection),
    TOOLS(R.string.store_cat_tools),
    OTHER(R.string.store_cat_other),
}

/** Shelf of each catalogue app id (catalog.json). */
private val CATEGORY: Map<String, Shelf> =
    mapOf(
        "service" to Shelf.ESSENTIALS,
        "launcher" to Shelf.ESSENTIALS,
        "ota" to Shelf.ESSENTIALS,
        "helper" to Shelf.ESSENTIALS,
        "dialer" to Shelf.MEDIA,
        "fm" to Shelf.MEDIA,
        "disc" to Shelf.MEDIA,
        "viper" to Shelf.MEDIA,
        "easysource" to Shelf.MEDIA,
        "headunit" to Shelf.PROJECTION,
        "carplay" to Shelf.PROJECTION,
        "widgets" to Shelf.TOOLS,
        "btnremap" to Shelf.TOOLS,
        "dashcam" to Shelf.TOOLS,
        "mcutools" to Shelf.TOOLS,
        "kernelsu-next" to Shelf.TOOLS,
        "kernelsu-next-32" to Shelf.TOOLS,
    )

val AppState.shelf: Shelf get() = CATEGORY[app.id] ?: Shelf.OTHER

/** Icon of a catalogue app that is not installed: the app's own Material 3 Expressive icon, background then foreground. */
private val ICONS: Map<String, Pair<Int, Int>> =
    mapOf(
        "service" to (R.drawable.store_icon_service_bg to R.drawable.store_icon_service_fg),
        "launcher" to (R.drawable.store_icon_launcher_bg to R.drawable.store_icon_launcher_fg),
        "dialer" to (R.drawable.store_icon_dialer_bg to R.drawable.store_icon_dialer_fg),
        "fm" to (R.drawable.store_icon_fm_bg to R.drawable.store_icon_fm_fg),
        "widgets" to (R.drawable.store_icon_widgets_bg to R.drawable.store_icon_widgets_fg),
        "btnremap" to (R.drawable.store_icon_btnremap_bg to R.drawable.store_icon_btnremap_fg),
        "easysource" to (R.drawable.store_icon_easysource_bg to R.drawable.store_icon_easysource_fg),
        "disc" to (R.drawable.store_icon_disc_bg to R.drawable.store_icon_disc_fg),
        "viper" to (R.drawable.store_icon_viper_bg to R.drawable.store_icon_viper_fg),
        "helper" to (R.drawable.store_icon_helper_bg to R.drawable.store_icon_helper_fg),
        "headunit" to (R.drawable.store_icon_headunit_bg to R.drawable.store_icon_headunit_fg),
        "carplay" to (R.drawable.store_icon_carplay_bg to R.drawable.store_icon_carplay_fg),
        "dashcam" to (R.drawable.store_icon_dashcam_bg to R.drawable.store_icon_dashcam_fg),
        "ota" to (R.drawable.store_icon_ota_bg to R.drawable.store_icon_ota_fg),
    )

/** Background and foreground drawables of [id]'s store icon, null for an app outside LibreHU. */
fun storeIcon(id: String): Pair<Int, Int>? = ICONS[id]

/** Symbol shown for an app with no store icon (outside LibreHU), on a tonal square. */
@Composable
fun storeSymbol(id: String): ImageVector =
    when (id) {
        "mcutools" -> Symbols.Memory
        "kernelsu-next", "kernelsu-next-32" -> Symbols.Security
        else -> Symbols.Apps
    }

/** Name without the "LibreHU " every app carries, for the tiles where room is short; the full name elsewhere. */
fun shortName(name: String): String = name.removePrefix("LibreHU ").ifBlank { name }.replaceFirstChar { it.titlecase() }

/** True when [query] (words, any case and accents) is found in the app's name, description, package or id. */
fun AppState.matches(query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val text = fold(listOf(app.name, app.description, app.packageName, app.id).joinToString(" "))
    return words.all { fold(it) in text }
}

private fun fold(s: String): String =
    java.text.Normalizer
        .normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
