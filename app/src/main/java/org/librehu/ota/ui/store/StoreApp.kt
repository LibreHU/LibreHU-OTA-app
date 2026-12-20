package org.librehu.ota.ui.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.ui.InfoContent
import org.librehu.ota.ui.RecoveryBanner
import org.librehu.ota.ui.cars.CarsScreen
import org.librehu.ota.ui.compile.CompileScreen
import org.librehu.ota.ui.components.working
import org.librehu.ota.ui.downloads.DownloadsScreen
import org.librehu.ota.ui.settings.SettingsScreen
import org.librehu.ota.ui.status
import org.librehu.ota.ui.zips.ConfigsPanel
import org.librehu.ota.ui.zips.ZipsPanel

/** Destinations of the store's navigation (rail on the head unit and tablets, bar at the bottom on phones). */
enum class Dest(
    val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    HOME(R.string.store_nav_home, Icons.Outlined.Home, Icons.Filled.Home),
    MY_APPS(R.string.store_nav_my_apps, Icons.Outlined.Apps, Icons.Filled.Apps),
    FILES(R.string.store_nav_files, Icons.Outlined.Folder, Icons.Filled.Folder),
    SYSTEM(R.string.store_nav_system, Icons.Outlined.Memory, Icons.Filled.Memory),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
}

/** Pages opened over a destination (back returns to it). */
private object Sub {
    const val DOWNLOADS = "downloads"
    const val INFO = "info"
}

/**
 * LibreHU Apps laid out as an app store (Material 3 Expressive): five destinations in an adaptive navigation (wide
 * rail with labels on the head unit, the default of Material's navigation suite elsewhere: bar on a phone, rail on a
 * tablet), an app's page over them, the running downloads in a bar under every page. The install engine
 * ([AppRepository]) is the one of the car styles: only the screens differ.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StoreApp(
    repo: AppRepository,
    open: (String) -> Unit,
    onBulk: () -> Unit,
) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val apps by repo.apps.collectAsStateWithLifecycle()
    val settings by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    var dest by rememberSaveable { mutableStateOf(Dest.HOME) }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var myAppsTab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = details != null || sub != null || dest != Dest.HOME) {
        when {
            details != null -> details = null
            sub != null -> sub = null
            else -> dest = Dest.HOME
        }
    }
    val updates = apps.count { it.updateAvailable && it.app.packageName !in settings.ignored }
    val show: (String) -> Unit = { details = it }
    val go: (Dest) -> Unit = {
        dest = it
        details = null
        sub = null
    }
    val menu =
        listOf(
            MenuEntry(stringResource(R.string.nav_downloads), Icons.Default.Download) { sub = Sub.DOWNLOADS },
            MenuEntry(stringResource(R.string.info_title), Icons.Default.Info) { sub = Sub.INFO },
        )

    val type =
        if (dims.car) {
            NavigationSuiteType.WideNavigationRailExpanded
        } else {
            NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())
        }
    NavigationSuiteScaffold(
        navigationSuiteType = type,
        containerColor = MaterialTheme.colorScheme.surface,
        navigationItems = {
            for (d in Dest.entries) {
                val selected = dest == d
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { go(d) },
                    icon = { Icon(if (selected) d.selectedIcon else d.icon, null) },
                    label = { Text(stringResource(d.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationSuiteType = type,
                    badge = if (d == Dest.MY_APPS && updates > 0) ({ Badge { Text("$updates") } }) else null,
                    modifier = if (dims.car) Modifier.heightIn(min = dims.target) else Modifier,
                )
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            val pending by repo.pendingRecovery.collectAsStateWithLifecycle()
            if (pending.isNotEmpty()) RecoveryBanner(pending) { repo.rebootRecovery() }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val d = details
                when {
                    d != null -> AppPage(d, repo, open, onBack = { details = null })
                    sub == Sub.DOWNLOADS ->
                        Page(stringResource(R.string.nav_downloads), onBack = { sub = null }) { DownloadsScreen(repo, show) }
                    sub == Sub.INFO ->
                        Page(stringResource(R.string.info_title), onBack = { sub = null }) { InfoContent() }
                    else ->
                        when (dest) {
                            Dest.HOME ->
                                HomeScreen(repo, show, onUpdates = {
                                    myAppsTab = 0
                                    go(Dest.MY_APPS)
                                }, menu = menu)
                            Dest.MY_APPS -> {
                                val busy by repo.busy.collectAsStateWithLifecycle()
                                val message by repo.message.collectAsStateWithLifecycle()
                                val offline by repo.offline.collectAsStateWithLifecycle()
                                Page(
                                    stringResource(R.string.store_nav_my_apps),
                                    subtitle = status(context, busy, message, repo.lastCheck, offline),
                                    actions = {
                                        IconButton(onClick = { repo.check() }, enabled = !busy, modifier = Modifier.size(dims.target)) {
                                            Icon(Icons.Default.Refresh, stringResource(R.string.check))
                                        }
                                        OverflowMenu(menu)
                                    },
                                ) { MyAppsScreen(repo, open, show, myAppsTab) }
                            }
                            Dest.FILES -> Page(stringResource(R.string.store_nav_files), actions = { OverflowMenu(menu) }) { FilesScreen(show) }
                            Dest.SYSTEM -> Page(stringResource(R.string.store_nav_system), actions = { OverflowMenu(menu) }) { SystemScreen(repo, onBulk) }
                            Dest.SETTINGS -> Page(stringResource(R.string.nav_settings), actions = { OverflowMenu(menu) }) { SettingsScreen(repo) }
                        }
                }
            }
            if (sub != Sub.DOWNLOADS) DownloadBar(apps) { sub = Sub.DOWNLOADS }
        }
    }
}

/** A destination or a sub-page: its top bar, then its content over the rest of the height. */
@Composable
private fun Page(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        StoreTopBar(title, subtitle, onBack, actions)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

/** Files: flashable zips, configuration files and car profiles, one tab each. */
@Composable
private fun FilesScreen(show: (String) -> Unit) {
    val dims = LocalStoreDims.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(R.string.zips_tab_zips, R.string.zips_tab_configs, R.string.nav_cars)
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { i, label ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    modifier = Modifier.heightIn(min = dims.target),
                    text = { Text(stringResource(label), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> ZipsPanel()
                1 -> ConfigsPanel()
                else -> CarsScreen(show)
            }
        }
    }
}

/**
 * System: restart (normally or into TWRP), install several apps in /system at once, then the native code of the apps
 * (compilation). The LibreHU install guide for the stock ROM comes here next (plans of the redesign).
 */
@Composable
private fun SystemScreen(
    repo: AppRepository,
    onBulk: () -> Unit,
) {
    val dims = LocalStoreDims.current
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dims.gutter),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.padding(vertical = Space.sm),
        ) {
            item { SystemButton(stringResource(R.string.reboot), Icons.Default.PowerSettingsNew) { repo.reboot() } }
            item { SystemButton(stringResource(R.string.reboot_recovery), Icons.Default.RestartAlt) { repo.rebootRecovery() } }
            item { SystemButton(stringResource(R.string.bulk_title), Icons.Default.SystemUpdateAlt, onBulk) }
        }
        Text(
            stringResource(R.string.nav_compile),
            style = MaterialTheme.typography.titleLarge.emphasized(),
            modifier = Modifier.padding(start = dims.gutter, top = Space.sm),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) { CompileScreen() }
    }
}

@Composable
private fun SystemButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = dims.target)) {
        Icon(icon, null)
        Text(label, modifier = Modifier.padding(start = Space.sm), maxLines = 1)
    }
}
