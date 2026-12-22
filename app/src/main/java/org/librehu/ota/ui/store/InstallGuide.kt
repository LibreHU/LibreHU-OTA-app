@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.librehu.ota.R
import org.librehu.ota.data.Configs
import org.librehu.ota.data.FlashZip
import org.librehu.ota.data.Zips
import org.librehu.ota.install.Root
import java.io.File
import org.librehu.ota.ui.TouchAlertDialog

/*
 * "Install LibreHU": a guide in steps, under the stock Android of the Jancar UJC201, after the site (tutorials 5 to 7,
 * lineageos.html). Nothing here can write vbmeta or flash the whole unit: TWRP is written by root through Zips (image
 * checked, the old recovery saved), the kernel is handed to TWRP through Zips, the rest shows the PC commands of the
 * site. The unit is read (root, read only) to tick the steps already done.
 */

/** Facts read from the unit for the guide (blocking: background thread). */
internal data class UnitFacts(
    val device: String,
    val supported: Boolean,
    /** eMMC size in marketing gigabytes (64, 128...), null when unreadable. */
    val emmcGb: Int?,
    val root: Boolean,
    /** Running kernel (`os.version`). */
    val kernel: String,
    /** Flags of the vbmeta header (byte 123: 1 = dm-verity off, 2 = verification off); null without root. */
    val vbmetaFlags: Int?,
    /** True when recovery holds the TWRP image of the index; null without root or index. */
    val twrpCurrent: Boolean?,
)

internal object InstallGuide {
    /** `ro.product.device` of the Jancar UJC201 (AC8257). */
    const val DEVICE = "ac8257_demo"
    private const val STOCK_KERNEL = "4.9.117"
    private const val TWRP_ID = "twrp-ujc201"
    private const val PREFS = "install_guide"
    const val SITE = "https://librehu.github.io/"
    const val STEPS = 5

    private fun prop(name: String): String =
        try {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as? String ?: ""
        } catch (_: Exception) {
            ""
        }

    /** LineageOS already is LibreHU: the guide is for the stock Android only. */
    private fun lineage(): Boolean = prop("ro.lineage.version").isNotEmpty() || prop("ro.lineage.build.version").isNotEmpty()

    /** The card shows on the UJC201 under its stock Android. */
    fun applies(): Boolean = Build.DEVICE == DEVICE && !lineage()

    fun kernelIsLibreHu(kernel: String): Boolean = kernel.isNotEmpty() && !kernel.startsWith(STOCK_KERNEL)

    fun twrp(zips: List<FlashZip>): FlashZip? = zips.firstOrNull { it.id == TWRP_ID }

    /** The stable LibreHU kernel zip of the index (tutorial 7). */
    fun kernelZip(zips: List<FlashZip>): FlashZip? = zips.filter { it.id.startsWith("kernel-stable-") && !it.hidden }.maxByOrNull { it.id }

    private fun emmcGb(): Int? {
        val sectors = runCatching { File("/sys/block/mmcblk0/size").readText().trim().toLong() }.getOrNull() ?: return null
        val gb = sectors * 512 / 1_000_000_000.0
        return listOf(8, 16, 32, 64, 128, 256, 512).firstOrNull { gb <= it }
    }

    /** Reads the unit. Root commands only read (head, dd to stdout, sha256sum): nothing is written here. */
    fun read(twrp: FlashZip?): UnitFacts {
        val root = Root.isAvailable()
        var flags: Int? = null
        var current: Boolean? = null
        if (root) {
            val v =
                Root.run(
                    "p=/dev/block/platform/bootdevice/by-name/vbmeta; [ \"\$(head -c 4 \$p)\" = AVB0 ] || exit 3; " +
                        "dd if=\$p bs=1 skip=123 count=1 2>/dev/null | od -An -tu1",
                    timeoutS = 20,
                )
            flags = v?.takeIf { it.exit == 0 }?.output?.trim()?.toIntOrNull()
            if (twrp != null && twrp.imageSize > 0 && twrp.imageSha256.isNotBlank()) {
                val r =
                    Root.run(
                        "head -c ${twrp.imageSize} /dev/block/platform/bootdevice/by-name/recovery | sha256sum | cut -d' ' -f1",
                        timeoutS = 60,
                    )
                current = r?.takeIf { it.exit == 0 }?.output?.trim()?.equals(twrp.imageSha256, ignoreCase = true)
            }
        }
        return UnitFacts(
            device = Build.DEVICE,
            supported = Build.DEVICE == DEVICE,
            emmcGb = emmcGb(),
            root = root,
            kernel = System.getProperty("os.version").orEmpty(),
            vbmetaFlags = flags,
            twrpCurrent = current,
        )
    }

    fun backupDone(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("backup", false)

    fun setBackupDone(
        context: Context,
        done: Boolean,
    ) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("backup", done).apply()

    /** vbmeta flags each path needs: dm-verity off for the kernel, both flags for LineageOS (lineageos.html#vbmeta). */
    fun vbmetaNeed(lineage: Boolean): Int = if (lineage) 3 else 1

    /** Done state of the 5 steps. */
    fun done(
        f: UnitFacts?,
        backup: Boolean,
        lineage: Boolean,
    ): List<Boolean> {
        val need = vbmetaNeed(lineage)
        return listOf(
            f?.supported == true,
            backup,
            f?.twrpCurrent == true,
            f?.vbmetaFlags?.let { it and need == need } == true,
            !lineage && f != null && kernelIsLibreHu(f.kernel),
        )
    }

    fun open(
        context: Context,
        url: String,
    ): Boolean =
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}

/**
 * Card of the System page that opens the guide: an expressive shape around the symbol (Material shape library, a
 * decorative use), the title, what it does and the step reached.
 */
@Composable
fun InstallCard(onOpen: () -> Unit) {
    val dims = LocalStoreDims.current
    Card(
        onClick = onOpen,
        shape = Corner.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().heightIn(min = dims.target).storeFocus(Corner.extraLarge),
    ) {
        Row(Modifier.padding(Space.xl), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.size(if (dims.car) 72.dp else 56.dp),
            ) { Box(contentAlignment = Alignment.Center) { Icon(Symbols.SystemUpdateAlt, null, Modifier.size(if (dims.car) 36.dp else 28.dp)) } }
            Column(Modifier.weight(1f).padding(horizontal = Space.lg)) {
                Text(stringResource(R.string.install_title), style = MaterialTheme.typography.titleLargeEmphasized)
                Text(stringResource(R.string.install_card_text), style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = onOpen, shapes = ButtonDefaults.shapesFor(dims.button), contentPadding = ButtonDefaults.contentPaddingFor(dims.button), modifier = Modifier.heightIn(min = dims.button)) {
                Text(stringResource(R.string.install_start), style = ButtonDefaults.textStyleFor(dims.button))
            }
        }
    }
}

/** The guide: the path (kernel or LineageOS), the 5 steps, and the chosen step's card (side by side when wide). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstallGuidePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val scope = rememberCoroutineScope()
    var lineage by rememberSaveable { mutableStateOf(false) }
    var backup by remember { mutableStateOf(InstallGuide.backupDone(context)) }
    var zips by remember { mutableStateOf<List<FlashZip>>(emptyList()) }
    var zipError by remember { mutableStateOf<String?>(null) }
    var facts by remember { mutableStateOf<UnitFacts?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        withContext(Dispatchers.IO) {
            Zips.load(context).onSuccess {
                zips = it.zips
                zipError = null
            }.onFailure { zipError = it.message ?: it.javaClass.simpleName }
            facts = InstallGuide.read(InstallGuide.twrp(zips))
        }
    }
    val done = InstallGuide.done(facts, backup, lineage)
    val current = done.indexOfFirst { !it }.let { if (it < 0) InstallGuide.STEPS - 1 else it }
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val selected = chosen ?: current
    val titles =
        listOf(
            stringResource(R.string.install_s1),
            stringResource(R.string.install_s2),
            "TWRP",
            "vbmeta (PC)",
            if (lineage) "LineageOS" else stringResource(R.string.install_s5_kernel),
        )
    val summaries = summaries(facts, backup, lineage, zips)
    val detail: @Composable (Int) -> Unit = { i ->
        StepCard(i, titles[i], facts, lineage, zips, zipError, backup, onBackup = {
            backup = it
            InstallGuide.setBackupDone(context, it)
        }, onChanged = { scope.launch { reload++ } })
    }

    Column(Modifier.fillMaxSize()) {
        StoreTopBar(stringResource(R.string.install_title), stringResource(R.string.install_progress, current + 1, InstallGuide.STEPS), onBack)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 840.dp
            val steps: @Composable ColumnScope.() -> Unit = {
                PathChoice(lineage) {
                    lineage = it
                    chosen = null
                }
                Spacer(Modifier.size(Space.md))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    titles.forEachIndexed { i, t ->
                        StepRow(i, t, summaries[i], done[i], i == current, i == selected) { chosen = i }
                        if (!wide && i == selected) {
                            Box(Modifier.padding(vertical = Space.sm)) { detail(i) }
                        }
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = dims.gutter), horizontalArrangement = Arrangement.spacedBy(Space.xxl)) {
                    Column(Modifier.weight(0.45f).verticalScroll(rememberScrollState()).padding(bottom = Space.xxl), content = steps)
                    Column(Modifier.weight(0.55f).verticalScroll(rememberScrollState()).padding(bottom = Space.xxl)) { detail(selected) }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = dims.gutter).padding(bottom = Space.xxl), content = steps)
            }
        }
    }
}

/** One line under each step: what the unit says, or what the step does. */
@Composable
private fun summaries(
    f: UnitFacts?,
    backup: Boolean,
    lineage: Boolean,
    zips: List<FlashZip>,
): List<String> {
    val context = LocalContext.current
    val unknown = stringResource(R.string.install_unknown)
    val s1 =
        when {
            f == null -> "…"
            !f.supported -> stringResource(R.string.install_s1_bad, f.device)
            else ->
                listOfNotNull(
                    "Jancar UJC201",
                    f.emmcGb?.let { Formatter.formatShortFileSize(context, it * 1_000_000_000L) },
                    stringResource(if (f.root) R.string.install_root_yes else R.string.install_root_no),
                ).joinToString(" · ")
        }
    val s2 = if (backup) stringResource(R.string.install_s2_done) else stringResource(R.string.install_s2_short)
    val s3 =
        when (f?.twrpCurrent) {
            true -> stringResource(R.string.install_s3_ok)
            false -> stringResource(R.string.install_s3_todo)
            null -> InstallGuide.twrp(zips)?.let { "${it.name} ${it.version}".trim() } ?: unknown
        }
    val need = InstallGuide.vbmetaNeed(lineage)
    val s4 =
        when (val v = f?.vbmetaFlags) {
            null -> unknown
            else -> stringResource(if (v and need == need) R.string.install_s4_ok else R.string.install_s4_todo, v)
        }
    val s5 =
        when {
            lineage -> stringResource(R.string.install_s5_lineage_short)
            f != null && InstallGuide.kernelIsLibreHu(f.kernel) -> stringResource(R.string.install_s5_kernel_ok, f.kernel)
            else -> InstallGuide.kernelZip(zips)?.id ?: stringResource(R.string.install_s5_kernel)
        }
    return listOf(s1, s2, s3, s4, s5)
}

/** Kernel + apps (keeps the stock Android) or LineageOS, as a connected button group. */
@Composable
private fun PathChoice(
    lineage: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val dims = LocalStoreDims.current
    val labels = listOf(stringResource(R.string.install_path_kernel), "LineageOS")
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        labels.forEachIndexed { i, label ->
            val checked = (i == 1) == lineage
            ToggleButton(
                checked = checked,
                onCheckedChange = { onChange(i == 1) },
                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                colors = choiceColors(),
                modifier = Modifier.weight(1f).heightIn(min = dims.target).semantics { role = Role.RadioButton },
            ) {
                if (checked) {
                    Icon(Symbols.Check, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                }
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

/** A step of the list: its marker (tick when done, filled number for the current one), title and one line. */
@Composable
private fun StepRow(
    i: Int,
    title: String,
    summary: String,
    done: Boolean,
    current: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = Corner.large,
        color = if (selected) scheme.surfaceContainerHigh else Color.Transparent,
        modifier = Modifier.fillMaxWidth().heightIn(min = dims.target).storeFocus(Corner.large),
    ) {
        Row(Modifier.padding(horizontal = Space.md, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            val size = if (dims.car) 48.dp else 40.dp
            val doneLabel = stringResource(R.string.install_done)
            Surface(
                shape = Corner.full,
                color =
                    when {
                        done -> scheme.secondaryContainer
                        current -> scheme.primary
                        else -> Color.Transparent
                    },
                contentColor =
                    when {
                        done -> scheme.onSecondaryContainer
                        current -> scheme.onPrimary
                        else -> scheme.onSurfaceVariant
                    },
                border = if (!done && !current) androidx.compose.foundation.BorderStroke(2.dp, scheme.outline) else null,
                modifier = Modifier.size(size),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (done) {
                        Icon(Symbols.Check, doneLabel)
                    } else {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMediumEmphasized)
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = Space.lg)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** What a step asks, its state, its actions and, for the PC way, the commands of the site. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepCard(
    i: Int,
    title: String,
    f: UnitFacts?,
    lineage: Boolean,
    zips: List<FlashZip>,
    zipError: String?,
    backup: Boolean,
    onBackup: (Boolean) -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    val dims = LocalStoreDims.current
    val scope = rememberCoroutineScope()
    var pc by rememberSaveable(i, lineage) { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var result by remember(i) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var confirm by remember { mutableStateOf<FlashZip?>(null) }
    var askReboot by remember { mutableStateOf(false) }
    var noBrowser by remember { mutableStateOf<String?>(null) }
    val twrp = InstallGuide.twrp(zips)
    val kernel = InstallGuide.kernelZip(zips)
    val root = f?.root == true
    val link: (String) -> Unit = { url -> if (!InstallGuide.open(context, url)) noBrowser = url }

    Card(
        shape = Corner.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(
                stringResource(R.string.install_step, i + 1, title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.semantics { heading() },
            )
            if (i >= 2) PowerWarning()
            when (i) {
                0 -> {
                    if (f != null && !f.supported) {
                        Text(stringResource(R.string.install_s1_bad, f.device), style = MaterialTheme.typography.bodyLarge)
                        Actions { Outlined(stringResource(R.string.install_open_guide), Symbols.OpenInNew) { link(InstallGuide.SITE + "tutorials.html") } }
                    } else {
                        LongText(stringResource(R.string.install_s1_text), MaterialTheme.typography.bodyLarge, LocalContentColor.current)
                        if (f != null && !f.root) Text(stringResource(R.string.install_s1_noroot), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                1 -> {
                    Text(stringResource(R.string.install_s2_text), style = MaterialTheme.typography.bodyLarge) // app-check: E22 ok, never Format All: read whole
                    // A Material 3 Expressive list item that toggles (the whole row), its checkbox at the start.
                    ListItem(
                        checked = backup,
                        onCheckedChange = onBackup,
                        modifier = Modifier.fillMaxWidth().heightIn(min = dims.target).storeFocus(Corner.large).semantics { role = Role.Checkbox },
                        leadingContent = { Checkbox(checked = backup, onCheckedChange = null) },
                        verticalAlignment = Alignment.CenterVertically,
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent, selectedContainerColor = Color.Transparent),
                    ) {
                        Text(stringResource(R.string.install_s2_done), style = MaterialTheme.typography.bodyLarge)
                    }
                    Actions { Outlined(stringResource(R.string.install_open_guide), Symbols.OpenInNew) { link(InstallGuide.SITE + "tutorials.html#t-backup") } }
                }
                2 -> {
                    LongText(stringResource(R.string.install_s3_text, twrp?.let { "${it.name} ${it.version}".trim() } ?: "twrp_ujc201.img"), MaterialTheme.typography.bodyLarge, LocalContentColor.current)
                    State(f?.twrpCurrent, stringResource(R.string.install_s3_ok), stringResource(R.string.install_s3_todo))
                    Actions {
                        if (twrp != null && root) Filled(stringResource(R.string.install_s3_action), Symbols.Download, !running) { confirm = twrp }
                        Outlined(stringResource(R.string.install_pc), null) { pc = !pc }
                    }
                    if (pc || !root) Commands("adb reboot bootloader\nfastboot flash recovery twrp_ujc201.img\nfastboot oem reboot-recovery")
                }
                3 -> {
                    Text(stringResource(R.string.install_s4_text), style = MaterialTheme.typography.bodyLarge) // app-check: E22 ok, vbmeta: read whole
                    val need = InstallGuide.vbmetaNeed(lineage)
                    val v = f?.vbmetaFlags
                    State(
                        v?.let { it and need == need },
                        stringResource(R.string.install_s4_ok, v ?: 0),
                        if (v == null) stringResource(R.string.install_unknown) else stringResource(R.string.install_s4_todo, v),
                    )
                    val flash = if (lineage) "fastboot --disable-verity --disable-verification flash vbmeta vbmeta.img" else "fastboot --disable-verity flash vbmeta vbmeta.img"
                    Commands("adb pull /dev/block/platform/bootdevice/by-name/vbmeta vbmeta.img\nadb reboot bootloader\n$flash\nfastboot reboot")
                    Actions { Outlined(stringResource(R.string.install_open_guide), Symbols.OpenInNew) { link(InstallGuide.SITE + "lineageos.html#vbmeta") } }
                }
                else -> {
                    if (lineage) {
                        Text(stringResource(R.string.install_s5_lineage_text), style = MaterialTheme.typography.bodyLarge) // app-check: E22 ok, never format /vendor: read whole
                        Actions {
                            Filled(stringResource(R.string.install_open_guide), Symbols.OpenInNew, true) { link(InstallGuide.SITE + "lineageos.html#install") }
                            if (root) Outlined(stringResource(R.string.reboot_recovery), Symbols.RestartAlt) { scope.launch(Dispatchers.IO) { Configs.rebootRecovery() } }
                        }
                    } else {
                        LongText(stringResource(R.string.install_s5_kernel_text, kernel?.id ?: "kernel-stable"), MaterialTheme.typography.bodyLarge, LocalContentColor.current)
                        State(
                            f?.let { InstallGuide.kernelIsLibreHu(it.kernel) },
                            stringResource(R.string.install_s5_kernel_ok, f?.kernel.orEmpty()),
                            stringResource(R.string.install_s5_kernel_todo, f?.kernel.orEmpty()),
                        )
                        Actions {
                            if (kernel != null && root) Filled(stringResource(R.string.install_s5_kernel_action), Symbols.Download, !running) { confirm = kernel }
                            Outlined(stringResource(R.string.install_open_guide), Symbols.OpenInNew) { link(InstallGuide.SITE + "tutorials.html#t-kernel") }
                        }
                    }
                }
            }
            if (zipError != null && i in listOf(2, 4)) Text(stringResource(R.string.zips_error, zipError), color = MaterialTheme.colorScheme.error)
            if (running) LoadingIndicator(Modifier.size(dims.target))
            result?.let { (text, ok) ->
                Text(
                    text,
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            noBrowser?.let { SelectionContainer { Text(it, style = MaterialTheme.typography.bodyMedium) } }
        }
    }

    confirm?.let { z ->
        val image = z.partition.isNotEmpty() && z.imageUrl.isNotEmpty()
        TouchAlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(z.name) },
            text = {
                Text(
                    (if (image) stringResource(R.string.zips_confirm_image, z.partition) else stringResource(R.string.zips_confirm_flash)) +
                        if (z.warning.isNotEmpty()) "\n\n" + z.warning else "",
                )
            },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    confirm = null
                    running = true
                    result = null
                    scope.launch {
                        val o = withContext(Dispatchers.IO) { if (image) Zips.writeImage(context, z) else Zips.flash(context, z) }
                        running = false
                        result =
                            when (o) {
                                is Configs.Outcome.Done -> context.getString(if (image) R.string.zips_image_done else R.string.cfg_zip_ready, o.detail) to true
                                is Configs.Outcome.Failed -> context.getString(R.string.cfg_failed, o.reason) to false
                            }
                        if (o is Configs.Outcome.Done && !image) askReboot = true
                        onChanged()
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { confirm = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    if (askReboot) {
        TouchAlertDialog(
            onDismissRequest = { askReboot = false },
            title = { Text(stringResource(R.string.cfg_reboot_title)) },
            text = { Text(stringResource(R.string.cfg_reboot_text)) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    askReboot = false
                    scope.launch(Dispatchers.IO) { Configs.rebootRecovery() }
                }) { Text(stringResource(R.string.cfg_reboot_now)) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { askReboot = false }) { Text(stringResource(R.string.cfg_reboot_later)) } },
        )
    }
}

/** Stable supply: a power cut while writing can leave the unit unbootable (error container: a risk, not a state). */
@Composable
private fun PowerWarning() {
    Surface(shape = Corner.large, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
        Row(Modifier.fillMaxWidth().padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Icon(Symbols.Warning, null)
            Text(stringResource(R.string.install_power), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Space.md))
        }
    }
}

/** Done or to do, said with an icon and words (never by colour alone); unknown when [ok] is null. */
@Composable
private fun State(
    ok: Boolean?,
    yes: String,
    no: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(
            if (ok == true) Symbols.Check else Symbols.Info,
            null,
            tint = if (ok == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (ok == true) yes else if (ok == null) stringResource(R.string.install_unknown) else no,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = Space.sm),
        )
    }
}

/** The PC commands of the site, selectable, in a monospace block. */
@Composable
private fun Commands(text: String) {
    Surface(shape = Corner.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        SelectionContainer {
            Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Space.lg))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) { content() }
}

@Composable
private fun Filled(
    label: String,
    icon: ImageVector?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    Button(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapesFor(dims.button), contentPadding = ButtonDefaults.contentPaddingFor(dims.button), modifier = Modifier.heightIn(min = dims.button)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(dims.button)))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(label, style = ButtonDefaults.textStyleFor(dims.button))
    }
}

@Composable
private fun Outlined(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
) {
    val dims = LocalStoreDims.current
    OutlinedButton(onClick = onClick, shapes = ButtonDefaults.shapesFor(dims.button), contentPadding = ButtonDefaults.contentPaddingFor(dims.button), modifier = Modifier.heightIn(min = dims.button)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(dims.button)))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(label, style = ButtonDefaults.textStyleFor(dims.button))
    }
}
