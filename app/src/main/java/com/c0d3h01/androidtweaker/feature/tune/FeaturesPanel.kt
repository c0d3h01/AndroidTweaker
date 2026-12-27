package com.c0d3h01.androidtweaker.feature.tune

import android.os.Build
import com.c0d3h01.androidtweaker.ui.components.FeatureInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.domain.engine.ArtMode
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceChips
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
internal fun FeaturesPanel(state: TuneUiState, onPick: (PickerKind) -> Unit, model: TuneActions) {
  val f = state.features
  val busy = state.engine.busy
  fun on(feature: TuningFeature) = feature.available(state.mode) && !busy
  val rootBadge = stringResource(R.string.tuning_root_badge)
  val resources = LocalResources.current
  fun set(change: (TuningSettings) -> TuningSettings) = model.updateFeatures(change)
  fun charge(change: (ChargingSettings) -> ChargingSettings) = set { it.copy(charging = change(it.charging)) }
  var showArt by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var artMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ArtMode.PROFILE_GUIDED) }
  var includeSystem by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var confirmBloat by remember { mutableStateOf(false) }

  SectionHeader(stringResource(R.string.feat_charging)) {
    if (!state.mode.isRoot) StatusPill(rootBadge, MaterialTheme.colorScheme.tertiary)
    FeatureInfo(R.string.feat_charging, R.string.help_feat_charging)
  }
  RowGroup {
    ChipRow(stringResource(R.string.feat_charge_limit), stringResource(R.string.feat_charge_limit_desc)) {
      ChoiceChips(ChargingSettings.LIMIT_OPTIONS, f.charging.chargeLimit, { if (it == 0) resources.getString(R.string.off) else "$it%" }, { v -> charge { it.copy(chargeLimit = v) } }, enabled = on(TuningFeature.CHARGING))
    }
    RowDivider()
    SwitchRow(stringResource(R.string.feat_bypass), f.charging.chargeBypass, { v -> charge { it.copy(chargeBypass = v) } }, description = stringResource(R.string.feat_bypass_desc), icon = Icons.Rounded.Bolt, enabled = on(TuningFeature.CHARGING))
    RowDivider()
    ChipRow(stringResource(R.string.feat_fuse), stringResource(R.string.feat_fuse_desc)) {
      ChoiceChips(ChargingSettings.FUSE_OPTIONS, f.charging.tempFuse, { if (it == 0) resources.getString(R.string.off) else "$it °C" }, { v -> charge { it.copy(tempFuse = v) } }, enabled = on(TuningFeature.CHARGING))
    }
  }
  if (f.charging.active) when (state.charging) {
    ChargingStatus.IDLE -> Unit
    ChargingStatus.HOLDING -> StatusPill(stringResource(R.string.charging_holding), LocalSignals.current.good, dot = true)
    ChargingStatus.NO_ROOT -> StatusPill(stringResource(R.string.charging_no_root), LocalSignals.current.warn, dot = true)
    ChargingStatus.UNSUPPORTED -> StatusPill(stringResource(R.string.charging_unsupported), LocalSignals.current.bad, dot = true)
  }
  Caption(stringResource(R.string.feat_charging_note))

  SectionHeader(stringResource(R.string.feat_thermal)) {
    if (!state.mode.isRoot) StatusPill(rootBadge, MaterialTheme.colorScheme.tertiary)
    FeatureInfo(R.string.feat_thermal, R.string.help_feat_thermal)
  }
  RowGroup {
    SwitchRow(stringResource(R.string.feat_throttle), f.throttleOff, { v -> set { it.copy(throttleOff = v) } }, description = stringResource(R.string.feat_throttle_desc), icon = Icons.Rounded.Thermostat, enabled = on(TuningFeature.THERMAL))
    RowDivider()
    SwitchRow(stringResource(R.string.feat_gpu_lock), f.gpuLock, { v -> set { it.copy(gpuLock = v) } }, description = stringResource(R.string.feat_gpu_lock_desc), icon = Icons.Rounded.SportsEsports, enabled = on(TuningFeature.THERMAL))
  }

  SectionHeader(stringResource(R.string.feat_doze)) {
    FeatureInfo(R.string.feat_doze, R.string.help_feat_doze)
  }
  RowGroup {
    SwitchRow(stringResource(R.string.feat_force_doze), f.forceDoze, { v -> set { it.copy(forceDoze = v) } }, description = stringResource(R.string.feat_force_doze_desc), icon = Icons.Rounded.Bedtime, enabled = on(TuningFeature.POWER))
    RowDivider()
    SwitchRow(stringResource(R.string.feat_kill_bg), f.killBackground, { v -> set { it.copy(killBackground = v) } }, description = stringResource(R.string.feat_kill_bg_desc), icon = Icons.Rounded.Block, enabled = on(TuningFeature.POWER))
    RowDivider()
    SwitchRow(stringResource(R.string.feat_power_save), f.autoPowerSave, { v -> set { it.copy(autoPowerSave = v) } }, description = stringResource(R.string.feat_power_save_desc), icon = Icons.Rounded.PowerSettingsNew, enabled = on(TuningFeature.POWER))
    RowDivider()
    SwitchRow(stringResource(R.string.feat_data_saver), f.autoDataSaver, { v -> set { it.copy(autoDataSaver = v) } }, description = stringResource(R.string.feat_data_saver_desc), icon = Icons.Rounded.DataSaverOn, enabled = on(TuningFeature.POWER))
    RowDivider()
    NavRow(stringResource(R.string.picker_whitelist), value = pluralApps(f.dozeWhitelist.size), icon = Icons.Rounded.Apps, enabled = on(TuningFeature.POWER)) { onPick(PickerKind.WHITELIST) }
  }
  Caption(stringResource(R.string.feat_doze_note))

  SectionHeader(stringResource(R.string.feat_maintenance)) {
    FeatureInfo(R.string.feat_maintenance, R.string.help_feat_maintenance)
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    ActionTile(CleanTarget.RAM, Icons.Rounded.Memory, Modifier.weight(1f), !busy, state.engine.running) { model.run(EngineCommand.Clean(CleanTarget.RAM)) }
    ActionTile(CleanTarget.CACHE, Icons.Rounded.CleaningServices, Modifier.weight(1f), !busy, state.engine.running) { model.run(EngineCommand.Clean(CleanTarget.CACHE)) }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    ActionTile(CleanTarget.LOGS, Icons.Rounded.DeleteSweep, Modifier.weight(1f), !busy, state.engine.running) { model.run(EngineCommand.Clean(CleanTarget.LOGS)) }
    ActionTile(CleanTarget.ART, Icons.Rounded.SettingsBackupRestore, Modifier.weight(1f), !busy, state.engine.running) { showArt = true }
  }
  ActionTile(CleanTarget.TRIM, Icons.Rounded.Storage, Modifier.fillMaxWidth(), !busy, state.engine.running) { model.run(EngineCommand.Clean(CleanTarget.TRIM)) }
  RowGroup {
    SwitchRow(stringResource(R.string.feat_logging), f.disableLogs, { v -> set { it.copy(disableLogs = v) } }, description = listOfNotNull(stringResource(R.string.feat_logging_desc), rootBadge.takeIf { !state.mode.isRoot }).joinToString(" · "), icon = Icons.Rounded.BugReport, enabled = on(TuningFeature.LOGGING))
    RowDivider()
    ChipRow(stringResource(R.string.feat_phantom), stringResource(R.string.feat_phantom_desc)) {
      ChoiceChips(TuningSettings.PHANTOM_OPTIONS, f.phantomLimit, { if (it == 0) resources.getString(R.string.off) else "$it" }, { v -> set { it.copy(phantomLimit = v) } }, enabled = on(TuningFeature.MAINTENANCE))
    }
  }

  SectionHeader(stringResource(R.string.picker_bloat)) {
    FeatureInfo(R.string.picker_bloat, R.string.help_picker_bloat)
  }
  RowGroup {
    NavRow(stringResource(R.string.feat_bloat_pick), value = pluralApps(f.bloat.size), icon = Icons.Outlined.DeleteForever, enabled = on(TuningFeature.PACKAGES)) { onPick(PickerKind.BLOAT) }
    f.bloat.sorted().take(8).forEach { pkg ->
      RowDivider()
      Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(pkg, style = Readout.code, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { model.run(EngineCommand.Restore(pkg)) }, enabled = on(TuningFeature.PACKAGES)) {
          Icon(Icons.Rounded.Restore, stringResource(R.string.feat_restore_pkg, pkg), tint = MaterialTheme.colorScheme.primary)
        }
      }
    }
    if (f.bloat.size > 8) Caption(stringResource(R.string.feat_more, f.bloat.size - 8), Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
    if (f.bloat.isNotEmpty()) {
      OutlinedButton(
        onClick = { confirmBloat = true },
        enabled = on(TuningFeature.PACKAGES),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
      ) { Text(stringResource(R.string.feat_bloat_remove, f.bloat.size)) }
    }
  }

  SectionHeader(stringResource(R.string.feat_display)) {
    FeatureInfo(R.string.feat_display, R.string.help_feat_display)
  }
  RowGroup {
    ChipRow(stringResource(R.string.feat_resolution), null) {
      ChoiceChips(Resolution.entries, f.resolutionPreset, { resources.getString(it.label) }, { v -> set { it.copy(resolution = v.key) } }, enabled = on(TuningFeature.DISPLAY))
    }
    RowDivider()
    ChipRow(stringResource(R.string.feat_refresh), stringResource(R.string.feat_refresh_desc)) {
      ChoiceChips(TuningSettings.FPS_OPTIONS, f.peakFps, { if (it == 0) resources.getString(R.string.off) else "$it Hz" }, { v -> set { it.copy(peakFps = v) } }, enabled = on(TuningFeature.DISPLAY))
    }
    RowDivider()
    SwitchRow(stringResource(R.string.feat_double_tap), f.doubleTapWake, { v -> set { it.copy(doubleTapWake = v) } }, description = stringResource(R.string.feat_double_tap_desc), icon = Icons.Rounded.TouchApp, enabled = on(TuningFeature.DISPLAY))
  }

  SectionHeader(stringResource(R.string.feat_network)) {
    FeatureInfo(R.string.feat_network, R.string.help_feat_network)
  }
  RowGroup {
    SwitchRow(stringResource(R.string.feat_wifi_awake), f.wifiSleep, { v -> set { it.copy(wifiSleep = v) } }, description = stringResource(R.string.feat_wifi_awake_desc), icon = Icons.Rounded.Wifi, enabled = on(TuningFeature.NETWORK))
    RowDivider()
    SwitchRow(stringResource(R.string.feat_scan), f.scanAlways, { v -> set { it.copy(scanAlways = v) } }, description = stringResource(R.string.feat_scan_desc), icon = Icons.Rounded.WifiFind, enabled = on(TuningFeature.NETWORK))
  }

  // Game modes came with Android 12. Lists chosen before this check stay visible, so they can be emptied.
  val appModes = Build.VERSION.SDK_INT >= 31 || f.heavyApps.isNotEmpty() || f.lightApps.isNotEmpty()
  if (appModes) {
    SectionHeader(stringResource(R.string.feat_app_profiles)) {
      FeatureInfo(R.string.feat_app_profiles, R.string.help_feat_app_profiles)
    }
    RowGroup {
      NavRow(stringResource(R.string.picker_heavy), description = stringResource(R.string.feat_heavy_desc), value = pluralApps(f.heavyApps.size), icon = Icons.Rounded.SportsEsports, enabled = on(TuningFeature.PACKAGES)) { onPick(PickerKind.HEAVY) }
      RowDivider()
      NavRow(stringResource(R.string.picker_light), description = stringResource(R.string.feat_light_desc), value = pluralApps(f.lightApps.size), icon = Icons.Rounded.AutoStories, enabled = on(TuningFeature.PACKAGES)) { onPick(PickerKind.LIGHT) }
    }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    if (appModes) FilledTonalButton(onClick = { model.run(EngineCommand.Apps) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.feat_apps_apply)) }
    FilledTonalButton(onClick = { model.run(EngineCommand.Misc) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.feat_misc)) }
  }

  state.engine.artProgress?.let { art ->
    AppCard {
      Text(stringResource(R.string.clean_art), style = MaterialTheme.typography.titleMedium)
      Text(stringResource(R.string.art_progress, art.completed, art.pending, art.failed, art.total))
      art.packageName?.let { Caption(it) }
      if (state.engine.running is EngineCommand.CompileArt) TextButton(onClick = model::cancelCompile) { Text(stringResource(R.string.action_cancel)) }
      val result = state.engine.lastResult
      if (state.engine.running == null && state.engine.lastCommand is EngineCommand.CompileArt && result != null) {
        var details by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { details = !details }) { Text(stringResource(R.string.art_details)) }
        if (details) Caption(result.output.takeLast(6000).ifBlank { stringResource(R.string.art_no_packages) })
      }
    }
  }
  if (showArt) AlertDialog(
    onDismissRequest = { showArt = false },
    title = { Text(stringResource(R.string.clean_art)) },
    text = {
      Column {
        Caption(stringResource(R.string.art_description))
        ChoiceChips(ArtMode.entries, artMode, { mode ->
          resources.getString(when (mode) {
            ArtMode.PROFILE_GUIDED -> R.string.art_profile
            ArtMode.SPEED -> R.string.art_speed
            ArtMode.VERIFY -> R.string.art_verify
          })
        }, { artMode = it })
        SwitchRow(stringResource(R.string.art_system), includeSystem, { includeSystem = it })
      }
    },
    confirmButton = {
      TextButton(enabled = !busy, onClick = {
        showArt = false
        model.run(EngineCommand.CompileArt(artMode, includeSystem))
      }) { Text(stringResource(R.string.art_start)) }
    },
    dismissButton = { TextButton(onClick = { showArt = false }) { Text(stringResource(R.string.action_cancel)) } },
  )

  if (confirmBloat) {
    AlertDialog(
      onDismissRequest = { confirmBloat = false },
      icon = { Icon(Icons.Outlined.DeleteForever, null) },
      title = { Text(stringResource(R.string.feat_bloat_confirm, f.bloat.size)) },
      text = { Text(stringResource(R.string.feat_bloat_confirm_body)) },
      confirmButton = {
        TextButton(onClick = { confirmBloat = false; model.run(EngineCommand.Bloat) }) {
          Text(stringResource(R.string.feat_bloat_remove_short), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = { TextButton(onClick = { confirmBloat = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }
}

@Composable
internal fun pluralApps(count: Int) = androidx.compose.ui.res.pluralStringResource(R.plurals.apps_count, count, count)

@Composable
internal fun ChipRow(title: String, description: String?, chips: @Composable () -> Unit) {
  Column(Modifier.padding(vertical = 12.dp)) {
    Column(Modifier.padding(horizontal = 20.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    VSpace(10.dp)
    chips()
  }
}

@Composable
private fun ActionTile(target: CleanTarget, icon: ImageVector, modifier: Modifier, enabled: Boolean, running: EngineCommand?, onClick: () -> Unit) {
  val interaction = rememberInteraction()
  val active = running == EngineCommand.Clean(target)
  AppCard(
    modifier = modifier.pressScale(interaction).heightIn(min = 96.dp),
    onClick = if (enabled) onClick else null,
    container = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
  ) {
    Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, modifier = Modifier.size(24.dp))
    VSpace(10.dp)
    Text(stringResource(target.label), style = MaterialTheme.typography.titleSmall, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
    if (target.requiresRoot) Text(stringResource(R.string.tuning_root_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
