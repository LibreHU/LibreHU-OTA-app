@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librehu.ota.R
import org.librehu.ota.data.RateLimitException
import org.librehu.ota.ui.CarColors
import org.librehu.ota.ui.store.Group
import org.librehu.ota.ui.store.LocalStoreDims
import org.librehu.ota.ui.store.Space
import org.librehu.ota.ui.store.Symbols
import org.librehu.ota.ui.store.storeFocus
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/**
 * Role of the Material 3 Expressive type scale for a size in sp, so the head unit gets its car scale (nothing under
 * 20 sp) and a phone Material's.
 */
@Composable
fun carText(sp: Int): TextStyle {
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
fun Modifier.storeTarget(): Modifier = if (LocalStoreDims.current.car) size(IconButtonDefaults.mediumContainerSize()) else this

/**
 * Red of errors (the scheme's) and amber of warnings, one that stays readable on a light theme (#B45309, 5:1 on
 * white).
 */
val ErrorColor: Color
    @Composable get() = MaterialTheme.colorScheme.error
val WarningColor: Color
    @Composable get() = if (CarColors.palette.dark) Color(0xFFFDD663) else Color(0xFFB45309)

/**
 * A block of a page, as LibreHU-service draws them (the grouped lists of Android 16 Settings). With a [title]: the
 * header, then a block whose every direct child is a row (rounded outside, nearly square between rows, 2 dp apart,
 * 88 dp in the car); without: one row of its own, a touch target when [onClick] is given. Put the parts of one setting
 * in a [Setting] to keep them on one row.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (title == null) return StoreBlock(modifier, onClick, content)
    Column(modifier.fillMaxWidth()) {
        SectionTitle(title, Modifier.padding(top = Space.sm, bottom = Space.sm).semantics { heading() })
        val scope = this
        StoreGroup { scope.content() }
    }
}

/** The parts of one setting (label, choices, hint…): one row of a block. */
@Composable
fun Setting(content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm), content = content)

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

/** Button: filled for the main action or the chosen option ([selected]), tonal otherwise. */
@Composable
fun Pill(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    // Material 3 Expressive button size from the spec (M in the car, S else) with its shapes, padding, icon and text
    // sizes; the touch area around it is the store's target (LocalMinimumInteractiveComponentSize).
    val h = LocalStoreDims.current.button
    val modifier = Modifier.heightIn(min = h)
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

/**
 * One choice among a few: a Material 3 Expressive button group of connected toggle buttons; a drop-down list when there
 * are more than 4, or when they do not fit on one line (FitGroup).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    // More than 4 choices, or too wide for one line: a drop-down list.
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

/** Header of a block or a list section (title small, primary), lined up with the text of the rows. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    color = MaterialTheme.colorScheme.primary,
    style = MaterialTheme.typography.titleSmall,
    modifier = modifier.padding(start = if (LocalInRow.current) 0.dp else LocalStoreDims.current.rowPadH),
)

@Composable
fun Hint(text: String) = DimText(text, 14)

/** Secondary text at [size] (see [carText]); a long one opens on demand ([org.librehu.ota.ui.store.LongText]). */
@Composable
fun DimText(
    text: String,
    size: Int,
) = org.librehu.ota.ui.store.LongText(text, carText(size), CarColors.TextDim)

@Composable
fun Body(
    text: String,
    color: Color = CarColors.Text,
) = Text(
    text,
    color = color,
    style = carText(16),
    // In a store row: the row title of LibreHU-service (body large, medium).
    fontWeight = if (LocalInRow.current) FontWeight.Medium else null,
)

@Composable
fun SwitchLine(
    title: String,
    checked: Boolean,
    hint: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val row: @Composable () -> Unit = { StoreSwitchRow(title, checked, hint, enabled, onChange) }
    // Alone on a page: a block of one row.
    if (LocalInRow.current) row() else StoreGroup(row)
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
    if (LocalInRow.current) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    // Outside a block: the label takes 40 %, so long labels and values both wrap at a word.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, color = CarColors.TextDim, style = carText(15), modifier = Modifier.weight(0.4f))
        Text(value, color = CarColors.Text, style = carText(15), modifier = Modifier.weight(0.6f))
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
        // The button of the action, not a sentence pointing at it.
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
