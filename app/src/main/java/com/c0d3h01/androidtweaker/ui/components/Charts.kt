package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.petal
import com.c0d3h01.androidtweaker.ui.theme.upTo

/** One column of a chart. [share] is null where nothing was measured. */
data class ChartColumn(val share: Float?, val label: String, val bright: Boolean = false)

/**
 * A chart of seeds: each column has [rows] of them, and the lit ones say how high it is. With
 * [rows] 1 the size of the seed says it. A finger that slides across reads one column at a time.
 */
@Composable
fun SeedChart(columns: List<ChartColumn>, modifier: Modifier = Modifier, rows: Int = 10, color: Color = LocalPaint.current.mode.fill, ends: Pair<String, String>? = null) {
  if (columns.isEmpty()) return
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  var at by remember(columns.size) { mutableIntStateOf(-1) }
  val still = LocalReduceMotion.current
  val grown = remember { Animatable(if (still) 1f else 0f) }
  LaunchedEffect(Unit) { grown.animateTo(1f, Motion.fade(900)) }
  Column(modifier.fillMaxWidth()) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val cell = maxWidth / columns.size
      Canvas(
        Modifier.fillMaxWidth().height(cell * rows).pointerInput(columns.size) {
          fun read(x: Float) {
            val next = (x / size.width * columns.size).toInt().coerceIn(0, columns.size - 1)
            if (next != at) haptic(HapticFeedbackType.SegmentFrequentTick)
            at = next
          }
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            read(down.position.x)
            awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }?.let { slid ->
              read(slid.position.x)
              horizontalDrag(slid.id) { read(it.position.x); it.consume() }
            }
            at = -1
          }
        },
      ) {
        val unit = size.width / columns.size / 20
        columns.forEachIndexed { i, column ->
          val dim = if (at >= 0 && at != i) 0.35f else 1f
          val share = (column.share ?: 0f).coerceIn(0f, 1f) * ((grown.value * 1.6f - i * 0.6f / columns.size).coerceIn(0f, 1f))
          val lit = if (column.bright) paint.heart else color
          repeat(rows) { row ->
            val center = Offset((i * 20 + 10) * unit, size.height - (row * 20 + 10) * unit)
            val full = if (rows == 1) share else (share * rows - row).coerceIn(0f, 1f)
            when {
              column.share == null || (rows > 1 && full <= 0.08f) -> drawCircle(paint.off, 2.4f * unit, center, dim)
              rows == 1 -> drawCircle(lit, (3 + 6.5f * full) * unit, center, dim)
              else -> drawCircle(lit, (3 + 5.2f * full) * unit, center, dim)
            }
          }
        }
      }
      if (at in columns.indices) {
        Box(
          Modifier.layout { measurable, constraints ->
            val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val middle = (cell.toPx() * (at + 0.5f)).toInt()
            layout(0, 0) { label.place((middle - label.width / 2).coerceIn(0, (constraints.maxWidth - label.width).coerceAtLeast(0)), -label.height - 8.dp.roundToPx(), 1f) }
          }.clip(petal(16.dp, 5.dp)).background(paint.ink).padding(horizontal = 11.dp, vertical = 5.dp),
        ) { Text(columns[at].label, style = Type.label.copy(fontWeight = FontWeight.Bold), color = paint.page, maxLines = 1) }
      }
    }
    if (ends != null) {
      Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(ends.first, style = Type.label, color = paint.ink2)
        Text(ends.second, style = Type.label, color = paint.ink2)
      }
    }
  }
}

/** One charge or discharge as a line of twenty seeds: yellow is what was added, gray what was used. */
@Composable
fun SeedStrip(from: Int, to: Int, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  Canvas(modifier.fillMaxWidth().padding(top = 8.dp).height(18.dp)) {
    val step = size.width / 20
    val unit = step / 20
    repeat(20) { i ->
      val share = i * 5 + 2.5f
      val (color, radius) = when {
        share < minOf(from, to) -> paint.mode.fill to 7.5f
        share < maxOf(from, to) -> if (to > from) paint.heart to 7.5f else paint.off to 5f
        else -> paint.off to 2.4f
      }
      drawCircle(color, radius * unit, Offset((i + 0.5f) * step, size.height / 2))
    }
  }
}

/** Temperatures as circles that touch: the warmer, the bigger. */
@Composable
fun Orbs(items: List<Triple<String, Float?, String>>, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val sides = items.map { (_, celsius) -> (90 + ((celsius ?: 28f) - 28) * 2.1f).coerceIn(84f, 150f) }
  BoxWithConstraints(modifier.fillMaxWidth().padding(bottom = 26.dp), Alignment.Center) {
    // On a narrow screen every circle gives a little.
    val fit = minOf(1f, maxWidth.value / (sides.sum() - 10 * (sides.size - 1)))
    Row(verticalAlignment = Alignment.CenterVertically) {
      items.forEachIndexed { i, (name, celsius, value) ->
        val side by animateFloatAsState(sides[i] * fit, motionOrSnap(Motion.settle(60f)), label = "orb")
        val hot = (celsius ?: 0f) >= 55
        val fill = if (hot) lerp(paint.page, paint.bad, 0.16f) else paint.tint
        Column(
          Modifier.layout { measurable, constraints ->
            val placed = measurable.measure(constraints)
            val overlap = if (i == 0) 0 else 10.dp.roundToPx()
            layout(placed.width - overlap, placed.height) { placed.placeRelative(-overlap, 0) }
          }.size(side.dp).drawBehind { drawCircle(fill, blendMode = if (paint.dark) BlendMode.Screen else BlendMode.Multiply) },
          Arrangement.Center, Alignment.CenterHorizontally,
        ) {
          Text(value, style = Type.figure.upTo(1.25f), color = if (hot) paint.bad else paint.ink)
          Text(name, style = Type.label.copy(fontSize = Type.label.fontSize * 0.96f).upTo(1.25f), color = paint.ink2)
        }
      }
    }
  }
}

/** What one color stands for, and its share. */
@Composable
fun LegendRow(color: Color, name: String, value: String) = Row(
  Modifier.fillMaxWidth().heightIn(min = 38.dp).clearAndSetSemantics { text = androidx.compose.ui.text.AnnotatedString("$name, $value") },
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
  Canvas(Modifier.size(16.dp)) { drawCircle(color) }
  Text(name, Modifier.weight(1f), style = Type.body)
  Text(value, style = Type.strong)
}
