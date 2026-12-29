@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.librehu.ota.R

/*
 * Helpers from the UX audit of 20/12/2026, the same as
 * LibreHU-service's ui/CarUx.kt.
 */

/** The most a driver reads at once (Google Design for Driving: 120 characters): past it, the rest is on demand. */
internal const val LONG_TEXT = 120

private val SENTENCE_END = Regex("""[.!?।](?=\s)|[。！？]""")
private val CLAUSE_ENDS = listOf(Regex("""\s?[:;](?=\s)|[：；]"""), Regex("""\s?[(（]"""), Regex(""",(?=\s)|[，、]"""))

/**
 * The start of [text], [LONG_TEXT] characters at most, and whether there is more: cut after a sentence, else before a
 * colon, a bracket or a comma (punctuation of the 20 languages), else between two words.
 */
internal fun splitLong(text: String): Pair<String, Boolean> {
    if (text.length <= LONG_TEXT) return text to false
    SENTENCE_END.findAll(text).map { it.range.last + 1 }.lastOrNull { it in 20..LONG_TEXT }?.let { return text.substring(0, it) to true }
    for (clause in CLAUSE_ENDS) {
        clause.findAll(text).map { it.range.first }.lastOrNull { it in 40..LONG_TEXT }?.let { return text.substring(0, it).trim() to true }
    }
    val cut = text.lastIndexOf(' ', LONG_TEXT - 2).takeIf { it > 40 } ?: (LONG_TEXT - 2)
    return text.substring(0, cut).trim() + " …" to true
}

/** A long explanation shown by its first sentence; the whole block (the touch target at least) opens the rest. */
@Composable
fun LongText(
    text: String,
    style: TextStyle,
    color: Color,
) {
    val (head, more) = remember(text) { splitLong(text) }
    if (!more) {
        Text(text, style = style, color = color)
        return
    }
    var open by rememberSaveable(text) { mutableStateOf(false) }
    val label = stringResource(if (open) R.string.store_less else R.string.store_more)
    val h = LocalStoreDims.current.button
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(if (open) text else head, style = style, color = color)
        // A Material 3 Expressive text button (its shape morphs on press), at the store's button size; its touch area
        // is the store's target.
        TextButton(
            onClick = { open = !open },
            shapes = ButtonDefaults.shapesFor(h),
            contentPadding = ButtonDefaults.contentPaddingFor(h),
            modifier = Modifier.heightIn(min = h),
        ) {
            Text(label, style = ButtonDefaults.textStyleFor(h))
            Icon(
                Symbols.KeyboardArrowDown,
                null,
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing).size(ButtonDefaults.iconSizeFor(h)).graphicsLayer { rotationZ = if (open) 180f else 0f },
            )
        }
    }
}

/**
 * Focus for the steering wheel and front keys: as soon as a key is used (input mode Keyboard), the element carrying
 * this modifier takes the focus, so the first key press lands on something visible. Touch use is unchanged.
 */
@Composable
fun Modifier.initialFocus(key: Any? = Unit): Modifier {
    val requester = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(key) {
        snapshotFlow { input.inputMode }.collect { if (it == InputMode.Keyboard) runCatching { requester.requestFocus() } }
    }
    return focusRequester(requester)
}

/**
 * Colours of the choice buttons, the same as LibreHU-service's: the chosen one in the primary colour, the others on a
 * container that stands out from the rows (surface container highest).
 */
@Composable
fun choiceColors(): ToggleButtonColors =
    ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

/**
 * Buttons that read as one connected group (Material 3 Expressive) when they fit on one line, and as separate
 * buttons over several lines when they do not (a connected group broken over two lines loses its shape).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FitGroup(
    count: Int,
    modifier: Modifier = Modifier,
    fallback: (@Composable () -> Unit)? = null,
    item: @Composable (i: Int, connected: Boolean) -> Unit,
) {
    // The slots outlive one measure and are recomposed on their own: they read the current count, never the one
    // of their first composition (with a stale count, item(i) ran past the end of a list that got shorter, and
    // Compose never got idle: crash or frozen screen going from 5 page buttons to 3).
    val n by rememberUpdatedState(count)
    SubcomposeLayout(modifier) { constraints ->
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx()
        val probe = subcompose("probe") { for (i in 0 until n) item(i, true) }
        val widths = probe.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        // Not shown, but measured: the corners of a toggle button move with a spring, which may not run without a size.
        probe.forEach { it.measure(Constraints()) }
        val connected = widths.sum() + gap * (n - 1).coerceAtLeast(0) <= constraints.maxWidth
        val content =
            subcompose("content") {
                if (connected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) { for (i in 0 until n) item(i, true) }
                } else if (fallback != null) {
                    // Too wide for one line: the caller's drop-down list.
                    fallback()
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        for (i in 0 until n) item(i, false)
                    }
                }
            }.map { it.measure(constraints.copy(minWidth = 0)) }
        // At least the minimum width: a smaller layout would be centred by its parent (fillMaxWidth).
        layout(maxOf(content.maxOfOrNull { it.width } ?: 0, constraints.minWidth), content.maxOfOrNull { it.height } ?: 0) { content.forEach { it.placeRelative(0, 0) } }
    }
}

/**
 * Shapes of button [i] of [n] in a group: Material's connected shapes (the chosen one turns round), or the toggle
 * button's own shapes at [height] when the buttons stand apart.
 */
@Composable
fun groupShapes(
    i: Int,
    n: Int,
    connected: Boolean,
    height: Dp,
): ToggleButtonShapes =
    when {
        !connected || n == 1 -> ToggleButtonDefaults.shapesFor(height)
        i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
        i == n - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    }

/**
 * Tabs of a page: a Material 3 Expressive connected button group (toggle buttons at the store's button size), or
 * separate buttons over several lines when they do not fit. Replaces the tab row (rule of 21/12/2026: choices and tabs
 * are connected button groups on the betas).
 */
@Composable
fun StoreTabs(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val h = LocalStoreDims.current.button
    FitGroup(labels.size, modifier.selectableGroup()) { i, connected ->
        ToggleButton(
            checked = i == selected,
            onCheckedChange = { onSelect(i) },
            shapes = groupShapes(i, labels.size, connected, h),
            colors = choiceColors(),
            contentPadding = ButtonDefaults.contentPaddingFor(h),
            modifier = Modifier.heightIn(min = h).semantics { role = Role.Tab },
        ) {
            Text(labels[i], style = ButtonDefaults.textStyleFor(h), maxLines = 1)
        }
    }
}

/**
 * A choice among many (more than 4, or too wide for one line): a Material 3 Expressive drop-down list. The field shows the value in use; the menu lists the choices with the Expressive item shapes
 * and ticks the chosen one; items at the store's touch height.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> StoreDropdown(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == selected }?.second.orEmpty()
    val target = LocalStoreDims.current.target
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        TextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            colors = ExposedDropdownMenuDefaults.textFieldColors(),
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth().storeFocus(MaterialTheme.shapes.extraSmall),
        )
        ExposedDropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = MenuDefaults.standaloneGroupShape,
            containerColor = MenuDefaults.groupStandardContainerColor,
        ) {
            options.forEachIndexed { i, (v, text) ->
                SelectableDropdownMenuItem(
                    selected = v == selected,
                    onClick = {
                        onSelect(v)
                        open = false
                    },
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    shapes = MenuDefaults.itemShape(i, options.size),
                    selectedLeadingIcon = { Icon(Symbols.Check, contentDescription = null) },
                    modifier = Modifier.heightIn(min = target),
                )
            }
        }
    }
}

/** A state as a line of a settings block: its sign (check or warning) and its text; null = still checking. */
@Composable
fun StatusRow(
    text: String,
    ok: Boolean?,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (ok != null) {
            Icon(if (ok) Symbols.Check else Symbols.Warning, null, tint = if (ok) c.primary else c.error, modifier = Modifier.size(24.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.size(Space.md))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
    }
}
