@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.librehu.ota.R
import org.librehu.ota.Transfers
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.data.Screenshots
import org.librehu.ota.data.Shot
import org.librehu.ota.data.Task
import org.librehu.ota.install.Root
import org.librehu.ota.ui.components.InfoRow
import org.librehu.ota.ui.components.ScreenshotStrip
import org.librehu.ota.ui.components.TaskProgress
import org.librehu.ota.ui.components.isoDate
import org.librehu.ota.ui.components.statusLabel
import org.librehu.ota.ui.components.working
import org.librehu.ota.ui.details.LogsDialog
import org.librehu.ota.ui.details.UninstallDialog
import org.librehu.ota.ui.details.VersionsCard
import org.librehu.ota.ui.details.ChangesList

private val PageMaxWidth = Layout.textColumnMax

/**
 * An app's page, as in an app store: icon, name and source, a row of facts (version, size, channel), the main
 * actions (Uninstall, Install / Update / Open), screenshots, what it does, what is new, the channel (stable or beta),
 * details, every build kept; the rarer actions (log, /system, ignore updates) in the ⋮ menu.
 */
@Composable
fun AppPage(
    pkg: String,
    repo: AppRepository,
    open: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val apps by repo.apps.collectAsStateWithLifecycle()
    val edition by repo.editionFlow.collectAsStateWithLifecycle()
    val settings by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    val s = apps.firstOrNull { it.app.packageName == pkg }
    if (s == null) {
        Column(Modifier.fillMaxSize()) {
            StoreTopBar(stringResource(R.string.back), onBack = onBack)
        }
        return
    }
    var root by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { root = withContext(Dispatchers.IO) { Root.isAvailable() } }
    var logs by remember { mutableStateOf(false) }
    var uninstall by remember { mutableStateOf(false) }
    var shots by remember(s.app.id) { mutableStateOf<List<Shot>>(emptyList()) }
    LaunchedEffect(s.app.id) { shots = withContext(Dispatchers.IO) { Screenshots.forApp(s.app.id) } }
    val ignored = pkg in settings.ignored
    val beta = settings.isBeta(pkg)
    val hasBeta = s.app.betaFor(edition).isNotEmpty()

    val menu =
        buildList {
            if (s.installed) add(MenuEntry(stringResource(R.string.logs), Symbols.Article) { logs = true })
            if (s.installed) {
                add(
                    MenuEntry(
                        stringResource(if (ignored) R.string.unignore else R.string.ignore),
                        if (ignored) Symbols.NotificationsActive else Symbols.NotificationsOff,
                    ) { repo.setIgnored(pkg, !ignored) },
                )
            }
            if (s.task != Task.Idle && !s.working) add(MenuEntry(stringResource(R.string.dismiss), Symbols.Close) { repo.dismiss(pkg) })
        }

    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Index of the Versions item: the items before it, in the order of the list below.
    val versionsIndex =
        1 + listOf(shots.isNotEmpty(), s.app.description.isNotEmpty(), s.release?.let { s.updateAvailable || it.summary.isNotEmpty() } == true, hasBeta, true)
            .count { it }
    val more =
        buildList {
            add(MenuEntry(stringResource(R.string.versions), Symbols.History) { scope.launch { list.animateScrollToItem(versionsIndex) } })
            if (s.installed && s.updateAvailable) add(MenuEntry(stringResource(R.string.open), null) { open(pkg) })
            if (s.installed && s.release != null && !s.updateAvailable) add(MenuEntry(stringResource(R.string.reinstall), Symbols.Refresh) { repo.install(pkg) })
            if (root && s.release != null) add(MenuEntry(stringResource(R.string.system_install), Symbols.PhonelinkSetup) { repo.prepareSystem(pkg) })
        }

    Column(Modifier.fillMaxSize()) {
        StoreTopBar("", onBack = onBack) { OverflowMenu(menu) }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "head") { Head(s, beta, repo, open, more, onUninstall = { uninstall = true }) }
            if (shots.isNotEmpty()) {
                item(key = "shots") { Box(Modifier.fillMaxWidth()) { ScreenshotStrip(shots, dims.shotHeight.value.toInt()) } }
            }
            if (s.app.description.isNotEmpty()) {
                item(key = "about") {
                    Section(stringResource(R.string.store_about)) {
                        Text(s.app.description, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            s.release?.let { r ->
                if (s.updateAvailable || r.summary.isNotEmpty()) {
                    item(key = "new") {
                        Section(stringResource(R.string.details_whats_new)) {
                            if (r.summary.isNotEmpty()) Text(r.summary, style = MaterialTheme.typography.bodyLarge)
                            ChangesList(s, repo, r)
                        }
                    }
                }
            }
            if (hasBeta) {
                item(key = "channel") {
                    Section(stringResource(R.string.store_channel)) {
                        ChannelChoice(beta) { repo.setBeta(pkg, it) }
                        Text(stringResource(R.string.store_channel_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(key = "info") {
                Section(stringResource(R.string.details_info)) {
                    val none = stringResource(R.string.not_installed_short)
                    InfoRow("/data", s.dataName?.let { "$it (${s.dataCode})" } ?: none)
                    InfoRow("/system", s.systemName?.let { "$it (${s.systemCode})" } ?: none)
                    InfoRow(stringResource(R.string.details_available), s.release?.let { "${it.versionName} (${it.versionCode})" } ?: (s.checkError ?: "—"))
                    InfoRow(stringResource(R.string.details_branch), repo.branchOf(s.app, edition))
                    s.release?.let { r -> isoDate(r.publishedAt).takeIf { it.isNotEmpty() }?.let { InfoRow(stringResource(R.string.details_published), it) } }
                }
            }
            item(key = "versions") { Box(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth()) { VersionsCard(s, repo, root) } }
        }
    }
    if (logs) LogsDialog(s, repo) { logs = false }
    if (uninstall) UninstallDialog(s, repo, root) { uninstall = false }
}

/** Icon, name, source and state; the facts row; Uninstall and the main action; the progress of a running task. */
@Composable
private fun Head(
    s: AppState,
    beta: Boolean,
    repo: AppRepository,
    open: (String) -> Unit,
    more: List<MenuEntry>,
    onUninstall: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val context = LocalContext.current
    Column(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
            StoreAppIcon(s, dims.heroIcon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(s.app.name, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s.app.repo.substringBefore('/'), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(statusLabel(s).first, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val r = s.release
        val facts =
            buildList {
                add((r?.versionName ?: s.installedName ?: "—") to stringResource(R.string.store_fact_version))
                if (r != null && r.size > 0) add(Transfers.size(context, r.size) to stringResource(R.string.details_size))
                add(stringResource(if (beta) R.string.store_channel_beta else R.string.store_channel_stable) to stringResource(R.string.store_channel))
            }
        Facts(facts)
        if (s.working || s.task != Task.Idle) TaskProgress(s)
        if (!s.working) {
            HeroActions(s, repo, open, more, onUninstall)
        } else {
            StoreAction(s, repo, open)
        }
    }
}

/** A row of facts, value over its label, separated by thin lines (as the ratings row of an app store). */
@Composable
private fun Facts(facts: List<Pair<String, String>>) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        facts.forEachIndexed { i, (value, label) ->
            if (i > 0) VerticalDivider(Modifier.fillMaxHeight().padding(vertical = Space.sm))
            Column(Modifier.weight(1f).padding(horizontal = Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A titled part of the page, as wide as the text column. */
@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        SectionHeader(title)
        content()
    }
}

/**
 * Uninstall (outlined) and the main action as a Material 3 Expressive split button: Install / Update / Open, and its
 * menu (versions, open, reinstall, /system). Large buttons on the head unit, medium elsewhere; shapes morph on press.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroActions(
    s: AppState,
    repo: AppRepository,
    open: (String) -> Unit,
    more: List<MenuEntry>,
    onUninstall: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val h = dims.heroButton
    val pkg = s.app.packageName
    val text = ButtonDefaults.textStyleFor(h)
    val canUninstall = s.dataCode != null || s.systemCode != null
    val primary: Pair<String, () -> Unit>? =
        when {
            s.updateAvailable -> stringResource(R.string.update) to { repo.install(pkg) }
            s.canInstall -> stringResource(R.string.install) to { repo.install(pkg) }
            s.installed -> stringResource(R.string.open) to { open(pkg) }
            else -> null
        }
    val uninstall: @Composable (Modifier) -> Unit = { m ->
        OutlinedButton(
            onClick = onUninstall,
            shapes = ButtonDefaults.shapesFor(h),
            contentPadding = ButtonDefaults.contentPaddingFor(h),
            modifier = m.heightIn(min = h),
        ) { Text(stringResource(R.string.uninstall), style = text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    val main: @Composable (Modifier) -> Unit = { m ->
        val (label, action) = primary!!
        var menu by remember { mutableStateOf(false) }
        Box(m) {
            SplitButtonLayout(
                leadingButton = {
                    SplitButtonDefaults.LeadingButton(
                        onClick = action,
                        shapes = SplitButtonDefaults.leadingButtonShapesFor(h),
                        contentPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(h),
                        modifier = Modifier.heightIn(min = h),
                    ) { Text(label, style = text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                },
                trailingButton = {
                    SplitButtonDefaults.TrailingButton(
                        checked = menu,
                        onCheckedChange = { menu = it },
                        shapes = SplitButtonDefaults.trailingButtonShapesFor(h),
                        contentPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(h),
                        modifier = Modifier.heightIn(min = h),
                    ) {
                        Icon(
                            Symbols.KeyboardArrowDown,
                            stringResource(R.string.store_more_options),
                            Modifier.size(ButtonDefaults.iconSizeFor(h)).graphicsLayer { rotationZ = if (menu) 180f else 0f },
                        )
                    }
                },
            )
            // Material 3 Expressive menu: the standalone group shape and colour, item shapes by their place.
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                shape = MenuDefaults.standaloneGroupShape,
                containerColor = MenuDefaults.groupStandardContainerColor,
            ) {
                more.forEachIndexed { i, e ->
                    DropdownMenuItem(
                        onClick = {
                            menu = false
                            e.onClick()
                        },
                        text = { Text(e.label, style = MaterialTheme.typography.bodyLarge) },
                        shape = MenuDefaults.itemShape(i, more.size).shape,
                        leadingIcon = e.icon?.let { { Icon(it, null) } },
                        modifier = Modifier.heightIn(min = dims.target),
                    )
                }
            }
        }
    }
    HeroRow(Space.md) {
        if (primary != null) main(Modifier)
        if (canUninstall) uninstall(Modifier)
    }
}

/**
 * The main action, then the other one. Side by side when both texts fit whole: half of the row each, or the width of its
 * text for the main action when it is the longer; else one under the other (a phone, a large font, a long language).
 */
@Composable
private fun HeroRow(
    gap: Dp,
    content: @Composable () -> Unit,
) = Layout(content) { buttons, c ->
    if (buttons.isEmpty()) return@Layout layout(c.minWidth, 0) {}
    val space = gap.roundToPx()
    val natural = buttons.map { it.maxIntrinsicWidth(Constraints.Infinity) }
    val half = (c.maxWidth - space) / 2
    val stacked = buttons.size > 1 && natural.sum() + space > c.maxWidth
    val main = if (natural.all { it <= half }) half else natural.first().coerceAtLeast(half.coerceAtMost(c.maxWidth - space - natural.last()))
    val placed =
        buttons.mapIndexed { i, b ->
            val w = if (stacked || buttons.size == 1) c.maxWidth else if (i == 0) main else c.maxWidth - space - main
            b.measure(Constraints(minWidth = w, maxWidth = w))
        }
    val height = if (stacked) placed.sumOf { it.height } + space else placed.maxOfOrNull { it.height } ?: 0
    layout(c.maxWidth, height) {
        var y = 0
        placed.forEachIndexed { i, b ->
            // The main action at the end of the row, or on top.
            if (stacked) b.placeRelative(0, y) else b.placeRelative(if (i == 0) c.maxWidth - b.width else 0, (height - b.height) / 2)
            y += b.height + space
        }
    }
}

/**
 * Stable or beta, as a Material 3 Expressive connected button group (it replaces the segmented button): two toggle
 * buttons whose shape morphs when selected. The beta replaces the stable app (same package, same data).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChannelChoice(
    beta: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val dims = LocalStoreDims.current
    val labels = listOf(R.string.store_channel_stable, R.string.store_channel_beta)
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        labels.forEachIndexed { i, label ->
            val selected = (i == 1) == beta
            ToggleButton(
                checked = selected,
                onCheckedChange = { onChange(i == 1) },
                shapes =
                    if (i == 0) {
                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                    } else {
                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                    },
                colors = choiceColors(),
                modifier = Modifier.weight(1f).heightIn(min = dims.target).semantics { role = Role.RadioButton },
            ) {
                if (selected) {
                    Icon(Symbols.Check, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                }
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
