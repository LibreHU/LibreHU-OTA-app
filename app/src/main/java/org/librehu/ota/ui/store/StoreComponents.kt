package org.librehu.ota.ui.store

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import org.librehu.ota.R
import org.librehu.ota.Transfers
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Task
import org.librehu.ota.ui.components.statusLabel
import org.librehu.ota.ui.components.working

/** Shape of the store icons: a rounded square, like the icons of an app store. */
val IconShape = RoundedCornerShape(percent = 25)

/**
 * Visible focus for the steering-wheel and front keys (headunit-car-ux): a 3 dp outline in the primary colour around
 * the element. Goes before `clickable`, so it sees the focus of what follows.
 */
@Composable
fun Modifier.storeFocus(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    return this
        .onFocusChanged { focused = it.hasFocus }
        .then(if (focused) Modifier.border(BorderStroke(FocusRing, color), shape) else Modifier)
}

/**
 * Icon of an app: Android's when installed (it shows the BETA tag of a beta build), else the app's own store icon,
 * else a symbol on a tonal square (apps outside LibreHU).
 */
@Composable
fun StoreAppIcon(
    s: AppState,
    size: Dp,
) {
    val context = LocalContext.current
    val pkg = s.app.packageName
    val bitmap =
        remember(pkg, s.installed) {
            val d: Drawable? = if (s.installed) runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull() else null
            d?.toBitmap(192, 192)?.asImageBitmap()
        }
    if (bitmap != null) {
        Image(bitmap, null, Modifier.size(size))
        return
    }
    val layers = storeIcon(s.app.id)
    Box(Modifier.size(size).clip(IconShape), contentAlignment = Alignment.Center) {
        if (layers != null) {
            // Adaptive icon layers are 108 dp of which the middle 72 show: drawn at 1.5 × the size, clipped.
            Image(painterResource(layers.first), null, Modifier.requiredSize(size * 1.5f))
            Image(painterResource(layers.second), null, Modifier.requiredSize(size * 1.5f))
        } else {
            Box(Modifier.size(size).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(storeSymbol(s.app.id), null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(size / 2))
            }
        }
    }
}

/** One line under an app's name: its state, or its size when it is only waiting to be installed. */
@Composable
fun stateLine(s: AppState): String {
    val context = LocalContext.current
    val size = s.release?.size ?: 0
    return when {
        !s.working && !s.installed && s.task == Task.Idle && size > 0 -> Transfers.size(context, size)
        else -> statusLabel(s).first
    }
}

/**
 * The main action of an app, as in an app store: Install / Update (filled), Open (tonal); while it works, the progress
 * with pause / resume and cancel. [wide]: the buttons take the whole width (an app's page).
 */
@Composable
fun StoreAction(
    s: AppState,
    repo: AppRepository,
    open: (String) -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val dims = LocalStoreDims.current
    val pkg = s.app.packageName
    val button = modifier.heightIn(min = dims.target).then(if (wide) Modifier.fillMaxWidth() else Modifier)
    when (val t = s.task) {
        is Task.Downloading ->
            ProgressControls(t.progress, paused = false, onToggle = { repo.pause(pkg) }, onCancel = { repo.cancel(pkg) }, modifier = modifier)
        is Task.Paused ->
            ProgressControls(t.progress, paused = true, onToggle = { repo.resume(pkg) }, onCancel = { repo.cancel(pkg) }, modifier = modifier)
        Task.Queued, Task.Installing ->
            Box(modifier.size(dims.target), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        else ->
            when {
                s.updateAvailable -> Button(onClick = { repo.install(pkg) }, modifier = button) { Text(stringResource(R.string.update), maxLines = 1) }
                s.canInstall -> Button(onClick = { repo.install(pkg) }, modifier = button) { Text(stringResource(R.string.install), maxLines = 1) }
                s.installed -> FilledTonalButton(onClick = { open(pkg) }, modifier = button) { Text(stringResource(R.string.open), maxLines = 1) }
            }
    }
}

/** A download: its ring with the percentage, then pause or resume, and cancel. */
@Composable
private fun ProgressControls(
    progress: Float,
    paused: Boolean,
    onToggle: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = LocalStoreDims.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dims.target), contentAlignment = Alignment.Center) {
            val color = if (paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
            if (progress >= 0) {
                CircularProgressIndicator(progress = { progress }, color = color)
                Text("${(progress * 100).toInt()}", style = MaterialTheme.typography.labelSmall)
            } else {
                CircularProgressIndicator(color = color)
            }
        }
        IconButton(onClick = onToggle, modifier = Modifier.size(dims.target)) {
            if (paused) {
                Icon(Icons.Default.PlayArrow, stringResource(R.string.tr_resume), tint = MaterialTheme.colorScheme.primary)
            } else {
                Icon(Icons.Default.Pause, stringResource(R.string.tr_pause))
            }
        }
        IconButton(onClick = onCancel, modifier = Modifier.size(dims.target)) {
            Icon(Icons.Default.Close, stringResource(android.R.string.cancel))
        }
    }
}

/** An app in a shelf of the home page: icon, short name, state; the whole tile opens the app's page. */
@Composable
fun AppTile(
    s: AppState,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    Column(
        Modifier
            .width(dims.tileWidth)
            .storeFocus(Corner.large)
            .clip(Corner.large)
            .clickable(onClick = onClick)
            .padding(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        StoreAppIcon(s, dims.tileIcon)
        Text(
            shortName(s.app.name),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stateLine(s),
            style = MaterialTheme.typography.bodySmall,
            color = if (s.updateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An app in a list: icon, name, a line under it, and its action at the end; the row opens the app's page. */
@Composable
fun AppRow(
    s: AppState,
    line: String,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    val dims = LocalStoreDims.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dims.target)
            .storeFocus(Corner.large)
            .clip(Corner.large)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.sm, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        StoreAppIcon(s, dims.rowIcon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(s.app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** Title of a section (a heading for screen readers). */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.emphasized(),
        modifier = modifier.semantics { heading() },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** An entry of a ⋮ menu. */
class MenuEntry(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

/** ⋮ button and its menu. */
@Composable
fun OverflowMenu(entries: List<MenuEntry>) {
    if (entries.isEmpty()) return
    val dims = LocalStoreDims.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(dims.target)) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.store_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (e in entries) {
                DropdownMenuItem(
                    text = { Text(e.label, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = e.icon?.let { { Icon(it, null) } },
                    onClick = {
                        open = false
                        e.onClick()
                    },
                    modifier = Modifier.heightIn(min = dims.target),
                )
            }
        }
    }
}

/** Top bar of a page: back (sub-pages), title, a line of state under it, and actions at the end. */
@Composable
fun StoreTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val dims = LocalStoreDims.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dims.target)
            .padding(start = if (onBack != null) Space.xs else dims.gutter, end = Space.xs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(dims.target)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall.emphasized(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        actions()
    }
}

/**
 * Downloads under every page while one runs (the downloads list is no longer a page of its own): the first app, its
 * progress, how many wait after it, and the button that opens the list.
 */
@Composable
fun DownloadBar(
    apps: List<AppState>,
    onOpen: () -> Unit,
) {
    val running = apps.filter { it.working }
    val first = running.firstOrNull() ?: return
    val dims = LocalStoreDims.current
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .heightIn(min = dims.target)
                .padding(horizontal = dims.gutter, vertical = Space.sm)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            StoreAppIcon(first, dims.rowIcon / 4 * 3)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                val more = if (running.size > 1) "  ·  " + stringResource(R.string.store_downloads_more, running.size - 1) else ""
                Text(first.app.name + more, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                when (val t = first.task) {
                    is Task.Downloading -> {
                        if (t.progress >= 0) {
                            LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Text(
                            Transfers.progressText(context, t.progress, t.done, t.total, t.speed, t.etaS),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> Text(statusLabel(first).first, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = dims.target)) {
                Text(stringResource(R.string.store_downloads_open))
            }
        }
    }
}

/** A page with nothing to show: one sentence, and the action that fills it when there is one. */
@Composable
fun EmptyBlock(
    title: String,
    hint: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val dims = LocalStoreDims.current
    Column(
        Modifier.fillMaxWidth().padding(dims.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            FilledTonalButton(onClick = onAction, modifier = Modifier.heightIn(min = dims.target)) { Text(action) }
        }
    }
}
