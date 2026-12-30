@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.data.PhoneInternet
import org.librehu.ota.ui.InfoContent
import org.librehu.ota.ui.RecoveryBanner
import org.librehu.ota.ui.TouchAlertDialog
import org.librehu.ota.ui.cars.CarsScreen
import org.librehu.ota.ui.compile.CompileScreen
import org.librehu.ota.ui.downloads.DownloadsScreen
import org.librehu.ota.ui.settings.SettingsScreen
import org.librehu.ota.ui.status
import org.librehu.ota.ui.zips.ConfigsPanel
import org.librehu.ota.ui.zips.ZipsPanel
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment

/** Destinations of the store's navigation (rail on the head unit and tablets, bar at the bottom on phones). */
enum class Dest(
    val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
) {
    HOME(R.string.store_nav_home, R.drawable.ms_home, R.drawable.ms_home_fill1),
    MY_APPS(R.string.store_nav_my_apps, R.drawable.ms_apps, R.drawable.ms_apps_fill1),
    FILES(R.string.store_nav_files, R.drawable.ms_folder, R.drawable.ms_folder_fill1),
    SYSTEM(R.string.store_nav_system, R.drawable.ms_memory, R.drawable.ms_memory_fill1),
    SETTINGS(R.string.nav_settings, R.drawable.ms_settings, R.drawable.ms_settings_fill1),
}

/** An app's page asked by another app ([EXTRA] = its package), read by [StoreApp]. */
object StoreLaunch {
    const val EXTRA = "org.librehu.ota.extra.PACKAGE"
    var pkg: String? by mutableStateOf(null)
}

/** Pages opened over a destination (back returns to it). */
private object Sub {
    const val DOWNLOADS = "downloads"
    const val INFO = "info"
    const val INSTALL = "install"
    const val COMPILE = "compile"
}

/**
 * LibreHU Apps laid out as an app store (Material 3 Expressive): five destinations in an adaptive navigation (wide
 * rail with labels on the head unit, the default of Material's navigation suite elsewhere: bar on a phone, rail on a
 * tablet), an app's page over them, the running downloads in a bar under every page. The install engine
 * is [AppRepository]. The same whatever the launcher's style, in its light / dark and accent colour (`ThemeFollower`).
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
    // Opened on an app's page by another app (LibreHU-service's "Install" button: extra StoreLaunch.EXTRA).
    LaunchedEffect(StoreLaunch.pkg) {
        StoreLaunch.pkg?.let {
            details = it
            StoreLaunch.pkg = null
        }
    }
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
            MenuEntry(stringResource(R.string.nav_downloads), Symbols.Download) { sub = Sub.DOWNLOADS },
            MenuEntry(stringResource(R.string.info_title), Symbols.Info) { sub = Sub.INFO },
        )

    val type =
        if (dims.car) {
            NavigationSuiteType.WideNavigationRailExpanded
        } else {
            NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
        }
    NavigationSuiteScaffold(
        navigationSuiteType = type,
        containerColor = MaterialTheme.colorScheme.surface,
        navigationItems = {
            val wide = type == NavigationSuiteType.WideNavigationRailExpanded
            for (d in Dest.entries) {
                val selected = dest == d
                val count = d == Dest.MY_APPS && updates > 0
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { go(d) },
                    icon = { Icon(ImageVector.vectorResource(if (selected) d.selectedIcon else d.icon), null) },
                    label = {
                        if (wide && count) {
                            // In the wide rail the badge sat on the label's first letters: the count after the label.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(d.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(Space.sm))
                                Badge { Text("$updates") }
                            }
                        } else {
                            // Bottom bar of a phone with a large font: the label shrinks a little rather than "My ap…".
                            Text(
                                stringResource(d.label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = if (wide) null else TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = LocalTextStyle.current.fontSize),
                            )
                        }
                    },
                    navigationSuiteType = type,
                    badge = if (!wide && count) ({ Badge { Text("$updates") } }) else null,
                    // The page's destination takes the first focus of the wheel and front keys.
                    modifier = (if (dims.car) Modifier.heightIn(min = dims.target) else Modifier).then(if (selected) Modifier.initialFocus(d) else Modifier),
                )
            }
        },
    ) {
        // Clear of Android's buttons (under the page or at its side), a cutout and the keyboard; what the navigation already
        // took is not added twice. The top is left to the app bars, which draw behind the status bar.
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
            val pending by repo.pendingRecovery.collectAsStateWithLifecycle()
            // The banner is then the first thing under the status bar, and the app bar below it adds no room of its own.
            if (pending.isNotEmpty()) Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) { RecoveryBanner(pending) { repo.rebootRecovery() } }
            Box(Modifier.weight(1f).fillMaxWidth().then(if (pending.isNotEmpty()) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
                val d = details
                when {
                    d != null -> AppPage(d, repo, open, onBack = { details = null })
                    sub == Sub.DOWNLOADS ->
                        Page(stringResource(R.string.nav_downloads), onBack = { sub = null }) { DownloadsScreen(repo, show) }
                    sub == Sub.INFO ->
                        Page(stringResource(R.string.info_title), onBack = { sub = null }) { InfoContent() }
                    sub == Sub.INSTALL -> InstallGuidePage(onBack = { sub = null })
                    sub == Sub.COMPILE -> Page(stringResource(R.string.nav_compile), onBack = { sub = null }) { CompileScreen() }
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
                                val phone by PhoneInternet.phone.collectAsStateWithLifecycle()
                                Page(
                                    stringResource(R.string.store_nav_my_apps),
                                    subtitle = status(context, busy, message, repo.lastCheck, offline, phone),
                                    actions = {
                                        StoreIconButton(Symbols.Refresh, stringResource(R.string.check), onClick = { repo.check() }, enabled = !busy)
                                        OverflowMenu(menu)
                                    },
                                ) { MyAppsScreen(repo, open, show, myAppsTab) }
                            }
                            Dest.FILES -> SettingsPage(stringResource(R.string.store_nav_files), menu) { FilesScreen(show) }
                            Dest.SYSTEM -> SettingsPage(stringResource(R.string.store_nav_system), menu) { SystemScreen(repo, onBulk, onInstall = { sub = Sub.INSTALL }, onCompile = { sub = Sub.COMPILE }) }
                            Dest.SETTINGS -> SettingsPage(stringResource(R.string.nav_settings), menu) { SettingsScreen(repo) }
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

/** A settings-like destination (Settings, System, Files), as LibreHU-service's pages: a large title, then the page. */
@Composable
private fun SettingsPage(
    title: String,
    menu: List<MenuEntry>,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        PageTitle(title) { OverflowMenu(menu) }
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
        // The tabs as a Material 3 Expressive connected button group (betas: no tab row).
        StoreTabs(
            tabs.map { stringResource(it) },
            tab,
            Modifier.padding(horizontal = dims.gutter, vertical = Space.sm),
        ) { tab = it }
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
 * System, as LibreHU-service's pages: the LibreHU install guide (UJC201 under its stock Android), then rows to restart
 * (normally or into TWRP) and to install several apps in /system at once, then the row of the compilation page.
 */
@Composable
private fun SystemScreen(
    repo: AppRepository,
    onBulk: () -> Unit,
    onInstall: () -> Unit,
    onCompile: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val install = remember { InstallGuide.applies() }
    // Restarting cuts music, navigation and the camera: never on one tap (car use).
    var confirm by remember { mutableStateOf<Boolean?>(null) }
    confirm?.let { recovery ->
        val label = stringResource(if (recovery) R.string.reboot_recovery else R.string.reboot)
        TouchAlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(label) },
            text = { Text(stringResource(R.string.reboot_confirm_text)) },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    if (recovery) repo.rebootRecovery() else repo.reboot()
                }, shapes = ButtonDefaults.shapes()) { Text(label) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cfg_reboot_later))
                }
            },
        )
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = dims.gutter, end = dims.gutter, top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        if (install) item { InstallCard(onInstall) }
        item {
            val reboot = stringResource(R.string.reboot)
            val recovery = stringResource(R.string.reboot_recovery)
            val bulk = stringResource(R.string.bulk_title)
            RowGroup(
                listOf(
                    { shape -> NavRow(reboot, null, shape, Symbols.PowerSettingsNew, opens = false) { confirm = false } },
                    { shape -> NavRow(recovery, null, shape, Symbols.RestartAlt, opens = false) { confirm = true } },
                    { shape -> NavRow(bulk, null, shape, Symbols.SystemUpdateAlt, onClick = onBulk) },
                ),
            )
        }
        item {
            val title = stringResource(R.string.nav_compile)
            val text = stringResource(R.string.aot_title)
            RowGroup(listOf { shape -> NavRow(title, text, shape, Symbols.Memory, onClick = onCompile) })
        }
    }
}

