@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.max
import androidx.core.graphics.drawable.toBitmap
import org.librehu.ota.R
import org.librehu.ota.Transfers
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Task
import org.librehu.ota.ui.components.TaskBar
import org.librehu.ota.ui.components.statusLabel
import org.librehu.ota.ui.components.taskText
import org.librehu.ota.ui.components.working

/** Shape of the store icons: a rounded square, like the icons of an app store. */
val IconShape = RoundedCornerShape(percent = 25)

/**
 * Visible focus for the steering-wheel and front keys (car use): a 3 dp outline in the primary colour around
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

/** One line under an app's name: its state, its size when it only waits to be installed, its share and time left while it downloads. */
@Composable
fun stateLine(s: AppState): String {
    val context = LocalContext.current
    val size = s.release?.size ?: 0
    val t = s.task
    return when {
        !s.working && !s.installed && s.task == Task.Idle && size > 0 -> Transfers.size(context, size)
        t is Task.Downloading && t.progress >= 0 -> Transfers.percent(t.progress) + if (t.etaS >= 0) " · " + Transfers.duration(t.etaS) else ""
        else -> statusLabel(s).first
    }
}

/** Under an app's name while it works: the bar, then size, speed and time left (as an app store does). */
@Composable
private fun TaskLine(
    task: Task,
    lines: Int,
) {
    Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        TaskBar(task)
        Text(taskText(LocalContext.current, task), maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Material 3 Expressive icon button (shape morph on press) at the store's touch target (76 dp on the head unit).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StoreIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val dims = LocalStoreDims.current
    // Material 3 Expressive icon button sizes (m3.material.io, Icon buttons › Specs): M (56 dp, icon 24 dp) in the car,
    // S (40 dp) else; the touch area around it is the store's target (LocalMinimumInteractiveComponentSize).
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        enabled = enabled,
        modifier = if (dims.car) Modifier.minimumInteractiveComponentSize().size(IconButtonDefaults.mediumContainerSize()) else Modifier,
    ) { Icon(icon, label, Modifier.size(if (dims.car) IconButtonDefaults.mediumIconSize else IconButtonDefaults.smallIconSize)) }
}

/**
 * The main action of an app, as in an app store: Install / Update (filled), Open (tonal), Material 3 Expressive
 * buttons whose shape morphs on press; while it downloads, pause / resume and cancel (its bar is under the app's name:
 * [AppRow], or over the button on its page). [height]: the
 * button size (the store's touch target by default, larger on an app's page).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StoreAction(
    s: AppState,
    repo: AppRepository,
    open: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = LocalStoreDims.current.button,
) {
    val pkg = s.app.packageName
    // A Material 3 Expressive button size (S, M or L); its touch area is the store's target.
    val h = height
    val button = modifier.heightIn(min = h)
    val padding = ButtonDefaults.contentPaddingFor(h)
    val text = ButtonDefaults.textStyleFor(h)
    when (s.task) {
        is Task.Downloading ->
            TransferControls(paused = false, onToggle = { repo.pause(pkg) }, onCancel = { repo.cancel(pkg) }, modifier = modifier)
        is Task.Paused ->
            TransferControls(paused = true, onToggle = { repo.resume(pkg) }, onCancel = { repo.cancel(pkg) }, modifier = modifier)
        // Nothing to press: the bar and its words say it waits or installs.
        Task.Queued, Task.Installing -> {}
        else ->
            when {
                s.updateAvailable ->
                    Button(onClick = { repo.install(pkg) }, shapes = ButtonDefaults.shapesFor(h), modifier = button, contentPadding = padding) {
                        Text(stringResource(R.string.update), style = text, maxLines = 1)
                    }
                s.canInstall ->
                    Button(onClick = { repo.install(pkg) }, shapes = ButtonDefaults.shapesFor(h), modifier = button, contentPadding = padding) {
                        Text(stringResource(R.string.install), style = text, maxLines = 1)
                    }
                s.installed ->
                    FilledTonalButton(onClick = { open(pkg) }, shapes = ButtonDefaults.shapesFor(h), modifier = button, contentPadding = padding) {
                        Text(stringResource(R.string.open), style = text, maxLines = 1)
                    }
            }
    }
}

/** Buttons of a download: pause or resume, and cancel. */
@Composable
private fun TransferControls(
    paused: Boolean,
    onToggle: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (paused) {
            StoreIconButton(Symbols.PlayArrow, stringResource(R.string.tr_resume), onToggle)
        } else {
            StoreIconButton(Symbols.Pause, stringResource(R.string.tr_pause), onToggle)
        }
        StoreIconButton(Symbols.Close, stringResource(android.R.string.cancel), onCancel)
    }
}

/** An app in a shelf of the home page: icon, short name, state; the whole tile opens the app's page. */
@Composable
fun AppTile(
    s: AppState,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    // A Material surface that is a button (ripple, focus, role), the colour of the page under it.
    Surface(
        onClick = onClick,
        shape = Corner.large,
        color = Color.Transparent,
        modifier = Modifier.width(dims.tileWidth).storeFocus(Corner.large),
    ) {
    Column(Modifier.padding(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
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
            color = if (s.updateAvailable || s.working) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (s.working) TaskBar(s.task)
    }
    }
}

/**
 * An app in a list: a Material 3 Expressive list item (its shape morphs on press) with the icon, name, a line under it
 * (its progress while it downloads or installs) and its action at the end; the item opens the app's page.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppRow(
    s: AppState,
    line: String,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    val dims = LocalStoreDims.current
    ListItem(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = dims.target),
        leadingContent = { StoreAppIcon(s, dims.rowIcon) },
        supportingContent = { if (s.working) TaskLine(s.task, 4) else Text(line, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) },
        shapes = ListItemDefaults.shapes(),
        // Transparent: the row takes the colour of what holds it (page, search view); the pressed shape still shows.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    ) {
        // Two lines: the name stays whole on a phone (360 dp, font 130 %).
        Text(s.app.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Title of a section (a heading for screen readers), in Material's emphasized title style. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.titleLargeEmphasized,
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
        StoreIconButton(Symbols.MoreVert, stringResource(R.string.store_more_options), { open = true })
        // Material 3 Expressive menu: the standalone group shape and colour, item shapes by their place.
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = MenuDefaults.standaloneGroupShape,
            containerColor = MenuDefaults.groupStandardContainerColor,
        ) {
            entries.forEachIndexed { i, e ->
                DropdownMenuItem(
                    onClick = {
                        open = false
                        e.onClick()
                    },
                    text = { Text(e.label, style = MaterialTheme.typography.bodyLarge) },
                    shape = MenuDefaults.itemShape(i, entries.size).shape,
                    leadingIcon = e.icon?.let { { Icon(it, null) } },
                    modifier = Modifier.heightIn(min = dims.target),
                )
            }
        }
    }
}

/**
 * Top app bar of a page: Material 3 Expressive small top app bar with its subtitle (the state of the last check),
 * back on sub-pages, actions at the end. Taller on the head unit (its touch target).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StoreTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val dims = LocalStoreDims.current
    val height = max(TopAppBarDefaults.TopAppBarExpandedHeight, dims.target)
    val navigation: @Composable () -> Unit = {
        if (onBack != null) StoreIconButton(Symbols.ArrowBack, stringResource(R.string.back), onBack)
    }
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    val titleText: @Composable () -> Unit = {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    }
    if (subtitle != null) {
        TopAppBar(
            title = titleText,
            subtitle = {
                Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            },
            navigationIcon = navigation,
            actions = actions,
            expandedHeight = height,
            colors = colors,
        )
    } else {
        TopAppBar(title = titleText, navigationIcon = navigation, actions = actions, expandedHeight = height, colors = colors)
    }
}

/**
 * Downloads under every page while one runs (the downloads list is no longer a page of its own): the first app, its
 * wavy progress (Material 3 Expressive) with its size, speed and time left, how many wait after it, and the button that
 * opens the list.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadBar(
    apps: List<AppState>,
    onOpen: () -> Unit,
) {
    val running = apps.filter { it.working }
    // What moves first: a download, an install, then what waits.
    val first = running.minByOrNull { barOrder(it.task) } ?: return
    val dims = LocalStoreDims.current
    // Short screen (1024 × 600): one line each, so the page keeps its room.
    val lines = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700) 1 else 2
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .heightIn(min = dims.target)
                .padding(horizontal = dims.gutter, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            StoreAppIcon(first, dims.rowIcon / 4 * 3)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                val more = if (running.size > 1) "  ·  " + stringResource(R.string.store_downloads_more, running.size - 1) else ""
                // Read aloud when another app takes the bar, not at every new number under it.
                Text(
                    first.app.name + more,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TaskBar(first.task)
                Text(
                    taskText(LocalContext.current, first.task),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = onOpen,
                shapes = ButtonDefaults.shapesFor(dims.button),
                contentPadding = ButtonDefaults.contentPaddingFor(dims.button),
                modifier = Modifier.heightIn(min = dims.button),
            ) {
                Text(stringResource(R.string.store_downloads_open), style = ButtonDefaults.textStyleFor(dims.button))
            }
        }
    }
}

private fun barOrder(t: Task) =
    when (t) {
        is Task.Downloading -> 0
        Task.Installing -> 1
        Task.Queued -> 2
        else -> 3
    }

/** A page with nothing to show: one sentence, and the action that fills it when there is one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
            FilledTonalButton(
                onClick = onAction,
                shapes = ButtonDefaults.shapesFor(dims.button),
                contentPadding = ButtonDefaults.contentPaddingFor(dims.button),
                modifier = Modifier.heightIn(min = dims.button),
            ) { Text(action, style = ButtonDefaults.textStyleFor(dims.button)) }
        }
    }
}

/** Rows of one settings block (LibreHU-service's grouped lists): each row drawn with the shape of its place. */
@Composable
fun RowGroup(rows: List<@Composable (Shape) -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(Group.gap)) {
        rows.forEachIndexed { i, row -> row(Group.shape(i, rows.size)) }
    }
}

/**
 * A row that opens a page or runs an action, as LibreHU-service's: symbol in a tonal circle, title (body large,
 * medium) and supporting text, an arrow when it opens a page.
 */
@Composable
fun NavRow(
    title: String,
    supporting: String?,
    shape: Shape,
    icon: ImageVector,
    opens: Boolean = true,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val c = MaterialTheme.colorScheme
    // A Material 3 Expressive list item: the shape of its place in the block, morphing when pressed.
    ListItem(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = dims.settingRow).storeFocus(shape),
        leadingContent = {
            Surface(shape = Corner.full, color = c.secondaryContainer, contentColor = c.onSecondaryContainer, modifier = Modifier.size(dims.rowBadge)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, modifier = Modifier.size(dims.rowBadge * 0.54f)) }
            }
        },
        supportingContent =
            if (supporting.isNullOrEmpty()) {
                null
            } else {
                // Never cut with "…": a long text is shortened by its caller.
                { Text(supporting, style = MaterialTheme.typography.bodyMedium) }
            },
        trailingContent = if (opens) ({ Icon(Symbols.KeyboardArrowRight, null, modifier = Modifier.size(dims.rowArrow)) }) else null,
        verticalAlignment = Alignment.CenterVertically,
        shapes = ListItemDefaults.shapes(shape = shape),
        colors = ListItemDefaults.colors(containerColor = c.surfaceContainerHigh, supportingContentColor = c.onSurfaceVariant, trailingContentColor = c.onSurfaceVariant),
        contentPadding = PaddingValues(horizontal = dims.rowPadH, vertical = dims.rowPadV),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLargeEmphasized, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Title of a settings-like page (Settings, System, Files), as LibreHU-service's pages: headline large, a heading for
 * screen readers, the page's actions at its end.
 */
@Composable
fun PageTitle(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val dims = LocalStoreDims.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = dims.target).padding(start = dims.gutter, end = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}
