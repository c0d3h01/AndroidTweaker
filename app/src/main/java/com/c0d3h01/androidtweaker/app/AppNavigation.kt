package com.c0d3h01.androidtweaker.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.LocalBarBackdrop
import com.c0d3h01.androidtweaker.ui.components.LocalDockClearance
import com.c0d3h01.androidtweaker.ui.components.glassBar
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.theme.Motion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

@Composable
internal fun AppNavigation(
  selection: TopLevel?,
  onSelect: (TopLevel) -> Unit,
  overlay: @Composable () -> Unit = {},
  content: @Composable () -> Unit,
) {
  val layout = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
  if (layout != NavigationSuiteType.NavigationBar) {
    NavigationSuiteScaffold(
      layoutType = layout,
      navigationSuiteItems = {
        TopLevel.entries.forEach { destination ->
          val active = selection == destination
          item(
            selected = active,
            onClick = { onSelect(destination) },
            icon = { Icon(if (active) destination.selectedIcon else destination.icon, null) },
            label = { Text(stringResource(destination.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          )
        }
      },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Box(Modifier.fillMaxSize()) {
        content()
        Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) { overlay() }
      }
    }
    return
  }

  val density = LocalDensity.current
  val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
  val safeBottom = WindowInsets.safeDrawing.getBottom(density)
  val haze = rememberHazeState()
  var dockHeight by remember { mutableIntStateOf(0) }
  val clearance = with(density) {
    when {
      keyboardVisible -> WindowInsets.ime.getBottom(this).toDp()
      dockHeight > 0 -> dockHeight.toDp()
      else -> 84.dp + safeBottom.toDp()
    }
  }

  Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    CompositionLocalProvider(LocalDockClearance provides clearance, LocalBarBackdrop provides haze) {
      content()
    }
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = clearance + 12.dp, start = 12.dp, end = 12.dp)) {
      overlay()
    }
    if (!keyboardVisible) {
      FloatingDock(
        selection, onSelect, haze,
        Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeight = it.height }
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
          .padding(horizontal = 12.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
private fun FloatingDock(
  selection: TopLevel?,
  onSelect: (TopLevel) -> Unit,
  haze: HazeState,
  modifier: Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val haptic = rememberHaptic()
  val shape = RoundedCornerShape(24.dp)
  val tileShape = RoundedCornerShape(17.dp)

  BoxWithConstraints(
    modifier.widthIn(max = 540.dp).fillMaxWidth().shadow(8.dp, shape)
      .glassBar(haze, shape).padding(5.dp),
  ) {
    val cellWidth = maxWidth / TopLevel.entries.size
    val indicatorX by animateDpAsState(cellWidth * (selection?.ordinal ?: 0), Motion.spatial(), label = "dockSelection")
    if (selection != null) {
      Box(Modifier.matchParentSize()) {
        Box(
          Modifier.offset(x = indicatorX).width(cellWidth).fillMaxHeight().padding(horizontal = 2.dp)
            .background(
              Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.20f), colors.primary.copy(alpha = 0.07f))),
              tileShape,
            )
            .border(1.dp, colors.primary.copy(alpha = 0.30f), tileShape),
        )
      }
    }
    Row(Modifier.fillMaxWidth().selectableGroup()) {
      TopLevel.entries.forEach { destination ->
        val active = selection == destination
        val interaction = rememberInteraction()
        val tint by animateColorAsState(
          if (active) colors.primary else colors.onSurfaceVariant, Motion.effects(), label = "dockItemColor",
        )
        Column(
          Modifier.weight(1f).heightIn(min = 62.dp).clip(tileShape)
            .selectable(selected = active, role = Role.Tab, interactionSource = interaction, indication = LocalIndication.current) {
              if (!active) haptic(HapticFeedbackType.SegmentTick)
              onSelect(destination)
            }
            .pressScale(interaction, pressedScale = 0.91f)
            .padding(horizontal = 2.dp, vertical = 7.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
          Icon(if (active) destination.selectedIcon else destination.icon, null, Modifier.size(22.dp), tint)
          Text(
            stringResource(destination.label), color = tint,
            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
