package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.logs.LogLevel
import com.c0d3h01.androidtweaker.domain.logs.LogLine
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** One line of a log, behind a seed in the color of its level. */
@Composable
fun LogText(line: LogLine, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val color = when (line.level) {
    LogLevel.ERROR -> paint.bad
    LogLevel.WARN -> paint.warn
    LogLevel.OK -> paint.mode.fill
    LogLevel.INFO -> Color.Transparent
  }
  Row(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Canvas(Modifier.padding(top = 6.dp, end = 12.dp).size(8.dp)) { drawCircle(color) }
    Text(line.text, Modifier.weight(1f), style = Type.code)
  }
}
