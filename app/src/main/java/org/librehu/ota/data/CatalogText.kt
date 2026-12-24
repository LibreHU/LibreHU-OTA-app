package org.librehu.ota.data

import android.content.Context
import androidx.annotation.StringRes
import org.librehu.ota.R

/**
 * Catalogue texts shown in the user's language. The catalogue (built-in or `catalog.json`) is written once, in
 * English; the names and descriptions that are words, not product names, have a translated resource here, keyed by
 * the app's id. An app without one keeps the catalogue's text.
 */
private val NAMES: Map<String, Int> =
    mapOf(
        "dialer" to R.string.catalog_name_dialer,
        "btnremap" to R.string.catalog_name_btnremap,
    )

private val DESCRIPTIONS: Map<String, Int> =
    mapOf(
        "service" to R.string.catalog_desc_service,
        "mcutools" to R.string.catalog_desc_mcutools,
        "helper" to R.string.catalog_desc_helper,
        "dashcam" to R.string.catalog_desc_dashcam,
        "kernelsu-next" to R.string.catalog_desc_kernelsu,
        "kernelsu-next-32" to R.string.catalog_desc_kernelsu,
    )

/** This app with its name and description translated when a resource exists for its id. */
fun CatalogApp.localized(context: Context): CatalogApp {
    fun text(
        @StringRes res: Int?,
        fallback: String,
    ) = res?.let { context.getString(it) } ?: fallback
    val n = text(NAMES[id], name)
    val d = if (description.isEmpty()) description else text(DESCRIPTIONS[id], description)
    return if (n == name && d == description) this else copy(name = n, description = d)
}

fun List<CatalogApp>.localized(context: Context): List<CatalogApp> = map { it.localized(context) }
