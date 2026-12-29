@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.details

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Task
import org.librehu.ota.install.Root
import org.librehu.ota.install.SystemInstall
import org.librehu.ota.ui.CarColors
import org.librehu.ota.ui.TouchAlertDialog
import org.librehu.ota.ui.components.ErrorColor
import org.librehu.ota.ui.components.Hint
import org.librehu.ota.ui.components.Pill
import org.librehu.ota.ui.components.WarningColor
import org.librehu.ota.ui.components.carText
import org.librehu.ota.ui.store.Corner
import org.librehu.ota.ui.store.LongText
import org.librehu.ota.ui.store.storeFocus

/** The choice an install of [s] waits for, whatever page is shown. */
@Composable
fun ChoiceDialogs(
    s: AppState,
    repo: AppRepository,
) {
    when (val t = s.task) {
        is Task.Incompatible -> IncompatibleDialog(s, repo)
        is Task.Downgrade -> DowngradeDialog(s, repo)
        is Task.SystemChoice -> SystemDialog(s, t, repo)
        else -> {}
    }
}

/** Signed with another key than the installed one: uninstall first (data lost), or replace the /system copy. */
@Composable
private fun IncompatibleDialog(
    s: AppState,
    repo: AppRepository,
) {
    val pkg = s.app.packageName
    TouchAlertDialog(
        onDismissRequest = { repo.dismiss(pkg) },
        title = { Text(stringResource(R.string.incompatible_title, s.app.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.incompatible_text)) // app-check: E22 ok, what is lost: read whole
                if (s.systemApp) Text(stringResource(R.string.incompatible_system)) // app-check: E22 ok, a restart: read whole
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.reinstall(pkg) }) { Text(stringResource(R.string.uninstall_install)) }
                if (s.systemApp) TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.replaceSystem(pkg) }) { Text(stringResource(R.string.replace_system)) }
            }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.dismiss(pkg) }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** Older build than the installed one: Android needs it uninstalled first, or (root) the data kept. */
@Composable
private fun DowngradeDialog(
    s: AppState,
    repo: AppRepository,
) {
    val pkg = s.app.packageName
    var root by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { root = withContext(Dispatchers.IO) { Root.isAvailable() } }
    TouchAlertDialog(
        onDismissRequest = { repo.dismiss(pkg) },
        title = { Text(stringResource(R.string.downgrade_title, s.app.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.downgrade_text)) // app-check: E22 ok, what is lost: read whole
                if (root) Text(stringResource(R.string.downgrade_keep_text)) // app-check: E22 ok, a risk: read whole
                if (s.systemApp) LongText(stringResource(R.string.downgrade_system), LocalTextStyle.current, LocalContentColor.current)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.reinstall(pkg) }) { Text(stringResource(R.string.uninstall_install)) }
                if (root) TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.reinstall(pkg, keepData = true) }) { Text(stringResource(R.string.downgrade_keep)) }
            }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.dismiss(pkg) }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/**
 * /system/priv-app (privileged permissions, allow-listed) or /system/app, the fitting one preselected; as a root module
 * (the partition stays untouched) or written in /system.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemDialog(
    s: AppState,
    t: Task.SystemChoice,
    repo: AppRepository,
) {
    val pkg = s.app.packageName
    val plan = t.plan
    var privApp by remember(t.apk) { mutableStateOf(plan.recommendPrivApp) }
    val best = stringResource(R.string.recommended)
    TouchAlertDialog(
        onDismissRequest = { repo.dismiss(pkg) },
        title = { Text(stringResource(R.string.system_title, s.app.name)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.persistent) Text(stringResource(R.string.system_persistent), color = WarningColor) // app-check: E22 ok, why Android refuses: read whole
                plan.readOnly?.let {
                    Text(
                        if (it == SystemInstall.WRITE_PROTECTED) {
                            stringResource(R.string.system_write_protected)
                        } else {
                            stringResource(R.string.system_read_only, it)
                        },
                        color = ErrorColor,
                    )
                }
                LongText(stringResource(R.string.system_text), LocalTextStyle.current, LocalContentColor.current)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (p in listOf(true, false)) {
                        val label = stringResource(if (p) R.string.system_priv_app else R.string.system_app)
                        Pill(label + if (p == plan.recommendPrivApp) " · $best" else "", selected = privApp == p) { privApp = p }
                    }
                }
                plan.current?.let { Hint(stringResource(R.string.system_current, it)) }
                if (plan.privileged.isEmpty()) {
                    Text(stringResource(R.string.system_no_privileged))
                } else {
                    Text(stringResource(R.string.system_privileged, plan.privileged.size)) // app-check: E22 ok, the title of a list: read whole
                    Hint(plan.privileged.joinToString("\n") { "• " + it.substringAfterLast('.') })
                }
                if (plan.otherSignature) Text(stringResource(R.string.system_other_signature), color = ErrorColor) // app-check: E22 ok, what is lost: read whole
                if (plan.manager != null) Hint(stringResource(R.string.system_module_text, plan.manager.label)) else Hint(stringResource(R.string.system_no_module))
                if (plan.needsMetamodule) LongText(stringResource(R.string.system_metamodule), carText(13), WarningColor)
                Hint(stringResource(R.string.system_warning))
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                plan.manager?.let { m ->
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.installSystem(pkg, privApp, module = true) }) {
                        Text(stringResource(R.string.system_as_module, m.label) + " · $best")
                    }
                }
                TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.installSystemRecovery(pkg, privApp) }) {
                    Text(stringResource(R.string.system_twrp) + if (plan.manager == null) " · $best" else "")
                }
                if (plan.readOnly == null) {
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.installSystem(pkg, privApp, module = false) }) { Text(stringResource(R.string.system_write)) }
                }
            }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { repo.dismiss(pkg) }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** Log lines of the app, newest at the bottom; refresh and export to a file. */
@Composable
fun LogsDialog(
    s: AppState,
    repo: AppRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<String>?>(null) }
    var denied by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        lines = null
        val text = repo.logs(s.app.packageName)
        denied = text == null
        lines = text?.lines()?.filter { it.isNotEmpty() }.orEmpty()
    }
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            val text = lines?.joinToString("\n") ?: return@rememberLauncherForActivityResult
            if (uri != null) {
                scope.launch(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } } }
            }
        }
    val state = rememberLazyListState()
    LaunchedEffect(lines) { lines?.let { if (it.isNotEmpty()) state.scrollToItem(it.lastIndex) } }
    TouchAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.95f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.logs_title, s.app.name)) },
        text = {
            val l = lines
            when {
                l == null -> LinearWavyProgressIndicator(Modifier.fillMaxWidth(), color = CarColors.Accent)
                denied -> Text(stringResource(R.string.logs_denied)) // app-check: E22 ok, the only text of its window: read whole
                l.isEmpty() -> Text(stringResource(R.string.logs_empty)) // app-check: E22 ok, the only text of its window: read whole
                else ->
                    SelectionContainer {
                        LazyColumn(Modifier.heightIn(max = 400.dp), state = state) {
                            items(l) { line -> Text(line, color = logColor(line), style = carText(11), fontFamily = FontFamily.Monospace) }
                        }
                    }
            }
        },
        confirmButton = {
            Row {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = { round++ }) { Text(stringResource(R.string.refresh)) }
                if (!lines.isNullOrEmpty()) {
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = { export.launch("${s.app.packageName}-${System.currentTimeMillis() / 1000}.log") }) {
                        Text(stringResource(R.string.export))
                    }
                }
            }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Error and fatal lines red, warnings amber (the priority letter of `threadtime`). */
@Composable
private fun logColor(line: String): Color =
    when (line.split(' ').filter { it.isNotEmpty() }.getOrNull(5)) {
        "E", "F" -> ErrorColor
        "W" -> WarningColor
        "D", "V" -> CarColors.TextDim
        else -> CarColors.Text
    }

/**
 * Several apps into /system by TWRP: each ticked app gets its current release (update, reinstall of the same version,
 * or first install), all flashed in one reboot into the recovery. Preselected: the system apps with an update.
 */
@Composable
fun BulkSystemDialog(
    repo: AppRepository,
    onDismiss: () -> Unit,
) {
    val apps by repo.apps.collectAsStateWithLifecycle()
    val self = LocalContext.current.packageName
    // LibreHU Apps too (last): the zips only run in TWRP, after this process is gone
    val candidates = apps.filter { it.release != null }.sortedBy { it.app.packageName == self }
    var picked by remember {
        mutableStateOf(candidates.filter { it.systemCode != null && it.updateAvailable }.map { it.app.packageName }.toSet())
    }
    TouchAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.9f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.bulk_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint(stringResource(R.string.bulk_text))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.bulk_select_system)) {
                        picked = candidates.filter { it.systemCode != null }.map { it.app.packageName }.toSet()
                    }
                    Pill(stringResource(R.string.bulk_select_updates)) {
                        picked = candidates.filter { it.updateAvailable }.map { it.app.packageName }.toSet()
                    }
                    Pill(stringResource(R.string.bulk_select_none)) { picked = emptySet() }
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(candidates, key = { it.app.packageName }) { s ->
                        val pkg = s.app.packageName
                        val r = s.release!!
                        val what =
                            when {
                                s.installedCode == null -> stringResource(R.string.bulk_install, r.versionName)
                                r.versionCode > s.installedCode -> stringResource(R.string.bulk_update, s.installedName ?: "?", r.versionName)
                                else -> stringResource(R.string.bulk_reinstall, r.versionName)
                            }
                        val on = pkg in picked
                        // A Material list item with a check box: the whole row is one switchable control.
                        ListItem(
                            checked = on,
                            onCheckedChange = { picked = if (it) picked + pkg else picked - pkg },
                            leadingContent = { Checkbox(checked = on, onCheckedChange = null) },
                            supportingContent = { Text(what + if (s.systemCode != null) " · /system" else "", style = carText(13)) },
                            shapes = ListItemDefaults.shapes(),
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.fillMaxWidth().storeFocus(Corner.medium),
                        ) { Text(s.app.name, style = carText(16)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), enabled = picked.isNotEmpty(), onClick = {
                repo.flashSystemBulk(candidates.map { it.app.packageName }.filter { it in picked })
                onDismiss()
            }) { Text(stringResource(R.string.bulk_go, picked.size)) }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/**
 * Uninstall of [s]: from /data (the app and its data, or the update of a system app), from /system (root, after a
 * reboot) or both; only the places where it is are offered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UninstallDialog(
    s: AppState,
    repo: AppRepository,
    root: Boolean,
    onDismiss: () -> Unit,
) {
    val inData = s.dataCode != null
    val inSystem = s.systemCode != null && root
    var data by remember { mutableStateOf(inData) }
    var system by remember { mutableStateOf(!inData && inSystem) }
    TouchAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.uninstall_title, s.app.name)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (inData) {
                        Pill(stringResource(R.string.uninstall_data), selected = data && !system) {
                            data = true
                            system = false
                        }
                    }
                    if (inSystem) {
                        Pill(stringResource(R.string.uninstall_system), selected = system && !data) {
                            data = false
                            system = true
                        }
                    }
                    if (inData && inSystem) {
                        Pill(stringResource(R.string.uninstall_both), selected = data && system) {
                            data = true
                            system = true
                        }
                    }
                }
                if (data) {
                    Text(stringResource(if (s.systemCode != null && !system) R.string.uninstall_data_update else R.string.uninstall_data_text))
                }
                if (system) {
                    Text(stringResource(R.string.uninstall_system_text)) // app-check: E22 ok, what is removed: read whole
                    Text(stringResource(R.string.uninstall_system_warning), color = WarningColor, style = carText(13))
                }
                if (s.systemCode != null && !root) Hint(stringResource(R.string.uninstall_system_root))
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), enabled = data || system, onClick = {
                repo.uninstall(s.app.packageName, data, system)
                onDismiss()
            }) { Text(stringResource(R.string.uninstall), color = ErrorColor) }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
