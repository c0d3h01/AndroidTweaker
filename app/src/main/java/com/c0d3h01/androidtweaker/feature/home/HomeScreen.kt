package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ToggleButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.graphics.shapes.RoundedPolygon
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ShapedIcon
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.components.rememberMorphShape
import com.c0d3h01.androidtweaker.ui.components.rememberPolygonShape
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.battery.levelColor
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RingGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Sparkline
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  HomeContent(state, onOpen, model)
}

@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val showAccess = LocalShowAccess.current
  val signals = LocalSignals.current
  val reading = state.reading
  val colors = MaterialTheme.colorScheme

  ScreenScaffold(
    title = stringResource(R.string.app_name),
    actions = {
      Box(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = showAccess),
        contentAlignment = Alignment.Center,
      ) {
        StatusPill(stringResource(state.mode.label), if (state.mode.isRoot) signals.good else if (state.mode.hasShell) signals.info else colors.error, dot = state.mode.hasShell)
      }
    },
  ) {
    state.update?.let { info ->
      item(key = "update") {
        AppCard(onClick = { onOpen(Route.Settings) }, container = colors.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(Icons.Rounded.NewReleases, shape = Silhouette.SoftBurst, container = colors.tertiary, content = colors.onTertiary, size = 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
              Text(stringResource(R.string.home_update_title, info.version.toString()), style = MaterialTheme.typography.titleMediumEmphasized, color = colors.onTertiaryContainer)
              Text(stringResource(R.string.home_update_body), style = MaterialTheme.typography.bodyMedium, color = colors.onTertiaryContainer)
            }
            Text(stringResource(R.string.home_update_action), style = MaterialTheme.typography.labelLargeEmphasized, color = colors.onTertiaryContainer)
          }
        }
      }
    }
    item(key = "battery") { BatteryHero(state, onClick = { onOpen(Route.Battery(showUsage = true)) }) }
    item(key = "profiles") {
      SectionHeader(stringResource(R.string.home_quick_profile)) {
        TextButton(onClick = { onOpen(Route.Tune(1)) }) { Text(stringResource(R.string.home_all_tweaks)) }
      }
      Caption(
        stringResource(
          when (state.profileStatus) {
            ProfileStatus.CLEARED -> R.string.tune_status_cleared_note
            ProfileStatus.EDITED -> R.string.tune_status_edited_note
            else -> R.string.home_profile_benefit
          },
        ),
        Modifier.padding(bottom = 10.dp),
      )
      ProfileGroup(state, onApply = model::apply)
    }
    item(key = "actions") {
      SectionHeader(stringResource(R.string.home_quick_actions))
      AppCard(container = colors.surfaceContainerLow, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          QuickAction(stringResource(R.string.clean_ram), Icons.Rounded.Memory, Silhouette.Cookie4, colors.primaryContainer, colors.onPrimaryContainer, Modifier.weight(1f), state.engine.running == EngineCommand.Clean(CleanTarget.RAM)) { model.run(EngineCommand.Clean(CleanTarget.RAM)) }
          QuickAction(stringResource(R.string.clean_cache), Icons.Rounded.CleaningServices, Silhouette.Clover, colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f), state.engine.running == EngineCommand.Clean(CleanTarget.CACHE)) { model.run(EngineCommand.Clean(CleanTarget.CACHE)) }
          QuickAction(stringResource(R.string.home_doze_now), Icons.Rounded.Bedtime, Silhouette.Arch, colors.tertiaryContainer, colors.onTertiaryContainer, Modifier.weight(1f), state.engine.running == EngineCommand.DozeNow) { model.run(EngineCommand.DozeNow) }
          QuickAction(stringResource(R.string.home_reapply_features), Icons.Rounded.SettingsSuggest, Silhouette.Sunny, colors.surfaceContainerHighest, colors.onSurface, Modifier.weight(1f), state.engine.running == EngineCommand.Feature) { model.run(EngineCommand.Feature) }
        }
      }
    }
    item(key = "system") {
      SectionHeader(stringResource(R.string.home_system)) {
        TextButton(onClick = { onOpen(Route.Device) }) { Text(stringResource(R.string.home_device_details)) }
      }
      val snap = state.snapshot
      AppCard(onClick = { onOpen(Route.Monitor) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_cpu_load), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            RollingText(snap?.cpu?.averageLoad?.let { "${(it * 100).toInt()}%" } ?: "—", Readout.large)
          }
          Sparkline(state.cpuTrend, colors.primary, Modifier.weight(1.4f), height = 56.dp)
        }
        VSpace(18.dp)
        val mem = snap?.memory
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(Icons.Rounded.Memory, shape = Silhouette.Cookie4, container = colors.secondaryContainer, content = colors.onSecondaryContainer, size = 32.dp, iconSize = 18.dp)
          Text(stringResource(R.string.device_memory), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp).weight(1f))
          Text(mem?.let { "${formatBytes(it.usedBytes)} / ${formatBytes(it.totalBytes)}" } ?: "—", style = Readout.small)
        }
        VSpace(10.dp)
        LinearMeter(mem?.usedFraction, colors.secondary)
        VSpace(16.dp)
        val hot = snap?.thermal?.maxByOrNull { it.tempC }
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(Icons.Rounded.Thermostat, shape = Silhouette.Sunny, container = colors.tertiaryContainer, content = colors.onTertiaryContainer, size = 32.dp, iconSize = 18.dp)
          Text(hot?.name ?: stringResource(R.string.device_hottest), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp).weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(formatTemp(hot?.tempC), style = Readout.small)
        }
      }
    }
  }
}

private val Profile.icon: ImageVector
  get() = when (this) {
    Profile.BATTERY -> Icons.Rounded.EnergySavingsLeaf
    Profile.BALANCED -> Icons.Rounded.Balance
    Profile.PERFORMANCE -> Icons.Rounded.RocketLaunch
    Profile.GAMING -> Icons.Rounded.SportsEsports
  }

/**
 * The hero: the battery level inside a shape that morphs from a calm cookie to a
 * sunburst when the phone starts charging (and slowly turns while it charges),
 * with the remaining-time story told in emphasized type beside it.
 */
@Composable
private fun BatteryHero(state: HomeUiState, onClick: () -> Unit) {
  val reading = state.reading
  val colors = MaterialTheme.colorScheme
  val charging = reading?.isCharging == true
  val tint by animateColorAsState(levelColor(reading), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "heroTint")
  // Only while energy flows in: an endless animation draws every frame, even when nothing moves.
  val turning = if (charging && (reading?.level ?: 0) < 100 && !LocalReduceMotion.current) {
    rememberInfiniteTransition(label = "heroSpin")
      .animateFloat(0f, 360f, infiniteRepeatable(tween(16_000, easing = LinearEasing)), label = "heroTurn")
  } else {
    null
  }
  AppCard(onClick = onClick, container = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.large, contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        RingGauge(reading?.level?.div(100f), tint, size = 132.dp, stroke = 6.dp)
        Box(
          Modifier.size(106.dp).graphicsLayer { rotationZ = turning?.value ?: 0f }
            .clip(rememberMorphShape(Silhouette.Cookie12, Silhouette.VerySunny, atEnd = charging))
            .background(tint),
        )
        Row(verticalAlignment = Alignment.Bottom) {
          RollingText(reading?.level?.toString() ?: "—", Readout.large, color = colors.surface)
          Text("%", style = MaterialTheme.typography.titleMediumEmphasized, color = colors.surface, modifier = Modifier.padding(bottom = 6.dp, start = 1.dp))
        }
      }
      Column(Modifier.weight(1f).padding(start = 20.dp)) {
        Text(
          reading?.let { stringResource(it.statusLabel) } ?: stringResource(R.string.status_reading),
          style = MaterialTheme.typography.headlineSmallEmphasized,
        )
        Text(
          when {
            charging && (reading?.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
            state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
            charging -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
            else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
          },
          style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
        )
        VSpace(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ReadingChip(formatTemp(reading?.tempC))
          ReadingChip(formatPower(reading?.powerW))
        }
        VSpace(10.dp)
        Text(stringResource(R.string.home_battery_usage), style = MaterialTheme.typography.labelLargeEmphasized, color = colors.primary)
      }
    }
  }
}

@Composable
private fun ReadingChip(text: String) {
  Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    Text(text, style = Readout.small, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
  }
}

/**
 * Profiles as a connected button group: the active profile fills with the
 * primary color and morphs to a pill, and a loading indicator replaces its icon
 * while the engine applies it. Two rows when the labels don't fit in one.
 */
@Composable
private fun ProfileGroup(state: HomeUiState, onApply: (Profile) -> Unit) {
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.labelLargeEmphasized
  val labels = Profile.entries.map { stringResource(it.label) }
  val widest = with(LocalDensity.current) { labels.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp() }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val gap = ButtonGroupDefaults.ConnectedSpaceBetween
    val fits = (maxWidth - gap * (labels.size - 1)) / labels.size - PROFILE_PADDING * 2 >= widest + 1.dp
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
      Profile.entries.chunked(if (fits) labels.size else 2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
          row.forEachIndexed { index, profile ->
            val shapes = when (index) {
              0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
              row.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
              else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ProfileButton(state, profile, shapes, Modifier.weight(1f), onApply)
          }
        }
      }
    }
  }
}

private val PROFILE_PADDING = 6.dp

@Composable
private fun ProfileButton(state: HomeUiState, profile: Profile, shapes: ToggleButtonShapes, modifier: Modifier, onApply: (Profile) -> Unit) {
  val haptic = rememberHaptic()
  val active = state.selection.profile == profile && state.profileStatus != ProfileStatus.CLEARED
  val pending = state.engine.pendingProfile == profile
  ToggleButton(
    checked = active,
    onCheckedChange = {
      haptic(HapticFeedbackType.Confirm)
      onApply(profile)
    },
    shapes = shapes,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PROFILE_PADDING, vertical = 12.dp),
    modifier = modifier.heightIn(min = 88.dp).semantics { role = Role.RadioButton },
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (pending) BusyIndicator(color = LocalContentColor.current, size = 28.dp) else Icon(profile.icon, null, Modifier.size(26.dp))
      Text(
        stringResource(profile.label), maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = if (active) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun QuickAction(
  label: String,
  icon: ImageVector,
  shape: RoundedPolygon,
  container: Color,
  content: Color,
  modifier: Modifier,
  running: Boolean,
  onClick: () -> Unit,
) {
  val interaction = rememberInteraction()
  val haptic = rememberHaptic()
  Column(
    modifier.clip(MaterialTheme.shapes.medium)
      .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      }
      .padding(vertical = 8.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(Modifier.size(60.dp).pressScale(interaction, 0.88f).clip(rememberPolygonShape(shape)).background(container), contentAlignment = Alignment.Center) {
      if (running) BusyIndicator(color = content, size = 32.dp) else Icon(icon, null, tint = content, modifier = Modifier.size(26.dp))
    }
    VSpace(8.dp)
    Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
}
