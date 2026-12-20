@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Screenshots
import org.librehu.ota.data.Shot

/** An app shown in the featured carousel, with the screenshot that represents it. */
class Featured(
    val app: AppState,
    val shot: Shot,
)

/**
 * The first screenshot of each app that has some (gallery of the LibreHU site), for the home page's carousel; empty
 * until the gallery is read, and without network (the carousel is then not shown).
 */
@Composable
fun rememberFeatured(apps: List<AppState>): List<Featured> {
    val ids = apps.map { it.app.id }
    val shots by produceState(emptyMap<String, Shot>(), ids) {
        value = withContext(Dispatchers.IO) { ids.mapNotNull { id -> Screenshots.forApp(id).firstOrNull()?.let { id to it } }.toMap() }
    }
    return apps.mapNotNull { s -> shots[s.app.id]?.let { Featured(s, it) } }
}

/**
 * "Featured", as at the top of an app store: screenshots of the apps in a Material 3 Expressive multi-browse
 * carousel (large items in front, smaller ones after). Each item opens its app's page; its name sits on an opaque
 * label that fades as the item narrows (an effect, no overshoot).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeaturedCarousel(
    items: List<Featured>,
    show: (String) -> Unit,
) {
    if (items.isEmpty()) return
    val dims = LocalStoreDims.current
    val state = rememberCarouselState { items.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = dims.featureWidth,
        itemSpacing = Space.sm,
        contentPadding = PaddingValues(horizontal = dims.gutter),
        modifier = Modifier.fillMaxWidth().height(dims.featureWidth * 9 / 16),
    ) { i ->
        val f = items[i]
        var focused by remember { mutableStateOf(false) }
        val ring = MaterialTheme.colorScheme.primary
        Box(
            Modifier
                .fillMaxSize()
                .onFocusChanged { focused = it.hasFocus }
                .maskClip(Corner.extraLarge)
                .then(if (focused) Modifier.maskBorder(BorderStroke(FocusRing, ring), Corner.extraLarge) else Modifier)
                .clickable(role = Role.Button, onClickLabel = f.app.app.name) { show(f.app.app.packageName) },
        ) {
            ShotImage(f.shot)
            val info = carouselItemDrawInfo
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = Corner.full,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Space.md)
                        .graphicsLayer {
                            // Fully shown on a large item, gone before the item is half its size (no text cut by the mask).
                            val span = info.maxSize - info.minSize
                            val ratio = if (span <= 0f) 1f else (info.size - info.minSize) / span
                            alpha = ((ratio - 0.5f) * 2f).coerceIn(0f, 1f)
                        },
            ) {
                Row(
                    Modifier.padding(start = Space.xs, end = Space.lg, top = Space.xs, bottom = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    StoreAppIcon(f.app, dims.rowIcon / 4 * 3)
                    Column {
                        Text(shortName(f.app.app.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stateLine(f.app), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** A screenshot filling its item (cropped to it), a quiet surface until it is loaded. */
@Composable
private fun ShotImage(shot: Shot) {
    val context = LocalContext.current
    val width = with(LocalDensity.current) { LocalStoreDims.current.featureWidth.roundToPx() }
    val bmp by produceState<Bitmap?>(null, shot.url, width) {
        value = withContext(Dispatchers.IO) { Screenshots.bitmap(context, shot.url, width) }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        bmp?.let { Image(it.asImageBitmap(), shot.caption.ifEmpty { null }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
