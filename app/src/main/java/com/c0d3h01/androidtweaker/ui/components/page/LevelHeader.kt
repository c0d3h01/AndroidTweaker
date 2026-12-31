package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** Digits have nothing below their line, so they take less height than letters would. */
private fun Modifier.figureHeight(size: TextUnit) = layout { measurable, constraints ->
  val digits = measurable.measure(constraints)
  val height = (size * 0.86f).roundToPx()
  layout(digits.width, height) { digits.place(0, (size * 0.78f).roundToPx() - digits[FirstBaseline]) }
}

/** The battery level as the largest thing on the page, with what it means for the day beside it. */
@Composable
fun LevelHeader(level: Int?, title: String, text: String?, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  // This large it needs no help from the font size, and it must leave room for the words beside it.
  val size = with(LocalDensity.current) { (if (LocalConfiguration.current.screenWidthDp < 360) 72.dp else 92.dp).toSp() }
  Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(Modifier.clearAndSetSemantics { this.text = AnnotatedString(if (level == null) "—" else "$level%") }) {
      Text(level?.toString() ?: "—", Modifier.alignByBaseline().figureHeight(size), style = Type.level.copy(fontSize = size, lineHeight = size, letterSpacing = size * -0.065f))
      if (level != null) {
        // The raised sign takes no height, so the words beside the number stand on its line.
        Text(
          "%",
          Modifier.alignBy { 0 }.padding(start = 4.dp).layout { measurable, constraints ->
            val sign = measurable.measure(constraints)
            layout(sign.width, 0) { sign.place(0, -sign[FirstBaseline] - (size * 0.4f).roundToPx()) }
          },
          style = Type.level.copy(fontSize = size * 0.42f, lineHeight = size * 0.42f, fontWeight = FontWeight.Bold, letterSpacing = 0.sp), color = paint.mode.fill,
        )
      }
    }
    Column(Modifier.weight(1f, fill = false).padding(bottom = 2.dp)) {
      Text(title, style = Type.second.copy(fontSize = 16.sp, lineHeight = 20.8.sp, fontWeight = FontWeight.Bold))
      if (text != null) Text(text, style = Type.second.copy(fontSize = 16.sp, lineHeight = 20.8.sp), color = paint.ink2)
    }
  }
}
