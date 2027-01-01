package com.c0d3h01.androidtweaker.ui.components.charts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.components.rows.Ends
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.upTo

/** Numbers side by side, in fewer columns when a value would not fit on its line. */
data class Stat(val label: String, val value: String, val unit: String = "", val color: Color? = null)

@Composable
fun StatGrid(stats: List<Stat>, columns: Int = 3, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val measurer = rememberTextMeasurer()
  fun words(stat: Stat) = buildAnnotatedString {
    // The unit of a reading is small, whether it came apart from the number or behind it.
    val number = stat.value.substringBefore('\u00A0')
    val unit = listOf(stat.value.substringAfter('\u00A0', ""), stat.unit).filter { it.isNotEmpty() }.joinToString("\u00A0")
    append(number)
    if (unit.isNotEmpty()) {
      // A narrow gap: the unit belongs to its number.
      withStyle(SpanStyle(fontSize = 8.sp)) { append("\u00A0") }
      pushStyle(Type.label.toSpanStyle().copy(color = paint.ink2, letterSpacing = 0.em))
      append(unit)
      pop()
    }
  }
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val widest = with(LocalDensity.current) { stats.maxOf { measurer.measure(words(it), Type.figure, softWrap = false).size.width }.toDp() }
    val fitting = (columns downTo 2).firstOrNull { (maxWidth - GAP * (it - 1)) / it >= widest } ?: 1
    Column {
      stats.chunked(fitting).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
          row.forEach { stat ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.padding(vertical = 4.dp)) {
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

private val GAP = 10.dp

/** A name, its share as dots, and the number. */
@Composable
fun MeterRow(label: String, share: Float?, value: String, modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.fill, labelWidth: Dp = 62.dp, from: Float = 0f, valueWidth: Dp = 48.dp) {
  // The words around the dots widen with the font, up to where the dots still say something.
  val wider = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
  Row(modifier.fillMaxWidth().heightIn(min = 27.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, Modifier.width(labelWidth * wider), style = Type.value.upTo(1.4f))
    DotMeter(share, Modifier.weight(1f), color, from)
    Text(value, Modifier.width(valueWidth * wider), style = Type.value.upTo(1.4f), color = LocalPaint.current.ink2, textAlign = TextAlign.End)
  }
}

/** The title and the main number of a chart. */
@Composable
fun ChartHead(title: String, value: String?) = Ends(
  Modifier.fillMaxWidth().padding(bottom = 6.dp), start = { Text(title, Modifier.semantics { heading() }, style = Type.section.upTo(1.5f)) },
  end = { if (value != null) Text(value, style = Type.value, color = LocalPaint.current.ink2, textAlign = TextAlign.End) },
)
