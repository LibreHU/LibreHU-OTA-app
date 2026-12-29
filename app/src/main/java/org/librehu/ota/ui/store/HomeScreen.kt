@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AppBarWithSearch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.data.PhoneInternet
import org.librehu.ota.ui.status

/**
 * Home of the store, as in an app store: Material 3 Expressive app bar with search (full-screen results), the state of
 * the last check, the updates waiting (with "Update all"), the featured screenshots, then the apps on shelves by kind.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val phone by PhoneInternet.phone.collectAsStateWithLifecycle()
    val settings by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    val updates = apps.filter { it.updateAvailable && it.app.packageName !in settings.ignored }
    val featured = rememberFeatured(apps)

    val query = rememberTextFieldState()
    val search = rememberSearchBarState()
    val scope = rememberCoroutineScope()
    val inputField: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            textFieldState = query,
            searchBarState = search,
            onSearch = {},
            modifier = Modifier.heightIn(min = dims.target),
            placeholder = {
                // Never cut, on a phone with a big font too: a little smaller, else « Search » alone.
                val style = MaterialTheme.typography.bodyLarge
                var short by remember { mutableStateOf(false) }
                Text(
                    stringResource(if (short) R.string.aot_search else R.string.store_search_hint),
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.8f, maxFontSize = style.fontSize),
                    onTextLayout = { if (it.hasVisualOverflow) short = true },
                )
            },
            leadingIcon = {
                if (search.currentValue == SearchBarValue.Expanded) {
                    StoreIconButton(Symbols.ArrowBack, stringResource(R.string.back), { scope.launch { search.animateToCollapsed() } })
                } else {
                    Icon(Symbols.Search, null)
                }
            },
            trailingIcon = {
                if (query.text.isNotEmpty()) StoreIconButton(Symbols.Close, stringResource(R.string.store_search_clear), { query.clearText() })
            },
        )
    }

    Column(Modifier.fillMaxSize()) {
        AppBarWithSearch(
            state = search,
            inputField = inputField,
            actions = {
                StoreIconButton(Symbols.Refresh, stringResource(R.string.check), { repo.check() }, enabled = !busy)
                OverflowMenu(menu)
            },
        )
        ExpandedFullScreenSearchBar(state = search, inputField = inputField) {
            val text = query.text.toString()
            val found = if (text.isBlank()) apps else apps.filter { it.matches(text) }
            LazyColumn(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                contentPadding = PaddingValues(horizontal = dims.gutter - Space.sm, vertical = Space.sm),
            ) {
                if (found.isEmpty()) item { EmptyBlock(stringResource(R.string.store_search_none, text.trim()), action = stringResource(R.string.store_search_clear)) { query.clearText() } }
                items(found, key = { "q-" + it.app.packageName }) { s ->
                    AppRow(s, stateLine(s), onClick = {
                        scope.launch { search.animateToCollapsed() }
                        show(s.app.packageName)
                    }) {}
                }
            }
        }
        CheckState(status(context, busy, message, repo.lastCheck, offline, phone), busy)
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            if (apps.isEmpty() && !busy) {
                item { EmptyBlock(stringResource(R.string.apps_empty), action = stringResource(R.string.check_now)) { repo.check() } }
            }
            if (updates.isNotEmpty()) {
                item(key = "updates") { UpdatesCard(updates, onUpdateAll = { repo.updateAll() }, onSee = onUpdates) }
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

/** State of the last check under the app bar; the M3 Expressive loading indicator while it runs (a short wait). */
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
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Updates waiting, in a filled card: their number in a Material 3 Expressive shape (Cookie 9 sided, the one expressive
 * accent of the page), which apps, "Update all", and the way to the list.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdatesCard(
    updates: List<AppState>,
    onUpdateAll: () -> Unit,
    onSee: () -> Unit,
) {
    val dims = LocalStoreDims.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = Corner.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = dims.gutter),
    ) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(dims.rowIcon),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${updates.size}", style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                }
                Column(Modifier.weight(1f)) {
                    SectionHeader(stringResource(R.string.store_updates_count, updates.size))
                    Text(
                        updates.joinToString(", ") { shortName(it.app.name) },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // One under the other when they do not fit (phone, big font).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onUpdateAll, shapes = ButtonDefaults.shapesFor(dims.button), contentPadding = ButtonDefaults.contentPaddingFor(dims.button), modifier = Modifier.heightIn(min = dims.button)) {
                    Text(stringResource(R.string.update_all), style = ButtonDefaults.textStyleFor(dims.button))
                }
                TextButton(onClick = onSee, shapes = ButtonDefaults.shapesFor(dims.button), contentPadding = ButtonDefaults.contentPaddingFor(dims.button), modifier = Modifier.heightIn(min = dims.button)) {
                    Text(stringResource(R.string.store_see_updates), style = ButtonDefaults.textStyleFor(dims.button))
                }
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
