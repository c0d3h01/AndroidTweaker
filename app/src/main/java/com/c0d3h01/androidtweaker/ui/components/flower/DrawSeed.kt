package com.c0d3h01.androidtweaker.ui.components.flower

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.c0d3h01.androidtweaker.ui.theme.flower

/** A seed that [opening] turns from a dot (0) into a flower of eight petals (1). */
internal fun DrawScope.seed(path: Path, center: Offset, radius: Float, opening: Float, turn: Float, color: Color) {
  if (opening <= 0.01f) return drawCircle(color, radius, center)
  path.rewind()
  path.flower(center, radius, 8, 0.135f * opening.coerceIn(0f, 1.3f), turn)
  drawPath(path, color)
}
