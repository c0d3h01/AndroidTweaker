package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Readout

/** The battery level in large digits, with its status and one [detail] beside it. */
@Composable
fun LevelReadout(level: Int?, status: String, detail: String?) {
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      buildAnnotatedString {
        append(level?.toString() ?: "—")
        if (level != null) withStyle(Readout.large.toSpanStyle().copy(color = muted)) { append("%") }
      },
      style = Readout.hero,
    )
    Column(Modifier.weight(1f).padding(bottom = 4.dp), horizontalAlignment = Alignment.End) {
      Text(status, style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.End)
      if (detail != null) Text(detail, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
    }
  }
}

/** One number with its name. */
data class Stat(val label: String, val value: String, val tint: Color? = null)

private val CELL_START = 16.dp
private val CELL_END = 8.dp

/** Numbers side by side on one surface, in fewer columns when a value would not fit on its line. */
@Composable
fun StatGroup(stats: List<Stat>, columns: Int = 3, onClick: (() -> Unit)? = null) {
  val measurer = rememberTextMeasurer()
  val style = Readout.medium
  val widest = with(LocalDensity.current) { stats.maxOf { measurer.measure(it.value, style, softWrap = false).size.width }.toDp() }
  val line = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
  RowGroup(if (onClick == null) Modifier else Modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick)) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val fitting = (columns downTo 2).firstOrNull { maxWidth / it - CELL_START - CELL_END >= widest + 2.dp } ?: 1
      Column {
        stats.chunked(fitting).forEachIndexed { index, row ->
          if (index > 0) RowDivider()
          Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            row.forEachIndexed { cell, stat ->
              if (cell > 0) VerticalDivider(color = line)
              Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.padding(start = CELL_START, end = CELL_END, top = 12.dp, bottom = 12.dp)) {
                Text(stat.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingText(stat.value, style, color = stat.tint ?: MaterialTheme.colorScheme.onSurface)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) =
  Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(horizontal = 2.dp))
