package com.winlator.cmod.pocketlator.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Controller-friendly building blocks for PocketLator screens.
 * Every row is focusable; D-pad left/right changes values, A (mapped to DPAD_CENTER/ENTER) activates.
 */

private val RowShape = RoundedCornerShape(14.dp)

@Composable
fun pocketFocusBorder(focused: Boolean): BorderStroke =
    if (focused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
fun PocketSection(title: String, modifier: Modifier = Modifier) {
    Text(
        title.uppercase(),
        modifier = modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun RowFrame(
    modifier: Modifier,
    interaction: MutableInteractionSource,
    onKey: ((KeyEvent) -> Boolean)?,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit
) {
    val focused by interaction.collectIsFocusedAsState()
    var m = modifier.fillMaxWidth()
        .border(pocketFocusBorder(focused), RowShape)
        .background(
            if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RowShape
        )
    if (onKey != null) m = m.onPreviewKeyEvent(onKey)
    m = if (onClick != null) m.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    else m.focusable(interactionSource = interaction)
    Column(m.padding(horizontal = 14.dp, vertical = 10.dp), content = content)
}

@Composable
fun HelpText(help: String?) {
    if (!help.isNullOrBlank()) Text(
        help, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)
    )
}

/** Numeric value with ◀ ▶ (D-pad left/right or touch). */
@Composable
fun StepperRow(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    format: (Int) -> String = { it.toString() },
    help: String? = null,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    fun change(delta: Int) {
        val next = (value + delta).coerceIn(range.first, range.last)
        if (next != value) onChange(next)
    }
    RowFrame(modifier, interaction, onKey = { e ->
        if (e.type != KeyEventType.KeyDown) false
        else when (e.key) {
            Key.DirectionLeft -> { change(-step); true }
            Key.DirectionRight -> { change(step); true }
            else -> false
        }
    }, onClick = null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { change(-step) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("◀") }
            Text(format(value), Modifier.widthIn(min = 64.dp), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { change(step) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("▶") }
        }
        HelpText(help)
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, help: String? = null, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    RowFrame(modifier, interaction, onKey = null, onClick = { onChange(!checked) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(checked = checked, onCheckedChange = null)
        }
        HelpText(help)
    }
}

/** One of several options; D-pad left/right cycles, A cycles forward. */
@Composable
fun <T> ChoiceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    help: String? = null,
    modifier: Modifier = Modifier,
    onChange: (T) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    fun move(delta: Int) {
        if (options.isEmpty()) return
        val next = (index + delta + options.size) % options.size
        onChange(options[next].first)
    }
    RowFrame(modifier, interaction, onKey = { e ->
        if (e.type != KeyEventType.KeyDown) false
        else when (e.key) {
            Key.DirectionLeft -> { move(-1); true }
            Key.DirectionRight -> { move(1); true }
            else -> false
        }
    }, onClick = { move(1) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("◀ ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(options.getOrNull(index)?.second ?: "–", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp))
            Text(" ▶", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HelpText(help)
    }
}

@Composable
fun ActionRow(title: String, subtitle: String? = null, destructive: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    RowFrame(modifier, interaction, onKey = null, onClick = onClick) {
        Text(title, style = MaterialTheme.typography.titleSmall,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        HelpText(subtitle)
    }
}

/** Big tab bar; L1/R1 switch tabs on screens that forward those keys. */
@Composable
fun PocketTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    ScrollableTabRow(selectedTabIndex = selected, edgePadding = 8.dp, containerColor = Color.Transparent) {
        tabs.forEachIndexed { i, t ->
            Tab(selected = i == selected, onClick = { onSelect(i) }, text = { Text(t, fontSize = 15.sp) })
        }
    }
}

@Composable
fun InfoCard(text: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RowShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
