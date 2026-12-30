package com.c0d3h01.androidtweaker.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailItemDefaults
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.LocalDockClearance
import com.c0d3h01.androidtweaker.ui.components.SeedIcon
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction

/**
 * Adaptive navigation: tabs at the bottom on phones, where the content fades out behind
 * them; a navigation rail from 600 dp, with labels beside the icons from 840 dp.
 */
@Composable
internal fun AppNavigation(
  selection: TopLevel?,
  onSelect: (TopLevel) -> Unit,
  overlay: @Composable () -> Unit = {},
  content: @Composable () -> Unit,
) {
  BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    when {
      maxWidth >= 600.dp -> RailLayout(selection, onSelect, expanded = maxWidth >= 840.dp, overlay, content)
      else -> BarLayout(selection, onSelect, overlay, content)
    }
  }
}

@Composable
private fun BarLayout(
  selection: TopLevel?,
  onSelect: (TopLevel) -> Unit,
  overlay: @Composable () -> Unit,
  content: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  val keyboard = WindowInsets.ime.getBottom(density)
  var barHeight by remember { mutableIntStateOf(0) }
  val clearance = with(density) {
    when {
      keyboard > 0 -> keyboard.toDp()
      barHeight > 0 -> barHeight.toDp()
      else -> 64.dp + WindowInsets.navigationBars.getBottom(this).toDp()
    }
  }
  Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalDockClearance provides clearance) {
      content()
    }
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = clearance + 12.dp, start = 12.dp, end = 12.dp)) {
      overlay()
    }
    if (keyboard == 0) {
      SeedTabs(selection, onSelect, Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height })
    }
  }
}

@Composable
private fun SeedTabs(selection: TopLevel?, onSelect: (TopLevel) -> Unit, modifier: Modifier) {
  val haptic = rememberHaptic()
  val surface = MaterialTheme.colorScheme.surface
  Row(
    modifier.fillMaxWidth()
      .drawWithCache {
        val fade = Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface), endY = FADE.toPx())
        onDrawBehind { drawRect(fade) }
      }
      .padding(top = FADE - 4.dp).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 6.dp).selectableGroup(),
  ) {
    TopLevel.entries.forEach { destination ->
      val active = selection == destination
      val interaction = rememberInteraction()
      Column(
        Modifier.weight(1f).pressScale(interaction, 0.88f)
          .selectable(active, interaction, indication = null, role = Role.Tab) {
            if (!active) haptic(HapticFeedbackType.SegmentTick)
            onSelect(destination)
          }
          .heightIn(min = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
      ) {
        SeedIcon(destination.seeds, active)
        Text(
          stringResource(destination.label), maxLines = 1, overflow = TextOverflow.Ellipsis,
          style = if (active) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium,
          color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

private val FADE = 26.dp

@Composable
private fun RailLayout(
  selection: TopLevel?,
  onSelect: (TopLevel) -> Unit,
  expanded: Boolean,
  overlay: @Composable () -> Unit,
  content: @Composable () -> Unit,
) {
  val haptic = rememberHaptic()
  val state = rememberWideNavigationRailState(if (expanded) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed)
  Row(Modifier.fillMaxSize()) {
    WideNavigationRail(
      state = state,
      header = {
        Image(
          painterResource(R.drawable.ic_launcher_foreground), null,
          Modifier.padding(start = 20.dp, top = 8.dp, bottom = 16.dp).size(48.dp),
        )
      },
    ) {
      TopLevel.entries.forEach { destination ->
        val active = selection == destination
        WideNavigationRailItem(
          selected = active,
          onClick = {
            if (!active) haptic(HapticFeedbackType.SegmentTick)
            onSelect(destination)
          },
          icon = { SeedIcon(destination.seeds, active) },
          label = { Text(stringResource(destination.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          railExpanded = expanded,
          colors = WideNavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColorTopIconPosition = MaterialTheme.colorScheme.primary, selectedTextColorStartIconPosition = MaterialTheme.colorScheme.primary, selectedIndicatorColor = Color.Transparent,
          ),
        )
      }
    }
    Box(Modifier.weight(1f).fillMaxHeight()) {
      content()
      Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) { overlay() }
    }
  }
}
