@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.components

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import org.librehu.ota.R
import org.librehu.ota.data.AppState
import org.librehu.ota.data.RateLimitException
import org.librehu.ota.ui.CarColors
import org.librehu.ota.ui.FactoryListTitle
import org.librehu.ota.ui.KIT_TARGET
import org.librehu.ota.ui.KitLight
import org.librehu.ota.ui.RetroLook
import org.librehu.ota.ui.StyledPill
import org.librehu.ota.ui.StyledSwitchRow
import org.librehu.ota.ui.carPanel
import org.librehu.ota.ui.carStyled
import org.librehu.ota.ui.kitFocus
import org.librehu.ota.ui.kitSelected
import org.librehu.ota.ui.store.Group
import org.librehu.ota.ui.store.LocalInStore
import org.librehu.ota.ui.store.LocalStoreDims
import org.librehu.ota.ui.store.Space
import org.librehu.ota.ui.store.StoreAppIcon
import org.librehu.ota.ui.store.Symbols
import org.librehu.ota.ui.store.storeFocus
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/**
 * Text style for a size given in sp by the pages shared with the car styles. In the store (Material 3 Expressive) the
 * size picks a role of the type scale, so the head unit gets its car scale (nothing under 20 sp) and a phone
 * Material's; in the launcher's car styles the size stays as it is.
 */
@Composable
fun carText(sp: Int): TextStyle {
    if (!LocalInStore.current) return LocalTextStyle.current.merge(TextStyle(fontSize = sp.sp))
    val t = MaterialTheme.typography
    val role =
        when {
            sp <= 12 -> t.bodySmall
            sp <= 14 -> t.bodyMedium
            sp <= 16 -> t.bodyLarge
            sp <= 18 -> t.titleMedium
            sp <= 22 -> t.titleLarge
            sp <= 26 -> t.headlineSmall
            else -> t.headlineMedium
        }
    // The weight stays the caller's (fontWeight of the Text), as with a plain size.
    return role.copy(fontWeight = FontWeight.Normal)
}

/**
 * Size of an icon button in the store: the Material 3 Expressive medium icon button (56 dp) on the head unit, the
 * default (40 dp) else; its touch area is the store's target (LocalMinimumInteractiveComponentSize).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Modifier.storeTarget(): Modifier = if (LocalInStore.current && LocalStoreDims.current.car) size(IconButtonDefaults.mediumContainerSize()) else this

/**
 * Red of errors and amber of warnings. Car styles: the light shades of their dark screens. Store: the scheme's error
 * colour, and an amber that stays readable on a light theme (#B45309, 5:1 on white; headunit-car-ux).
 */
val ErrorColor: Color
    @Composable get() = if (LocalInStore.current) MaterialTheme.colorScheme.error else Color(0xFFF28B82)
val WarningColor: Color
    @Composable get() = if (LocalInStore.current && !CarColors.palette.dark) Color(0xFFB45309) else Color(0xFFFDD663)

/** [AppIcon] of an app of the list: its store icon in the store (also when not installed), Android's otherwise. */
@Composable
fun AppIcon(
    s: AppState,
    size: Dp = 56.dp,
) {
    if (LocalInStore.current) StoreAppIcon(s, size) else AppIcon(s.app.packageName, s.installed, size)
}

/**
 * Rounded block, Android Auto style. [onClick] makes the whole card a touch target. [title] heads the card: inside it
 * in the car styles (as before), above it in the store.
 *
 * Store (as LibreHU-service, the grouped lists of Android 16 Settings): with a [title], the header then a block whose
 * every direct child is a row (rounded outside, nearly square between rows, 2 dp apart, 88 dp in the car); without, one
 * row of its own. Put the parts of one setting in a [Setting] to keep them on one row.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalInStore.current) {
        if (title != null) {
            Column(modifier.fillMaxWidth()) {
                SectionTitle(title, Modifier.padding(top = Space.sm, bottom = Space.sm).semantics { heading() })
                val scope = this
                StoreGroup { scope.content() }
            }
        } else {
            StoreBlock(modifier, onClick, content)
        }
        return
    }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .carPanel(24.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != null) SectionTitle(title)
        content()
    }
}

/** The parts of one setting (label, choices, hint…): one row of a store block, a plain column in the car styles. */
@Composable
fun Setting(content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(if (LocalInStore.current) Space.sm else 10.dp), content = content)

/** True inside a row of a store block: texts there take the row's styles, no extra margins. */
private val LocalInRow = staticCompositionLocalOf { false }

/** A row drawn edge to edge by itself (its own padding and touch area), placed so by [StoreGroup]. */
private object FullBleed : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = FullBleed
}

/** Store card without a title: a block of one row (filled card, surface container high, as the service's rows). */
@Composable
private fun StoreBlock(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dims = LocalStoreDims.current
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val inner: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalInRow provides true) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = dims.settingRow).padding(horizontal = dims.rowPadH, vertical = dims.rowPadV),
                verticalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterVertically),
                content = content,
            )
        }
    }
    if (onClick != null) {
        androidx.compose.material3.Card(
            onClick = onClick,
            shape = Group.single,
            colors = colors,
            modifier = modifier.fillMaxWidth().storeFocus(Group.single),
            content = inner,
        )
    } else {
        androidx.compose.material3.Card(shape = Group.single, colors = colors, modifier = modifier.fillMaxWidth(), content = inner)
    }
}

/**
 * Block of rows of a titled store card: each direct child of [content] gets a row (surface container high, the
 * service's padding and minimum height) shaped by its place in the block; a [FullBleed] child fills its row itself.
 */
@Composable
private fun StoreGroup(content: @Composable () -> Unit) {
    val dims = LocalStoreDims.current
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    // Top and height of each row, from the last placement, for the backgrounds.
    var rows by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    Layout(
        content = { CompositionLocalProvider(LocalInRow provides true, content = content) },
        modifier =
            Modifier.fillMaxWidth().drawBehind {
                rows.forEachIndexed { i, (top, height) ->
                    val outline = Group.shape(i, rows.size).createOutline(Size(size.width, height), layoutDirection, this)
                    translate(top = top) { drawOutline(outline, color) }
                }
            },
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val padH = dims.rowPadH.roundToPx()
        val padV = dims.rowPadV.roundToPx()
        val minH = dims.settingRow.roundToPx()
        val gap = Group.gap.roundToPx()
        val placed =
            measurables.map { m ->
                val full = m.parentData == FullBleed
                val c = if (full) Constraints(minWidth = w, maxWidth = w, minHeight = minH) else Constraints(maxWidth = (w - 2 * padH).coerceAtLeast(0))
                m.measure(c) to full
            }
        val heights = placed.map { (p, full) -> if (full) p.height else maxOf(minH, p.height + 2 * padV) }
        val total = heights.sum() + gap * (heights.size - 1).coerceAtLeast(0)
        layout(w, total) {
            var y = 0
            val next = ArrayList<Pair<Float, Float>>(heights.size)
            placed.forEachIndexed { i, (p, full) ->
                val h = heights[i]
                if (full) {
                    // Clipped to its row's shape, so its press ripple and focus stay inside the block.
                    val shape = Group.shape(i, placed.size)
                    p.placeWithLayer(0, y) {
                        this.shape = shape
                        clip = true
                    }
                } else {
                    p.place(padH, y + (h - p.height) / 2)
                }
                next += y.toFloat() to h.toFloat()
                y += h + gap
            }
            if (next != rows) rows = next
        }
    }
}

/** Rounded button: [selected] = accent (the main action), else a quiet surface button. */
@Composable
fun Pill(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    if (carStyled) return StyledPill(label, selected, icon, enabled, onClick)
    if (LocalInStore.current) return StorePill(label, selected, enabled, icon, onClick)
    Row(
        modifier =
            Modifier
                .heightIn(min = KIT_TARGET)
                .clip(RoundedCornerShape(50))
                .background(if (selected && enabled) CarColors.Accent else CarColors.SurfaceHigh)
                .kitFocus().kitSelected(selected)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = if (small) 16.dp else 20.dp, vertical = if (small) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color =
            when {
                selected && enabled -> CarColors.OnAccent
                enabled -> CarColors.Text
                else -> CarColors.TextDim
            }
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(if (small) 20.dp else 22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = color, fontSize = if (small) 15.sp else 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * Store look of [Pill]: a filled button for the main action or the chosen option, a tonal one otherwise; the store's
 * touch target (76 dp on the head unit).
 */
@Composable
private fun StorePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    icon: ImageVector?,
    onClick: () -> Unit,
) {
    // Material 3 Expressive button size from the spec (M in the car, S else) with its shapes, padding, icon and text
    // sizes; the touch area around it is the store's target (LocalMinimumInteractiveComponentSize).
    val h = LocalStoreDims.current.button
    val modifier = Modifier.heightIn(min = h).kitSelected(selected)
    val padding = ButtonDefaults.contentPaddingFor(h)
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(h)))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(label, style = ButtonDefaults.textStyleFor(h), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    // Material 3 Expressive buttons: round at rest, the shape morphs when pressed.
    if (selected) {
        Button(onClick = onClick, shapes = ButtonDefaults.shapesFor(h), enabled = enabled, modifier = modifier, contentPadding = padding, content = content)
    } else {
        FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapesFor(h), enabled = enabled, modifier = modifier, contentPadding = padding, content = content)
    }
}

/** One choice among a few, as a row of pills. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    if (LocalInStore.current) return StoreChoices(options, selected, onSelect)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((value, label) in options) Pill(label, selected = value == selected, small = true) { onSelect(value) }
    }
}

/**
 * Store look of [Choices]: a Material 3 Expressive button group of toggle buttons (it replaces the segmented button);
 * connected when the options fit on one line, separate buttons over several lines otherwise (FitGroup).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> StoreChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    // More than 4 choices, or too wide for one line: a drop-down list (control 25 of librehu-ui-checklist).
    val dropdown: @Composable () -> Unit = {
        org.librehu.ota.ui.store.StoreDropdown(options, selected, Modifier.fillMaxWidth(), onSelect)
    }
    if (options.size > 4) return dropdown()
    // Buttons of the Material 3 Expressive button size (M in the car, S else); touch area: the store's target.
    val h = LocalStoreDims.current.button
    org.librehu.ota.ui.store.FitGroup(options.size, Modifier.selectableGroup(), fallback = dropdown) { i, connected ->
        val (value, label) = options[i]
        val checked = value == selected
        ToggleButton(
            checked = checked,
            onCheckedChange = { onSelect(value) },
            shapes = org.librehu.ota.ui.store.groupShapes(i, options.size, connected, h),
            colors = org.librehu.ota.ui.store.choiceColors(),
            contentPadding = ButtonDefaults.contentPaddingFor(h),
            modifier = Modifier.heightIn(min = h).semantics { role = Role.RadioButton },
        ) {
            if (checked) {
                Icon(Symbols.Check, null, Modifier.size(ButtonDefaults.iconSizeFor(h)))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            }
            Text(label, style = ButtonDefaults.textStyleFor(h), maxLines = 1)
        }
    }
}

/** Accent-coloured title of a card or a list section. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) = when {
    // LibreHU Launcher's car styles: the title over the accent line, or in thin letters.
    RetroLook.factory -> FactoryListTitle(text, modifier)
    RetroLook.ambient -> Text(text, color = KitLight, style = carText(21), fontWeight = FontWeight.Light, modifier = modifier)
    // Store: the block header of LibreHU-service (title small, primary), lined up with the text of the rows.
    LocalInStore.current ->
        Text(
            text,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
            modifier = modifier.padding(start = if (LocalInRow.current) 0.dp else LocalStoreDims.current.rowPadH),
        )
    else -> Text(text, color = CarColors.Accent, style = carText(17), fontWeight = FontWeight.Medium, modifier = modifier)
}

@Composable
fun Hint(text: String) = DimText(text, 14)

/** Secondary text at [size] (car scale): in the store a long one opens on demand ([LongText]); car styles unchanged. */
@Composable
fun DimText(
    text: String,
    size: Int,
) {
    // Store: a long explanation opens on demand (first sentence shown); the car styles are unchanged.
    if (LocalInStore.current) {
        org.librehu.ota.ui.store.LongText(text, carText(size), CarColors.TextDim)
    } else {
        Text(text, color = CarColors.TextDim, style = carText(size))
    }
}

@Composable
fun Body(
    text: String,
    color: Color = CarColors.Text,
) = Text(
    text,
    color = color,
    style = carText(16),
    // In a store row: the row title of LibreHU-service (body large, medium).
    fontWeight = if (LocalInStore.current && LocalInRow.current) FontWeight.Medium else null,
)

@Composable
fun SwitchLine(
    title: String,
    checked: Boolean,
    hint: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    if (carStyled) return StyledSwitchRow(title, hint, checked, enabled, onChange)
    if (LocalInStore.current && LocalInRow.current) return StoreSwitchRow(title, checked, hint, enabled, onChange)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).heightIn(min = if (LocalInStore.current) LocalStoreDims.current.target else KIT_TARGET).kitFocus().toggleable(value = checked, enabled = enabled, role = Role.Switch) { onChange(it) },
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(title, color = if (enabled) CarColors.Text else CarColors.TextDim, style = carText(if (LocalInStore.current) 16 else 17))
            if (hint != null) Hint(hint)
        }
        Spacer(Modifier.width(12.dp))
        if (LocalInStore.current) {
            // Store: Material's switch with its theme colours and the check icon in the thumb when on.
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null,
                thumbContent = if (checked) ({ Icon(Symbols.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null,
            )
        } else {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = CarColors.Accent, checkedThumbColor = CarColors.OnAccent),
            )
        }
    }
}

/**
 * A switch row of a store block, as LibreHU-service's: the whole row toggles, title (body large, medium) and hint,
 * the switch with its check icon (larger in the car).
 */
@Composable
private fun StoreSwitchRow(
    title: String,
    checked: Boolean,
    hint: String?,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val dims = LocalStoreDims.current
    val c = MaterialTheme.colorScheme
    // A Material 3 Expressive list item that toggles (the whole row), on the block's own background (drawn by
    // StoreGroup); the switch at its spec size (52 x 32 dp), the row gives the touch area.
    val clear = Color.Transparent
    ListItem(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        modifier =
            Modifier
                .then(FullBleed)
                .fillMaxWidth()
                .heightIn(min = dims.settingRow)
                .storeFocus(RoundedCornerShape(Group.inner))
                .semantics { role = Role.Switch },
        supportingContent = hint?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
        trailingContent = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null,
                thumbContent = if (checked) ({ Icon(Symbols.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null,
            )
        },
        verticalAlignment = Alignment.CenterVertically,
        colors =
            ListItemDefaults.colors(
                containerColor = clear,
                selectedContainerColor = clear,
                disabledContainerColor = clear,
                contentColor = c.onSurface,
                selectedContentColor = c.onSurface,
                supportingContentColor = c.onSurfaceVariant,
                selectedSupportingContentColor = c.onSurfaceVariant,
            ),
        contentPadding = PaddingValues(horizontal = dims.rowPadH, vertical = dims.rowPadV),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Label on the left, value on the right (details of an app); in a store block, the title over its value. */
@Composable
fun InfoRow(
    label: String,
    value: String,
) {
    if (LocalInStore.current && LocalInRow.current) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Store: the label takes 40 % (car type scale), so long labels and values both wrap at a word.
        val labelWidth = if (LocalInStore.current) Modifier.weight(0.4f) else Modifier.width(170.dp)
        Text(label, color = CarColors.TextDim, style = carText(15), modifier = labelWidth)
        Text(value, color = CarColors.Text, style = carText(15), modifier = Modifier.weight(if (LocalInStore.current) 0.6f else 1f))
    }
}

/** Small coloured label: the state of an app in a list. */
@Composable
fun StatusChip(
    text: String,
    accent: Boolean,
) {
    if (LocalInStore.current) {
        Text(
            text,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = carText(13),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        return
    }
    Text(
        text,
        color = if (accent) CarColors.OnAccent else CarColors.TextDim,
        style = carText(13),
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(if (accent) CarColors.Accent else CarColors.SurfaceHigh)
                .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Icon of an installed app (Android's), or a placeholder. */
@Composable
fun AppIcon(
    packageName: String,
    installed: Boolean,
    size: Dp = 56.dp,
) {
    val context = LocalContext.current
    val icon: Drawable? =
        remember(packageName, installed) {
            if (installed) runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull() else null
        }
    val bitmap = remember(icon) { icon?.toBitmap(192, 192)?.asImageBitmap() }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3.5f)).background(CarColors.SurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, null, modifier = Modifier.size(size * 0.86f))
        } else {
            Icon(Icons.Default.Apps, null, tint = CarColors.TextDim, modifier = Modifier.size(size * 0.55f))
        }
    }
}

/** Big centered message of an empty list. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = CarColors.TextDim, modifier = Modifier.size(56.dp))
        Text(title, color = CarColors.Text, style = carText(20), fontWeight = FontWeight.Medium)
        if (text != null) Text(text, color = CarColors.TextDim, style = carText(15), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        // The button of the action, not a sentence pointing at it (audit 19/12).
        if (action != null) Pill(action, selected = true, onClick = onAction)
    }
}

@Composable
fun TitleLine(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(title, color = CarColors.Text, style = carText(18), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!subtitle.isNullOrEmpty()) {
            Text(subtitle, color = CarColors.TextDim, style = carText(14), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Text of a failed GitHub request: the time of the limit's reset, or the message. */
fun errorText(
    context: Context,
    e: Throwable?,
): String =
    if (e is RateLimitException) {
        context.getString(R.string.rate_limited, time(e.resetEpochS * 1000))
    } else {
        context.getString(R.string.check_failed, e?.message ?: "?")
    }

fun time(ms: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ms))

fun dateTime(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

/** ISO 8601 date of GitHub, shown in the device's format ("" when unreadable). */
fun isoDate(iso: String): String = runCatching { dateTime(Instant.parse(iso).toEpochMilli()) }.getOrDefault("")
