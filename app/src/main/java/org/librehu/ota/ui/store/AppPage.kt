package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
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
import org.librehu.ota.ui.updates.ChangesList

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
    val beta = pkg in settings.beta
    val hasBeta = s.app.betaFor(edition).isNotEmpty()

    val menu =
        buildList {
            if (s.installed) add(MenuEntry(stringResource(R.string.logs), Icons.AutoMirrored.Filled.Article) { logs = true })
            if (s.installed && s.release != null && !s.updateAvailable && !s.working) {
                add(MenuEntry(stringResource(R.string.reinstall), Icons.Default.Refresh) { repo.install(pkg) })
            }
            if (root && s.release != null && !s.working) {
                add(MenuEntry(stringResource(R.string.system_install), Icons.Default.PhonelinkSetup) { repo.prepareSystem(pkg) })
            }
            if (s.installed) {
                add(
                    MenuEntry(
                        stringResource(if (ignored) R.string.unignore else R.string.ignore),
                        if (ignored) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    ) { repo.setIgnored(pkg, !ignored) },
                )
            }
            if (s.task != Task.Idle && !s.working) add(MenuEntry(stringResource(R.string.dismiss), Icons.Default.Clear) { repo.dismiss(pkg) })
        }

    Column(Modifier.fillMaxSize()) {
        StoreTopBar("", onBack = onBack) { OverflowMenu(menu) }
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "head") { Head(s, beta, repo, open, onUninstall = { uninstall = true }) }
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
    onUninstall: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val context = LocalContext.current
    Column(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
            StoreAppIcon(s, dims.heroIcon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(s.app.name, style = MaterialTheme.typography.headlineMedium.emphasized(), maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                if (s.dataCode != null || s.systemCode != null) {
                    OutlinedButton(onClick = onUninstall, modifier = Modifier.weight(1f).heightIn(min = dims.target)) {
                        Text(stringResource(R.string.uninstall), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (s.updateAvailable || s.canInstall || s.installed) {
                    StoreAction(s, repo, open, Modifier.weight(1f), wide = true)
                }
            }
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

/** Stable or beta, as a two-segment button (the beta replaces the stable app: same package, same data). */
@Composable
private fun ChannelChoice(
    beta: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val dims = LocalStoreDims.current
    val labels = listOf(R.string.store_channel_stable, R.string.store_channel_beta)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(
                selected = (i == 1) == beta,
                onClick = { onChange(i == 1) },
                shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                modifier = Modifier.heightIn(min = dims.target),
                label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
            )
        }
    }
}
