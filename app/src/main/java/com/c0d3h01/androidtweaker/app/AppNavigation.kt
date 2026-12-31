package com.c0d3h01.androidtweaker.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.flower.SeedIcon
import com.c0d3h01.androidtweaker.ui.components.page.Dock
import com.c0d3h01.androidtweaker.ui.components.page.LocalDock
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.upTo

private val FADE = 26.dp

/** The tabs: at the bottom on phones, where the page fades out behind them, and at the side from 600 dp. */
@Composable
internal fun AppNavigation(selection: TopLevel?, onSelect: (TopLevel) -> Unit, content: @Composable () -> Unit) {
  val dock = remember { Dock() }
  val system = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
  CompositionLocalProvider(LocalDock provides dock) {
    BoxWithConstraints(Modifier.fillMaxSize().background(LocalPaint.current.page)) {
      val side = maxWidth >= 600.dp
      dock.height = if (keyboard > 0.dp) keyboard else if (side) system + 12.dp else 76.dp + max(12.dp, system)
      // The tabs stay tall on a page that hardly scrolls. The space under its last part covers their fade.
      dock.end = if (keyboard > 0.dp || side) dock.height else dock.height - 14.dp
      if (side) {
        Row(Modifier.fillMaxSize()) {
          SideTabs(selection, onSelect)
          Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
      } else {
        content()
        if (keyboard == 0.dp) BottomTabs(selection, onSelect, dock.small, max(12.dp, system), Modifier.align(Alignment.BottomCenter))
      }
    }
  }
}

@Composable
private fun BottomTabs(selection: TopLevel?, onSelect: (TopLevel) -> Unit, small: Boolean, bottom: Dp, modifier: Modifier) {
  val paint = LocalPaint.current
  val density = LocalDensity.current
  val open by animateFloatAsState(if (small) 0f else 1f, motionOrSnap(Motion.fade(400)), label = "tabsOpen")
  val fade = with(density) { Brush.verticalGradient(listOf(paint.page.copy(alpha = 0f), paint.page), endY = FADE.toPx()) }
  Row(modifier.fillMaxWidth().background(fade).padding(top = 22.dp, start = 12.dp, end = 12.dp, bottom = bottom).selectableGroup()) {
    TopLevel.entries.forEach { tab ->
      Tab(tab, tab == selection, onSelect, Modifier.weight(1f)) { active, label, icon ->
        Column(Modifier.height(46.dp + 16.dp * open), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
          icon()
          Text(
            label, Modifier.alpha((open * 2 - 1).coerceIn(0f, 1f)).height(21.dp * open).padding(top = 4.dp * open),
            style = (if (active) Type.tab.copy(fontWeight = FontWeight.ExtraBold) else Type.tab).upTo(1.25f), color = tabColor(active), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
          )
        }
      }
    }
  }
}

@Composable
private fun SideTabs(selection: TopLevel?, onSelect: (TopLevel) -> Unit) = Column(
  Modifier.width(200.dp).fillMaxHeight().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 14.dp, vertical = 20.dp).selectableGroup(),
) {
  TopLevel.entries.forEach { tab ->
    Tab(tab, tab == selection, onSelect, Modifier.fillMaxWidth()) { active, label, icon ->
      Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        icon()
        Text(label, style = Type.tab.copy(fontSize = 18.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold), color = tabColor(active), maxLines = 1)
      }
    }
  }
}

@Composable
private fun tabColor(active: Boolean) = animateColorAsState(if (active) LocalPaint.current.ink else LocalPaint.current.ink2, Motion.fade(300), label = "tab").value

@Composable
private fun Tab(tab: TopLevel, active: Boolean, onSelect: (TopLevel) -> Unit, modifier: Modifier, content: @Composable (Boolean, String, @Composable () -> Unit) -> Unit) {
  val dock = LocalDock.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  Box(
    modifier.selectable(active, interaction, indication = null, role = Role.Tab) {
      if (!active) haptic(HapticFeedbackType.SegmentTick)
      if (active) dock.toTop++
      onSelect(tab)
    },
    contentAlignment = Alignment.Center,
  ) { content(active, stringResource(tab.label)) { Box(Modifier.pressScale(interaction, 0.8f)) { SeedIcon(tab.seeds, active) } } }
}
