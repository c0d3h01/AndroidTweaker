package com.c0d3h01.androidtweaker.ui.components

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import com.c0d3h01.androidtweaker.ui.theme.upTo

/** Rows that belong together, under an optional heading. */
@Composable
fun Section(
  title: String? = null, modifier: Modifier = Modifier, foot: String? = null, action: String? = null, onAction: () -> Unit = {},
  trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
  Column(modifier.fillMaxWidth().padding(bottom = PAGE_END)) {
    if (title != null) {
      Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.section.upTo(1.5f))
        trailing?.invoke()
        if (action != null) WordButton(action, Modifier.besideHeading(10.dp), onClick = onAction)
      }
    }
    content()
    if (foot != null) Foot(foot)
  }
}

/** A button beside a heading. Its words line up with the edge, and its height doesn't push the rows down. */
private fun Modifier.besideHeading(by: Dp) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints)
  layout(placeable.width - by.roundToPx(), 0) { placeable.placeRelative(0, -placeable.height / 2) }
}

/** Something that is not a row, with the room that rows have. */
@Composable
fun Pad(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), content = content)

/** One sentence that explains the rows above it. */
@Composable
fun Foot(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth().padding(top = 6.dp), style = Type.label, color = LocalPaint.current.ink2)

/** Text that starts at the edge of the page. */
@Composable
fun Sub(text: String, modifier: Modifier = Modifier) = Text(
  text,
  modifier.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    // Closer to the title above it than the rows of a page are.
    val up = 10.dp.roundToPx()
    layout(placeable.width, placeable.height - up) { placeable.placeRelative(0, -up) }
  }.padding(bottom = 20.dp),
  style = Type.body, color = LocalPaint.current.ink2)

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
private fun RowFrame(modifier: Modifier, enabled: Boolean, icon: ImageVector?, lead: (@Composable () -> Unit)?, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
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

/** Numbers side by side, in fewer columns when a value would not fit on its line. */
data class Stat(val label: String, val value: String, val unit: String = "", val color: Color? = null)

@Composable
fun StatGrid(stats: List<Stat>, columns: Int = 3, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val measurer = androidx.compose.ui.text.rememberTextMeasurer()
  fun words(stat: Stat) = androidx.compose.ui.text.buildAnnotatedString {
    // The unit of a reading is small, whether it came apart from the number or behind it.
    val number = stat.value.substringBefore('\u00A0')
    val unit = listOf(stat.value.substringAfter('\u00A0', ""), stat.unit).filter { it.isNotEmpty() }.joinToString("\u00A0")
    append(number)
    if (unit.isNotEmpty()) {
      pushStyle(Type.label.toSpanStyle().copy(color = paint.ink2))
      append("\u00A0" + unit)
      pop()
    }
  }
  androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
    val widest = with(androidx.compose.ui.platform.LocalDensity.current) { stats.maxOf { measurer.measure(words(it), Type.figure, softWrap = false).size.width }.toDp() }
    val fitting = (columns downTo 2).firstOrNull { maxWidth / it - 8.dp >= widest } ?: 1
    Column {
      stats.chunked(fitting).forEach { row ->
        Row {
          row.forEach { stat ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.padding(top = 9.dp, bottom = 9.dp, end = 8.dp)) {
              Text(stat.label, style = Type.label, color = paint.ink2)
              Text(words(stat), style = Type.figure, color = stat.color ?: paint.ink)
            }
          }
          repeat(fitting - row.size) { Box(Modifier.weight(1f)) }
        }
      }
    }
  }
}

/** A name, its share as dots, and the number. */
@Composable
fun MeterRow(label: String, share: Float?, value: String, modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.fill, labelWidth: Dp = 72.dp, from: Float = 0f, valueWidth: Dp = 64.dp) {
  // The words around the dots widen with the font, up to where the dots still say something.
  val wider = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
  Row(modifier.fillMaxWidth().heightIn(min = 36.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.width(labelWidth * wider), style = Type.value.upTo(1.4f))
    DotMeter(share, Modifier.weight(1f), color, from)
    Text(value, Modifier.width(valueWidth * wider), style = Type.value.upTo(1.4f), color = LocalPaint.current.ink2, textAlign = TextAlign.End)
  }
}

/** The title and the main number of a chart. */
@Composable
fun ChartHead(title: String, value: String?) = Ends(
  Modifier.fillMaxWidth().padding(bottom = 14.dp), start = { Text(title, Modifier.semantics { heading() }, style = Type.section.upTo(1.5f)) },
  end = { if (value != null) Text(value, style = Type.value, color = LocalPaint.current.ink2, textAlign = TextAlign.End) },
)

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
