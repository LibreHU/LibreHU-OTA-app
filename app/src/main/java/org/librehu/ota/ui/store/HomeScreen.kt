package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.ui.status

/**
 * Home of the store: a search field, the state of the last check, the updates waiting (with "Update all"), then the
 * apps on shelves by kind (essentials, sound and calls, projection, tools), as in an app store.
 */
@Composable
fun HomeScreen(
    repo: AppRepository,
    show: (String) -> Unit,
    onUpdates: () -> Unit,
    menu: List<MenuEntry>,
) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val apps by repo.apps.collectAsStateWithLifecycle()
    val busy by repo.busy.collectAsStateWithLifecycle()
    val message by repo.message.collectAsStateWithLifecycle()
    val offline by repo.offline.collectAsStateWithLifecycle()
    val settings by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val updates = apps.filter { it.updateAvailable && it.app.packageName !in settings.ignored }
    val featured = rememberFeatured(apps)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = dims.gutter, end = Space.xs, top = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            SearchField(query, { query = it }, Modifier.weight(1f))
            IconButton(onClick = { repo.check() }, enabled = !busy, modifier = Modifier.size(dims.target)) {
                Icon(Icons.Default.Refresh, stringResource(R.string.check))
            }
            OverflowMenu(menu)
        }
        CheckState(status(context, busy, message, repo.lastCheck, offline), busy)
        val list = rememberLazyListState()
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            if (query.isNotBlank()) {
                val found = apps.filter { it.matches(query) }
                if (found.isEmpty()) {
                    item { EmptyBlock(stringResource(R.string.store_search_none, query.trim())) }
                }
                items(found, key = { "q-" + it.app.packageName }) { s ->
                    Box(Modifier.padding(horizontal = dims.gutter - Space.sm)) {
                        AppRow(s, stateLine(s), onClick = { show(s.app.packageName) }) {}
                    }
                }
            } else {
                if (apps.isEmpty() && !busy) {
                    item { EmptyBlock(stringResource(R.string.apps_empty), action = stringResource(R.string.check_now)) { repo.check() } }
                }
                if (updates.isNotEmpty()) {
                    item { UpdatesCard(updates, onUpdateAll = { repo.updateAll() }, onSee = onUpdates) }
                }
                if (featured.isNotEmpty()) {
                    item(key = "featured") {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            SectionHeader(stringResource(R.string.store_featured), Modifier.padding(horizontal = dims.gutter))
                            FeaturedCarousel(featured, show)
                        }
                    }
                }
                for (shelf in Shelf.entries) {
                    val onShelf = apps.filter { it.shelf == shelf }
                    if (onShelf.isEmpty()) continue
                    item(key = "shelf-" + shelf.name) { ShelfRow(stringResource(shelf.title), onShelf, show) }
                }
            }
        }
    }
}

/** The search field of the home page: magnifier, text, and a clear button once something is typed. */
@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = LocalStoreDims.current
    TextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier.heightIn(min = dims.target),
        placeholder = { Text(stringResource(R.string.store_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }, modifier = Modifier.size(dims.target)) {
                    Icon(Icons.Default.Close, stringResource(R.string.store_search_clear))
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = Corner.full,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
    )
}

/** State of the last check under the search field; the M3 Expressive loading indicator while it runs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CheckState(
    text: String,
    busy: Boolean,
) {
    val dims = LocalStoreDims.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = dims.gutter, vertical = Space.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        if (busy) LoadingIndicator(Modifier.size(Space.xxxl))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Updates waiting: how many, which apps, "Update all", and the way to the list. */
@Composable
private fun UpdatesCard(
    updates: List<AppState>,
    onUpdateAll: () -> Unit,
    onSee: () -> Unit,
) {
    val dims = LocalStoreDims.current
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = Corner.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = dims.gutter),
    ) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (s in updates.take(4)) StoreAppIcon(s, dims.rowIcon / 4 * 3)
                Column(Modifier.weight(1f).padding(start = Space.sm)) {
                    SectionHeader(stringResource(R.string.store_updates_count, updates.size))
                    Text(
                        updates.joinToString(", ") { shortName(it.app.name) },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onUpdateAll, modifier = Modifier.heightIn(min = dims.target)) { Text(stringResource(R.string.update_all)) }
                TextButton(onClick = onSee, modifier = Modifier.heightIn(min = dims.target)) { Text(stringResource(R.string.store_see_updates)) }
            }
        }
    }
}

/** A shelf: its title, then its apps in a row that scrolls sideways. */
@Composable
private fun ShelfRow(
    title: String,
    apps: List<AppState>,
    show: (String) -> Unit,
) {
    val dims = LocalStoreDims.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionHeader(title, Modifier.padding(horizontal = dims.gutter))
        LazyRow(
            contentPadding = PaddingValues(horizontal = dims.gutter - Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            items(apps, key = { it.app.packageName }) { s -> AppTile(s) { show(s.app.packageName) } }
        }
    }
}
