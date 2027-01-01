package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.upTo

/** Rows that belong together, under an optional heading. */
@Composable
fun Section(
  title: String? = null, modifier: Modifier = Modifier, foot: String? = null, action: String? = null, onAction: () -> Unit = {},
  trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
  Column(modifier.fillMaxWidth().padding(bottom = PAGE_END)) {
    if (title != null) SectionHead(title, action, onAction, trailing)
    content()
    if (foot != null) Foot(foot)
  }
}

/** The heading of a section, for a page that lays out the rows below it itself. */
@Composable
internal fun SectionHead(title: String, action: String? = null, onAction: () -> Unit = {}, trailing: (@Composable () -> Unit)? = null) =
  Row(Modifier.fillMaxWidth().heightIn(min = 20.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.section.upTo(1.5f))
    trailing?.invoke()
    if (action != null) WordButton(action, Modifier.besideHeading(10.dp), onClick = onAction)
  }

/** A button beside a heading. Its words line up with the edge, and its height doesn't push the rows down. */
private fun Modifier.besideHeading(by: Dp) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints)
  layout(placeable.width - by.roundToPx(), 0) { placeable.placeRelative(0, -placeable.height / 2) }
}

/** A line of small dots above something that follows another of its kind. */
@Composable
internal fun Modifier.dottedAbove(): Modifier {
  val color = LocalPaint.current.off
  return drawBehind {
    val dot = 1.5.dp.toPx()
    drawLine(color, Offset(dot / 2, dot / 2), Offset(size.width, dot / 2), dot, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.01f, 2 * dot)))
  }
}

/** Something that is not a row, with the room that rows have. */
@Composable
fun Pad(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content)

/** One sentence that explains the rows above it. */
@Composable
fun Foot(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth().padding(top = 5.dp), style = Type.label, color = LocalPaint.current.ink2)

/** Text that starts at the edge of the page. */
@Composable
fun Sub(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(bottom = 10.dp), style = Type.label, color = LocalPaint.current.ink2)
