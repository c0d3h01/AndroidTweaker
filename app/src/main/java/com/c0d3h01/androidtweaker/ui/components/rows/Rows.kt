package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.DrawnCheck
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.PetalWord
import com.c0d3h01.androidtweaker.ui.components.controls.SeedCheck
import com.c0d3h01.androidtweaker.ui.components.controls.SeedSwitch
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.controls.wash
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import com.c0d3h01.androidtweaker.ui.theme.upTo

/**
 * The first gets the room that the second leaves, and the second at most [most] of the line, so a long
 * value never pushes its name away. With large text it may take more, so that no word is cut in two.
 */
@Composable
internal fun Ends(modifier: Modifier, most: Float = 0.56f, start: @Composable () -> Unit, end: @Composable () -> Unit) =
  Layout({ Box { start() }; Box { end() } }, modifier) { (a, b), constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val gap = 14.dp.roundToPx()
    val room = (constraints.maxWidth - gap).coerceAtLeast(0)
    val word = minOf(b.minIntrinsicWidth(Constraints.Infinity), room - a.minIntrinsicWidth(Constraints.Infinity))
    val second = b.measure(loose.copy(maxWidth = maxOf((room * most).toInt(), word)))
    val first = a.measure(loose.copy(maxWidth = (constraints.maxWidth - second.width - gap).coerceAtLeast(0)))
    val height = maxOf(first.height, second.height, constraints.minHeight)
    layout(constraints.maxWidth, height) {
      first.placeRelative(0, (height - first.height) / 2)
      second.placeRelative(constraints.maxWidth - second.width, (height - second.height) / 2)
    }
  }

private val RowShape = petal(20.dp, 6.dp)

/** The frame of every row: it reaches 8 dp past the text on both sides, which shows only while it is pressed. */
@Composable
private fun RowFrame(modifier: Modifier, enabled: Boolean, icon: ImageVector?, lead: (@Composable () -> Unit)?, content: @Composable RowScope.() -> Unit) =
  Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 10.dp).alpha(if (enabled) 1f else 0.42f),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    lead?.invoke()
    if (icon != null) Icon(icon, null, Modifier.size(22.dp), tint = LocalPaint.current.mode.text)
    content()
  }

@Composable
private fun RowText(title: String, description: String?, color: Color = Color.Unspecified, strong: Boolean = false, second: Color = LocalPaint.current.ink2) = Column {
  Text(title, style = if (strong) Type.strong else Type.row, color = color)
  if (description != null) Text(description, Modifier.padding(top = 1.dp), style = Type.second, color = second)
}

/** Moves a list of rows out by the 8 dp that [RowFrame] adds. */
internal fun Modifier.rowOut(out: Dp = 8.dp) = layout { measurable, constraints ->
  val extra = out.roundToPx()
  val width = constraints.maxWidth + 2 * extra
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extra, 0) }
}

/** A row that opens something. An [accent] value or a [colored] description is a state worth seeing. */
@Composable
fun NavRow(
  title: String, modifier: Modifier = Modifier, description: String? = null, value: String? = null, accent: Boolean = false,
  colored: Boolean = false,
  icon: ImageVector? = null, lead: (@Composable () -> Unit)? = null, enabled: Boolean = true, arrow: Boolean = true,
  busy: Boolean = false, onClick: () -> Unit,
) {
  val paint = LocalPaint.current
  RowFrame(modifier.rowOut().press(RowShape, enabled && !busy, onClick = onClick), enabled, icon, lead) {
    Ends(
      Modifier.weight(1f), start = { RowText(title, description, second = if (colored) paint.mode.text else paint.ink2) },
      end = {
        if (value != null) Text(value, style = if (accent) Type.strong else Type.body, color = if (accent) paint.mode.text else paint.ink2, textAlign = TextAlign.End)
      },
    )
    if (busy) Spinner() else if (arrow) Icon(Icons.Right, null, Modifier.size(16.dp), tint = paint.ink3)
  }
}

/** A name and its value. */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, color: Color? = null, description: String? = null) =
  RowFrame(modifier.rowOut().semantics(mergeDescendants = true) {}, true, null, null) {
    Ends(Modifier.weight(1f), start = { RowText(label, description) }, end = { Text(value, style = Type.body, color = color ?: LocalPaint.current.ink2, textAlign = TextAlign.End) })
  }

/** Runs something. While it is [running], seeds turn at the end and it can't start twice; when it is [done], a check mark stands there. */
@Composable
fun ActionRow(title: String, modifier: Modifier = Modifier, description: String? = null, icon: ImageVector? = null, danger: Boolean = false, running: Boolean = false, done: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
  val paint = LocalPaint.current
  RowFrame(modifier.rowOut().press(RowShape, enabled && !running, onClick = onClick), enabled || running, icon, null) {
    Box(Modifier.weight(1f)) { RowText(title, description, if (danger) paint.bad else paint.mode.text, strong = !danger) }
    if (running) Spinner() else if (done) DrawnCheck()
  }
}

@Composable
fun SwitchRow(
  title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
  description: String? = null, icon: ImageVector? = null, enabled: Boolean = true,
) {
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).toggleable(checked, interaction, indication = null, enabled = enabled, role = Role.Switch) {
      haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
      onChange(it)
    },
    enabled, icon, null,
  ) {
    Box(Modifier.weight(1f)) { RowText(title, description) }
    SeedSwitch(checked)
  }
}

@Composable
fun CheckRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null, lead: (@Composable () -> Unit)? = null) {
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).toggleable(checked, interaction, indication = null, role = Role.Checkbox) {
      haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
      onChange(it)
    },
    true, null, lead,
  ) {
    Box(Modifier.weight(1f)) { RowText(title, description) }
    SeedCheck(checked)
  }
}

/** An option with several values: its value opens a menu, and so does the rest of the row. */
@Composable
fun <T> ChoiceRow(
  title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
  description: String? = null, icon: ImageVector? = null, enabled: Boolean = true,
) {
  val picker = rememberPicker(options, selected, label, onSelect)
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).clickable(interaction, indication = null, enabled = enabled, role = Role.DropdownList) { picker.show() },
    enabled, icon, null,
  ) {
    Ends(
      Modifier.weight(1f), start = { RowText(title, description) },
      end = { PetalWord(label(selected), Modifier.then(picker.anchor(enabled)), Type.strong.upTo(1.4f), 40.dp, 13.dp, petal(20.dp, 6.dp)) },
    )
  }
}

/** Shows rows that depend on another one: they grow out of it. */
@Composable
fun Reveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) =
  AnimatedVisibility(visible, enter = fadeIn(Motion.fade()) + expandVertically(Motion.fade(380)), exit = fadeOut(Motion.fade(200)) + shrinkVertically(Motion.fade(380))) { Column(content = content) }

/** Nothing to show, and what to do about it. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String? = null, action: String? = null, onAction: () -> Unit = {}) {
  val paint = LocalPaint.current
  Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, null, Modifier.size(36.dp), tint = paint.mode.text)
    Text(title, Modifier.padding(top = 14.dp), style = Type.section.copy(fontSize = Type.section.fontSize * 1.05f), textAlign = TextAlign.Center)
    if (body != null) Text(body, Modifier.padding(top = 6.dp), style = Type.body, color = paint.ink2, textAlign = TextAlign.Center)
    if (action != null) PetalButton(action, Modifier.padding(top = 18.dp), Weight.QUIET, height = 50.dp, wide = false, onClick = onAction)
  }
}
