package org.librehu.ota.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Changes
import org.librehu.ota.data.Release
import org.librehu.ota.ui.CarColors
import org.librehu.ota.ui.components.Card
import org.librehu.ota.ui.components.ErrorColor
import org.librehu.ota.ui.components.Hint
import org.librehu.ota.ui.components.Pill
import org.librehu.ota.ui.components.SectionTitle
import org.librehu.ota.ui.components.carText
import org.librehu.ota.ui.components.errorText
import org.librehu.ota.ui.components.isoDate
import org.librehu.ota.ui.store.Corner
import org.librehu.ota.ui.store.LocalStoreDims
import org.librehu.ota.ui.store.storeFocus

/**
 * Builds kept on GitHub for the edition's branch (asked on demand: one GitHub request): pick one to update to, go
 * back to, or put in /system.
 */
@Composable
internal fun VersionsCard(
    s: AppState,
    repo: AppRepository,
    root: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember(s.app.packageName) { mutableStateOf<List<Release>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Release?>(null) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.versions), Modifier.weight(1f))
            if (list == null && !loading) {
                Pill(stringResource(R.string.details_load_versions), icon = Icons.Default.History) {
                    loading = true
                    scope.launch {
                        runCatching { repo.versions(s.app.packageName) }
                            .onSuccess { list = it }
                            .onFailure { error = errorText(context, it) }
                        loading = false
                    }
                }
            }
        }
        Hint(stringResource(R.string.versions_hint))
        if (loading) LinearWavyProgressIndicator(Modifier.fillMaxWidth(), color = CarColors.Accent)
        error?.let { Text(it, color = ErrorColor, style = carText(14)) }
        val l = list
        if (l != null && l.isEmpty()) Hint(stringResource(R.string.versions_none))
        for (r in l.orEmpty()) {
            VersionRow(r, s, r == selected) { selected = if (selected == r) null else r }
            if (r == selected) {
                ChangesList(s, repo, r)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (r.versionCode != s.installedCode) {
                        val older = s.installedCode != null && r.versionCode < s.installedCode
                        Pill(stringResource(if (older) R.string.install_older else R.string.install_this), selected = true) {
                            repo.install(s.app.packageName, r)
                        }
                    }
                    if (root) Pill(stringResource(R.string.system_install)) { repo.prepareSystem(s.app.packageName, r) }
                }
            }
        }
    }
}

/** A version of the list: its number, its date and first line; a touch opens or closes its changes and buttons. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VersionRow(
    r: Release,
    s: AppState,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val tags =
        listOfNotNull(
            stringResource(R.string.version_installed).takeIf { r.versionCode == s.installedCode },
            stringResource(R.string.version_latest).takeIf { r.tag == s.release?.tag || r.versionCode == s.release?.versionCode },
        )
    ListItem(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = dims.settingRow).storeFocus(Corner.large),
        supportingContent = {
            Text(
                listOf(isoDate(r.publishedAt), r.summary).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        verticalAlignment = Alignment.CenterVertically,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Text(
            "${r.versionName} (${r.versionCode})" + tags.joinToString("") { " · $it" },
            style = MaterialTheme.typography.bodyLargeEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Commits between the installed version and [r]: the ones it adds, or the ones going back to it removes. */
@Composable
internal fun ChangesList(
    s: AppState,
    repo: AppRepository,
    r: Release,
) {
    val context = LocalContext.current
    var changes by remember(r.tag) { mutableStateOf<Result<Changes?>?>(null) }
    LaunchedEffect(r.tag) { changes = runCatching { repo.changes(s.app.packageName, r) } }
    val c = changes
    when {
        !s.installed || r.versionCode == s.installedCode -> {}
        c == null -> LinearWavyProgressIndicator(Modifier.fillMaxWidth(), color = CarColors.Accent)
        c.isFailure -> Hint(errorText(context, c.exceptionOrNull()))
        c.getOrNull() == null -> Hint(stringResource(R.string.changes_unknown))
        else -> {
            val ch = c.getOrNull()!!
            val lines = ch.added.ifEmpty { ch.removed }
            Text(
                stringResource(if (ch.added.isNotEmpty()) R.string.changes_added else R.string.changes_removed, lines.size),
                color = CarColors.Accent,
                style = carText(14),
                fontWeight = FontWeight.Medium,
            )
            Column(Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (line in lines.take(40)) Text("• $line", color = CarColors.Text, style = carText(14))
                if (lines.size > 40) Hint("…")
            }
        }
    }
}
