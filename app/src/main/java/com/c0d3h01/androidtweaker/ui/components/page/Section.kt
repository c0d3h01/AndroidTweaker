package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
