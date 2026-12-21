@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.Transfers
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.ui.components.installedLine
import org.librehu.ota.ui.components.updateLine

private val RowMinWidth = Layout.listColumnMin

/**
 * "My apps", as in an app store's "Manage apps": the updates waiting (with "Update all" and the ignored ones), and
 * the LibreHU apps installed on this unit.
 */
@Composable
fun MyAppsScreen(
    repo: AppRepository,
    open: (String) -> Unit,
    show: (String) -> Unit,
    startTab: Int = 0,
) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val apps by repo.apps.collectAsStateWithLifecycle()
    val busy by repo.busy.collectAsStateWithLifecycle()
    val settings by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    var tab by rememberSaveable(startTab) { mutableIntStateOf(startTab) }
    val updates = apps.filter { it.updateAvailable && it.app.packageName !in settings.ignored }
    val ignored = apps.filter { it.updateAvailable && it.app.packageName in settings.ignored }
    val installed = apps.filter { it.installed }

    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                modifier = Modifier.heightIn(min = dims.target),
                text = { Text(stringResource(R.string.store_tab_updates, updates.size), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                modifier = Modifier.heightIn(min = dims.target),
                text = { Text(stringResource(R.string.apps_installed, installed.size), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
        val grid = rememberLazyGridState()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(RowMinWidth),
            state = grid,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = dims.gutter - Space.sm, end = dims.gutter - Space.sm, top = Space.md, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            if (tab == 0) {
                updatesTab(updates, ignored, busy, repo, open, show)
            } else {
                if (installed.isEmpty()) {
                    full { EmptyBlock(stringResource(R.string.store_none_installed)) }
                }
                items(installed, key = { "i-" + it.app.packageName }) { s ->
                    val beta = s.app.packageName in settings.beta
                    val line = installedLine(s) + if (beta) "  ·  " + stringResource(R.string.store_channel_beta) else ""
                    AppRow(s, line, onClick = { show(s.app.packageName) }) { StoreAction(s, repo, open) }
                }
            }
        }
    }
}

/** An item over the whole width of the grid (titles, empty states, buttons). */
private fun LazyGridScope.full(
    key: String? = null,
    content: @Composable () -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.updatesTab(
    updates: List<AppState>,
    ignored: List<AppState>,
    busy: Boolean,
    repo: AppRepository,
    open: (String) -> Unit,
    show: (String) -> Unit,
) {
    if (updates.isEmpty()) {
        full {
            val offline by repo.offline.collectAsStateWithLifecycle()
            EmptyBlock(
                // "Everything is up to date" only after a check: never checked (or no network since) says so.
                when {
                    repo.lastCheck == 0L && offline -> stringResource(R.string.offline_never)
                    repo.lastCheck == 0L -> stringResource(R.string.never_checked)
                    else -> stringResource(R.string.updates_none)
                },
                action = if (busy) null else stringResource(R.string.check_now),
            ) { repo.check() }
        }
    } else {
        full(key = "update-all") {
            val dims = LocalStoreDims.current
            Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                val context = LocalContext.current
                val total = updates.sumOf { it.release?.size ?: 0 }
                Text(
                    if (total > 0) Transfers.size(context, total) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { repo.updateAll() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = dims.target)) { Text(stringResource(R.string.update_all)) }
            }
        }
    }
    items(updates, key = { "u-" + it.app.packageName }) { s ->
        val context = LocalContext.current
        val size = s.release?.size ?: 0
        val line = updateLine(s) + if (size > 0) "  ·  " + Transfers.size(context, size) else ""
        AppRow(s, line, onClick = { show(s.app.packageName) }) { StoreAction(s, repo, open) }
    }
    if (ignored.isNotEmpty()) {
        full(key = "ignored") {
            SectionHeader(stringResource(R.string.updates_ignored, ignored.size), Modifier.padding(start = Space.sm, top = Space.lg))
        }
        items(ignored, key = { "x-" + it.app.packageName }) { s ->
            val dims = LocalStoreDims.current
            AppRow(s, updateLine(s), onClick = { show(s.app.packageName) }) {
                TextButton(onClick = { repo.setIgnored(s.app.packageName, false) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = dims.target)) {
                    Text(stringResource(R.string.unignore))
                }
            }
        }
    }
}
