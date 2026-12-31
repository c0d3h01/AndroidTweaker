package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type

/** The parts of a page. A seed under the words slides to the chosen one: its front leaves first, its back follows. */
@Composable
fun PageTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  val haptic = rememberHaptic()
  val paint = LocalPaint.current
  val places = remember { mutableStateMapOf<Int, Float>() }
  val density = LocalDensity.current
  val quick = spring<Dp>(0.9f, 520f)
  val late = spring<Dp>(0.95f, 190f)
  val still = LocalReduceMotion.current
  val target = with(density) { (places[selected] ?: 0f).toDp() }
  var before by remember { mutableStateOf(target) }
  val right = target >= before
  LaunchedEffect(target) { before = target }
  val start by animateDpAsState(target, if (still) snap() else if (right) late else quick, label = "tabStart")
  val end by animateDpAsState(target, if (still) snap() else if (right) quick else late, label = "tabEnd")
  Box(Modifier.padding(bottom = 20.dp).height(46.dp).horizontalScroll(rememberScrollState())) {
    if (places.isNotEmpty()) {
      Canvas(Modifier.matchParentSize()) {
        val seed = 7.dp.toPx()
        val from = minOf(start, end).toPx()
        drawRoundRect(paint.mode.fill, Offset(from, 38.dp.toPx()), Size(maxOf(start, end).toPx() - from + seed, seed), CornerRadius(seed / 2))
      }
    }
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
      labels.forEachIndexed { index, label ->
        val active = index == selected
        val color by animateColorAsState(if (active) paint.ink else paint.ink2, Motion.fade(), label = "tab")
        Box(
          Modifier.onGloballyPositioned { places[index] = it.positionInParent().x }.height(44.dp)
            .selectable(active, rememberInteraction(), indication = null, role = Role.Tab) {
              if (!active) haptic(HapticFeedbackType.SegmentTick)
              onSelect(index)
            },
          contentAlignment = Alignment.CenterStart,
        ) { Text(label, style = Type.row.copy(fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold), color = color, maxLines = 1) }
      }
    }
  }
}

/** The content of [PageTabs]: it comes from the side of the word that was tapped. */
@Composable
fun TabContent(selected: Int, content: @Composable ColumnScope.(Int) -> Unit) {
  val still = LocalReduceMotion.current
  val slide = with(LocalDensity.current) { 14.dp.roundToPx() }
  AnimatedContent(
    selected,
    transitionSpec = {
      if (still) return@AnimatedContent fadeIn(snap()) togetherWith fadeOut(snap())
      val to = if (targetState > initialState) slide else -slide
      (fadeIn(Motion.fade(260)) + slideInHorizontally(Motion.fade(260)) { to }) togetherWith
        (fadeOut(Motion.fade(120)) + slideOutHorizontally(Motion.fade(260)) { -to }) using SizeTransform(clip = false)
    },
    label = "tabContent",
  ) { tab -> Column(Modifier.fillMaxWidth()) { content(tab) } }
}
