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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import org.librehu.ota.ui.carShape
import org.librehu.ota.ui.carStyled
import org.librehu.ota.ui.kitFocus
import org.librehu.ota.ui.kitSelected
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import org.librehu.ota.ui.store.Corner
import org.librehu.ota.ui.store.LocalInStore
import org.librehu.ota.ui.store.LocalStoreDims
import org.librehu.ota.ui.store.Space
import org.librehu.ota.ui.store.StoreAppIcon
import org.librehu.ota.ui.store.Symbols
import org.librehu.ota.ui.store.storeFocus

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

/** Smallest touch target of an icon button in the store (76 dp on the head unit); unchanged in the car styles. */
@Composable
fun Modifier.storeTarget(): Modifier = if (LocalInStore.current) size(LocalStoreDims.current.target) else this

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

/** Rounded block, Android Auto style. [onClick] makes the whole card a touch target. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalInStore.current) {
        // Store: a Material 3 card (filled, surface container, extra large corners); focus outline when clickable.
        val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        val inner: @Composable ColumnScope.() -> Unit = {
            Column(
                Modifier.padding(horizontal = Space.xl, vertical = Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.md),
                content = content,
            )
        }
        if (onClick != null) {
            androidx.compose.material3.Card(
                onClick = onClick,
                shape = Corner.extraLarge,
                colors = colors,
                modifier = modifier.fillMaxWidth().storeFocus(Corner.extraLarge),
                content = inner,
            )
        } else {
            androidx.compose.material3.Card(shape = Corner.extraLarge, colors = colors, modifier = modifier.fillMaxWidth(), content = inner)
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
        content = content,
    )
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
    val target = LocalStoreDims.current.target
    val modifier = Modifier.heightIn(min = target).kitSelected(selected)
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    // Material 3 Expressive buttons: round at rest, the shape morphs when pressed.
    if (selected) {
        Button(onClick = onClick, shapes = ButtonDefaults.shapes(), enabled = enabled, modifier = modifier, content = content)
    } else {
        FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes(), enabled = enabled, modifier = modifier, content = content)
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
 * connected when the options fit on one line (up to 3), standard otherwise so a long list can wrap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> StoreChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val target = LocalStoreDims.current.target
    val connected = options.size <= 3
    val gap = if (connected) ButtonGroupDefaults.ConnectedSpaceBetween else Space.sm
    FlowRow(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        options.forEachIndexed { i, (value, label) ->
            val checked = value == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(value) },
                shapes =
                    when {
                        !connected -> ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight)
                        i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        i == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                colors = FilledTonalToggleButtonDefaults.colors(),
                modifier = Modifier.heightIn(min = target).semantics { role = Role.RadioButton },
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

/** Accent-coloured title of a card or a list section. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) = when {
    // LibreHU Launcher's car styles: the title over the accent line, or in thin letters.
    RetroLook.factory -> FactoryListTitle(text, modifier)
    RetroLook.ambient -> Text(text, color = KitLight, style = carText(21), fontWeight = FontWeight.Light, modifier = modifier)
    else -> Text(text, color = CarColors.Accent, style = if (LocalInStore.current) MaterialTheme.typography.titleMediumEmphasized else carText(17), fontWeight = FontWeight.Medium, modifier = modifier)
}

@Composable
fun Hint(text: String) = Text(text, color = CarColors.TextDim, style = carText(14))

@Composable
fun Body(
    text: String,
    color: Color = CarColors.Text,
) = Text(text, color = color, style = carText(16))

@Composable
fun SwitchLine(
    title: String,
    checked: Boolean,
    hint: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    if (carStyled) return StyledSwitchRow(title, hint, checked, enabled, onChange)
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

/** Label on the left, value on the right (details of an app). */
@Composable
fun InfoRow(
    label: String,
    value: String,
) {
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
