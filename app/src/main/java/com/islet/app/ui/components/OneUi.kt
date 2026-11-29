package com.islet.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.data.BoolKey
import com.islet.app.data.IntKey
import com.islet.app.data.Prefs
import com.islet.app.data.collect
import com.islet.app.ui.theme.OneUi
import kotlin.math.roundToInt

/*
 * One UI–style building blocks: large rounded cards, sentence-case subheaders,
 * blue summaries for current values, One UI switch / slider / radio.
 */

private val CardShape = RoundedCornerShape(26.dp)
private const val H_PAD = 24

/** Rounded card group with an optional subheader above and description below. */
@Composable
fun Section(header: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = OneUi.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (header != null) Text(
            header, color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp, top = 22.dp),
        ) else Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().clip(CardShape).background(c.card).padding(vertical = 6.dp),
            content = content,
        )
        if (footer != null) Text(
            footer, color = c.secondary, fontSize = 13.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        )
    }
}

/** Inset divider between rows (One UI insets on both sides). */
@Composable
fun Divider(inset: Boolean = true) {
    Box(
        Modifier.fillMaxWidth()
            .padding(start = if (inset) (H_PAD + 52).dp else H_PAD.dp, end = H_PAD.dp)
            .height(1.dp).background(OneUi.colors.separator),
    )
}

/** Tinted glyph on a soft squircle, like One UI Settings. */
@Composable
fun RowIcon(icon: ImageVector, color: Color) {
    val c = OneUi.colors
    val glyph = if (color.luminance() < 0.08f) c.label else color
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(glyph.copy(alpha = if (c.dark) 0.22f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = glyph, modifier = Modifier.size(22.dp)) }
}

@Composable
fun BaseRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = Color.Gray,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    value: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    val c = OneUi.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = H_PAD.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { RowIcon(icon, iconColor); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) c.label else c.tertiary, fontSize = 17.sp)
            if (subtitle != null) Text(subtitle, color = if (enabled) c.secondary else c.tertiary, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
            if (value != null) Text(value, color = if (enabled) c.tint else c.tertiary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** Row that opens something. One UI shows the current value in blue under the title, no chevron. */
@Composable
fun NavRow(title: String, subtitle: String? = null, icon: ImageVector? = null, iconColor: Color = Color.Gray, value: String? = null, onClick: () -> Unit) {
    BaseRow(title, subtitle, icon, iconColor, onClick, value = value)
}

/** One UI switch: blue track when on, grey when off, white thumb. */
@Composable
fun OneSwitch(checked: Boolean, enabled: Boolean = true) {
    val c = OneUi.colors
    val track by animateColorAsState(if (checked) c.tint else c.fill, label = "track")
    val x by animateDpAsState(if (checked) 22.dp else 0.dp, spring(dampingRatio = 0.8f, stiffness = 700f), label = "thumb")
    Box(
        Modifier.width(50.dp).height(28.dp).clip(RoundedCornerShape(50))
            .background(if (enabled) track else track.copy(alpha = 0.4f)).padding(3.dp),
    ) {
        Box(Modifier.offset(x = x).size(22.dp).shadow(1.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun SwitchRow(
    title: String, checked: Boolean, onChange: (Boolean) -> Unit,
    subtitle: String? = null, icon: ImageVector? = null, iconColor: Color = Color.Gray, enabled: Boolean = true,
) {
    Box(Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        BaseRow(title, subtitle, icon, iconColor, enabled = enabled) { OneSwitch(checked, enabled) }
    }
}

@Composable
fun PrefSwitch(key: BoolKey, title: String, subtitle: String? = null, icon: ImageVector? = null, iconColor: Color = Color.Gray, enabled: Boolean = true) {
    val v by key.collect()
    SwitchRow(title, v, { Prefs[key] = it }, subtitle, icon, iconColor, enabled)
}

/** Title with the value in blue, slider underneath. */
@Composable
fun SliderRow(
    title: String, value: Int, range: IntRange, onChange: (Int) -> Unit,
    step: Int = 1, label: (Int) -> String = { "$it" }, enabled: Boolean = true,
) {
    val c = OneUi.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = H_PAD.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (enabled) c.label else c.tertiary, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(label(value), color = if (enabled) c.tint else c.tertiary, fontSize = 15.sp)
        }
        val span = (range.last - range.first).coerceAtLeast(1)
        OneSlider(
            value = (value - range.first).toFloat() / span,
            onChange = { f ->
                val raw = range.first + f * span
                onChange((((raw - range.first) / step).roundToInt() * step + range.first).coerceIn(range.first, range.last))
            },
            active = c.tint, inactive = c.fill, enabled = enabled,
            modifier = Modifier.padding(top = 8.dp).semantics { stateDescription = label(value) },
        )
    }
}

@Composable
fun PrefSlider(key: IntKey, title: String, step: Int = 1, enabled: Boolean = true, label: (Int) -> String = { "$it" }) {
    val v by key.collect()
    SliderRow(title, v, key.min..key.max, { Prefs[key] = it }, step, label, enabled)
}

@Composable
private fun Radio(selected: Boolean) {
    val c = OneUi.colors
    Box(
        Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) c.tint else c.tertiary, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(c.tint)) }
}

/** Selected option shown in blue; tapping expands the options as radio buttons in place. */
@Composable
fun ChoiceRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, icon: ImageVector? = null, iconColor: Color = Color.Gray, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Column {
        Box(Modifier.semantics { stateDescription = if (open) "Expanded" else "Collapsed" }) {
            BaseRow(title, null, icon, iconColor, onClick = { open = !open }, enabled = enabled, value = options.getOrElse(selected) { "" })
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(bottom = 6.dp)) {
                options.forEachIndexed { i, o -> RadioRow(o, i == selected, indent = true) { onSelect(i); open = false } }
            }
        }
    }
}

@Composable
fun PrefChoice(key: IntKey, title: String, options: List<String>, icon: ImageVector? = null, iconColor: Color = Color.Gray, enabled: Boolean = true) {
    val v by key.collect()
    ChoiceRow(title, options, v, { Prefs[key] = it }, icon, iconColor, enabled)
}

@Composable
private fun RadioRow(text: String, selected: Boolean, indent: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = if (indent) 40.dp else H_PAD.dp, end = H_PAD.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Radio(selected)
        Spacer(Modifier.width(16.dp))
        Text(text, color = OneUi.colors.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
    }
}

/** Radio list inside a card. */
@Composable
fun RadioGroup(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    options.forEachIndexed { i, o -> RadioRow(o, i == selected) { onSelect(i) } }
}

val Swatches = listOf(
    0xFF000000, 0xFF1C1C1E, 0xFF3A3A3C, 0xFF8E8E93, 0xFFFFFFFF,
    0xFFE5393B, 0xFFFF8A00, 0xFFFFC400, 0xFF1DB954, 0xFF00BFA5,
    0xFF00ACC1, 0xFF3E91FF, 0xFF0381FE, 0xFF5C6BC0, 0xFF9C5CF5,
    0xFFF0507A, 0xFFA1887F, 0xFF880E4F, 0xFF1A237E, 0xFF004D40,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorGrid(selected: Int?, onPick: (Int) -> Unit) {
    val c = OneUi.colors
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Swatches.forEach { col ->
            val sel = col == selected
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .border(if (sel) BorderStroke(3.dp, c.tint) else BorderStroke(1.dp, c.separator), CircleShape)
                    .padding(if (sel) 5.dp else 0.dp).clip(CircleShape).background(Color(col))
                    .clickable { onPick(col) }
                    .semantics { contentDescription = "Colour #%06X".format(col and 0xFFFFFF) + if (sel) ", selected" else "" },
            )
        }
    }
}

@Composable
fun ColorRow(title: String, color: Int?, onPick: (Int) -> Unit, subtitle: String? = null, icon: ImageVector? = null, iconColor: Color = Color.Gray, onClear: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Column {
        BaseRow(title, subtitle, icon, iconColor, onClick = { open = !open }, value = if (color == null) "Automatic" else null) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(color?.let { Color(it) } ?: Color.Transparent)
                    .border(1.dp, OneUi.colors.separator, CircleShape),
            )
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                ColorGrid(color) { onPick(it); open = false }
                if (onClear != null) Text(
                    "Use automatic colour", color = OneUi.colors.tint, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onClear(); open = false }.padding(start = H_PAD.dp, bottom = 12.dp, top = 4.dp),
                )
            }
        }
    }
}

@Composable
fun ButtonRow(title: String, color: Color = OneUi.colors.tint, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = H_PAD.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(title, color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium) }
}

/** Full-width pill button (One UI primary action). */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, onClick: () -> Unit) {
    val c = OneUi.colors
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(50))
            .background(if (filled) c.tint else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (filled) Color.White else c.tint, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}
