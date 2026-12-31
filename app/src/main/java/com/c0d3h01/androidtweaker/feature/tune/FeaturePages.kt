package com.c0d3h01.androidtweaker.feature.tune

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.AccessAction
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.hottest
import com.c0d3h01.androidtweaker.domain.engine.ArtMode
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceList
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.FeatureInfo
import com.c0d3h01.androidtweaker.ui.components.HeaderAction
import com.c0d3h01.androidtweaker.ui.components.LevelReadout
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Stat
import com.c0d3h01.androidtweaker.ui.components.StatGroup
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.TickBar
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.components.WarningNote
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
fun FeatureScreen(category: FeatureCategory, onBack: () -> Unit, onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val live = remember(model, category) { model.live(category) }
  val state by live.collectAsStateWithLifecycle(remember(model, category) { model.state.value })
  val apps by model.apps.collectAsStateWithLifecycle()
  FeatureContent(category, state, apps, model, onBack, onOpen)
}

@Composable
fun FeatureContent(
  category: FeatureCategory,
  state: TuneUiState,
  apps: List<InstalledApp>?,
  model: TuneActions,
  onBack: () -> Unit,
  onOpen: (Route) -> Unit,
) {
  // Not saved: a restored picker would have no apps and an empty choice, which Save would store.
  var picker by remember { mutableStateOf<PickerKind?>(null) }
  fun pick(kind: PickerKind) {
    picker = kind
    model.loadApps()
  }
  ScreenScaffold(
    stringResource(category.label), onBack = onBack,
    actions = {
      FeatureInfo(category.label, category.help)
      AccessAction(state.mode)
    },
  ) {
    if (if (category.needsRoot) !state.mode.isRoot else !state.mode.hasShell) item(key = "access") { AccessBanner(state.mode) }
    item(key = "page") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (category) {
          FeatureCategory.CHARGING -> Charging(state, model)
          FeatureCategory.HEAT -> Heat(state, model, onOpen)
          FeatureCategory.STANDBY -> Standby(state, model, ::pick)
          FeatureCategory.DISPLAY -> Display(state, model)
          FeatureCategory.NETWORK -> Network(state, model)
          FeatureCategory.APP_MODES -> AppModes(state, model, ::pick)
          FeatureCategory.REMOVE_APPS -> RemoveApps(state, model, ::pick)
          FeatureCategory.MAINTENANCE -> Maintenance(state, model)
        }
      }
    }
  }
  picker?.let { kind ->
    AppPickerSheet(
      kind = kind, apps = apps, initial = kind.picked(state.features), icon = model::icon,
      onSave = { picked ->
        model.updateFeatures { kind.save(it, picked) }
        picker = null
      },
      onDismiss = { picker = null },
    )
  }
}

private fun PickerKind.picked(f: TuningSettings): Set<String> = when (this) {
  PickerKind.HEAVY -> f.heavyApps
  PickerKind.LIGHT -> f.lightApps
  PickerKind.WHITELIST -> f.dozeWhitelist
  PickerKind.BLOAT -> f.bloat
}

private fun PickerKind.save(f: TuningSettings, picked: Set<String>): TuningSettings = when (this) {
  PickerKind.HEAVY -> f.copy(heavyApps = picked)
  PickerKind.LIGHT -> f.copy(lightApps = picked)
  PickerKind.WHITELIST -> f.copy(dozeWhitelist = picked)
  PickerKind.BLOAT -> f.copy(bloat = picked)
}

private fun TuneUiState.canUse(feature: TuningFeature) = feature.available(mode) && !engine.busy

@Composable
private fun Charging(state: TuneUiState, model: TuneActions) {
  val charging = state.features.charging
  val enabled = state.canUse(TuningFeature.CHARGING)
  val resources = LocalResources.current
  fun set(change: (ChargingSettings) -> ChargingSettings) = model.updateFeatures { it.copy(charging = change(it.charging)) }
  val limit = charging.chargeLimit.takeIf { it != 0 }

  AppCard {
    LevelReadout(
      state.reading?.level, state.reading?.let { stringResource(it.statusLabel) }.orEmpty(),
      detail = limit?.let { stringResource(R.string.charging_will_stop, it) },
    )
    VSpace(12.dp)
    TickBar(state.reading?.level?.let { it / 100f }, marker = limit?.let { it / 100f })
  }
  if (charging.active) when (state.charging) {
    ChargingStatus.IDLE -> Unit
    ChargingStatus.HOLDING -> StatusPill(stringResource(R.string.charging_holding), LocalSignals.current.good, dot = true)
    ChargingStatus.NO_ROOT -> StatusPill(stringResource(R.string.charging_no_root), LocalSignals.current.warn, dot = true)
    ChargingStatus.UNSUPPORTED -> StatusPill(stringResource(R.string.charging_unsupported), LocalSignals.current.bad, dot = true)
  }
  SectionHeader(stringResource(R.string.tune_limits))
  RowGroup {
    ChoiceRow(
      stringResource(R.string.feat_charge_limit), ChargingSettings.LIMIT_OPTIONS, charging.chargeLimit,
      { if (it == 0) resources.getString(R.string.off) else "$it%" }, { v -> set { it.copy(chargeLimit = v) } },
      description = stringResource(R.string.feat_charge_limit_desc), sheetNote = stringResource(R.string.feat_charge_limit_note), enabled = enabled,
    )
    RowDivider()
    FuseRow(state, model)
  }
  SectionHeader(stringResource(R.string.charging_source))
  RowGroup {
    SwitchRow(
      stringResource(R.string.feat_bypass), charging.chargeBypass, { v -> set { it.copy(chargeBypass = v) } },
      description = stringResource(R.string.feat_bypass_desc), enabled = enabled,
    )
  }
  Caption(stringResource(R.string.feat_charging_note))
}

/** On the Charging and the Heat page. */
@Composable
private fun FuseRow(state: TuneUiState, model: TuneActions) {
  val resources = LocalResources.current
  ChoiceRow(
    stringResource(R.string.feat_fuse), ChargingSettings.FUSE_OPTIONS, state.features.charging.tempFuse,
    { if (it == 0) resources.getString(R.string.off) else "$it °C" },
    { v -> model.updateFeatures { it.copy(charging = it.charging.copy(tempFuse = v)) } },
    description = stringResource(R.string.feat_fuse_desc), enabled = state.canUse(TuningFeature.CHARGING),
  )
}

@Composable
private fun Heat(state: TuneUiState, model: TuneActions, onOpen: (Route) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.THERMAL)
  val resources = LocalResources.current
  RowGroup {
    SwitchRow(
      stringResource(R.string.feat_throttle), f.throttleOff, { v -> model.updateFeatures { it.copy(throttleOff = v) } },
      description = stringResource(R.string.feat_throttle_desc), enabled = enabled,
    )
    RowDivider()
    SwitchRow(
      stringResource(R.string.feat_gpu_lock), f.gpuLock, { v -> model.updateFeatures { it.copy(gpuLock = v) } },
      description = stringResource(if (f.gpuLock) R.string.feat_gpu_lock_on_desc else R.string.feat_gpu_lock_desc), enabled = enabled,
    )
  }
  if (f.throttleOff) WarningNote(stringResource(R.string.warn_throttle), stringResource(R.string.warn_throttle_body))
  if (f.gpuLock) WarningNote(stringResource(R.string.warn_gpu_lock), stringResource(R.string.warn_gpu_lock_body))

  SectionHeader(stringResource(R.string.auto_status_title)) { HeaderAction(stringResource(R.string.device_live_monitor)) { onOpen(Route.Monitor) } }
  StatGroup(
    listOf(
      Stat(stringResource(R.string.nav_battery), formatTemp(state.reading?.tempC)),
      Stat(stringResource(R.string.group_cpu), formatTemp(state.thermal.hottest("CPU"))),
      Stat(stringResource(R.string.group_gpu), formatTemp(state.thermal.hottest("GPU"))),
    ),
  )

  SectionHeader(stringResource(R.string.heat_protection))
  RowGroup {
    ChoiceRow(
      stringResource(R.string.auto_thermal), AutoProfileSettings.THERMAL_OPTIONS, state.auto.thermalLimit,
      { if (it == 0) resources.getString(R.string.off) else "$it °C" }, { v -> model.updateSmart { it.copy(thermalLimit = v) } },
      description = stringResource(if (state.auto.enabled) R.string.heat_guard_desc else R.string.heat_guard_needs_smart),
      sheetNote = stringResource(R.string.auto_thermal_desc), enabled = state.mode.isRoot && state.auto.enabled,
    )
    RowDivider()
    FuseRow(state, model)
  }
}

@Composable
private fun Standby(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.POWER)
  RowGroup {
    SwitchRow(stringResource(R.string.feat_force_doze), f.forceDoze, { v -> model.updateFeatures { it.copy(forceDoze = v) } }, description = stringResource(R.string.feat_force_doze_desc), enabled = enabled)
    RowDivider()
    SwitchRow(stringResource(R.string.feat_kill_bg), f.killBackground, { v -> model.updateFeatures { it.copy(killBackground = v) } }, description = stringResource(R.string.feat_kill_bg_desc), enabled = enabled)
    RowDivider()
    SwitchRow(stringResource(R.string.feat_power_save), f.autoPowerSave, { v -> model.updateFeatures { it.copy(autoPowerSave = v) } }, description = stringResource(R.string.feat_power_save_desc), enabled = enabled)
    RowDivider()
    SwitchRow(stringResource(R.string.feat_data_saver), f.autoDataSaver, { v -> model.updateFeatures { it.copy(autoDataSaver = v) } }, description = stringResource(R.string.feat_data_saver_desc), enabled = enabled)
    RowDivider()
    AppsRow(PickerKind.WHITELIST, f, null, enabled, onPick)
    RowDivider()
    CommandRow(stringResource(R.string.home_doze_now), EngineCommand.DozeNow, state, model)
  }
  Caption(stringResource(R.string.feat_doze_note))
}

@Composable
private fun Display(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.DISPLAY)
  val resources = LocalResources.current
  RowGroup {
    ChoiceRow(
      stringResource(R.string.feat_refresh), TuningSettings.FPS_OPTIONS, f.peakFps,
      { if (it == 0) resources.getString(R.string.off) else resources.getString(R.string.app_rule_hz, it) }, { v -> model.updateFeatures { it.copy(peakFps = v) } },
      description = stringResource(R.string.feat_refresh_desc), enabled = enabled,
    )
    RowDivider()
    ChoiceRow(
      stringResource(R.string.feat_resolution), Resolution.entries, f.resolutionPreset, { resources.getString(it.label) },
      { v -> model.updateFeatures { it.copy(resolution = v.key) } }, enabled = enabled,
    )
    RowDivider()
    SwitchRow(stringResource(R.string.feat_double_tap), f.doubleTapWake, { v -> model.updateFeatures { it.copy(doubleTapWake = v) } }, description = stringResource(R.string.feat_double_tap_desc), enabled = enabled)
  }
}

@Composable
private fun Network(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.NETWORK)
  RowGroup {
    SwitchRow(stringResource(R.string.feat_wifi_awake), f.wifiSleep, { v -> model.updateFeatures { it.copy(wifiSleep = v) } }, description = stringResource(R.string.feat_wifi_awake_desc), enabled = enabled)
    RowDivider()
    SwitchRow(stringResource(R.string.feat_scan), f.scanAlways, { v -> model.updateFeatures { it.copy(scanAlways = v) } }, description = stringResource(R.string.feat_scan_desc), enabled = enabled)
  }
}

@Composable
private fun AppModes(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val enabled = state.canUse(TuningFeature.PACKAGES)
  RowGroup {
    AppsRow(PickerKind.HEAVY, state.features, stringResource(R.string.feat_heavy_desc), enabled, onPick)
    RowDivider()
    AppsRow(PickerKind.LIGHT, state.features, stringResource(R.string.feat_light_desc), enabled, onPick)
  }
  RowGroup { CommandRow(stringResource(R.string.feat_apps_apply), EngineCommand.Apps, state, model) }
}

@Composable
private fun RemoveApps(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val bloat = state.features.bloat
  val enabled = state.canUse(TuningFeature.PACKAGES)
  var confirm by remember { mutableStateOf(false) }
  RowGroup {
    NavRow(stringResource(R.string.feat_bloat_pick), value = pluralApps(bloat.size), accent = bloat.isNotEmpty(), enabled = enabled) { onPick(PickerKind.BLOAT) }
    bloat.sorted().take(8).forEach { pkg ->
      RowDivider()
      Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(pkg, style = Readout.code, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { model.run(EngineCommand.Restore(pkg)) }, enabled = enabled) {
          Icon(Icons.Rounded.Restore, stringResource(R.string.feat_restore_pkg, pkg), tint = MaterialTheme.colorScheme.primary)
        }
      }
    }
  }
  if (bloat.size > 8) Caption(stringResource(R.string.feat_more, bloat.size - 8))
  if (bloat.isNotEmpty()) {
    OutlinedButton(onClick = { confirm = true }, enabled = enabled, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.feat_bloat_remove, bloat.size))
    }
  }
  if (confirm) AlertDialog(
    onDismissRequest = { confirm = false },
    icon = { Icon(Icons.Outlined.DeleteForever, null) },
    title = { Text(stringResource(R.string.feat_bloat_confirm, bloat.size)) },
    text = { Text(stringResource(R.string.feat_bloat_confirm_body)) },
    confirmButton = {
      TextButton(onClick = { confirm = false; model.run(EngineCommand.Bloat) }) {
        Text(stringResource(R.string.feat_bloat_remove_short), color = MaterialTheme.colorScheme.error)
      }
    },
    dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
  )
}

@Composable
private fun Maintenance(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val resources = LocalResources.current
  val running = state.engine.running
  val rootNote = stringResource(R.string.needs_root).takeIf { !state.mode.isRoot }
  var recompile by rememberSaveable { mutableStateOf(false) }
  RowGroup {
    listOf(CleanTarget.RAM, CleanTarget.CACHE, CleanTarget.LOGS, CleanTarget.TRIM).forEach { target ->
      CommandRow(stringResource(target.label), EngineCommand.Clean(target), state, model, rootNote.takeIf { target.requiresRoot })
      RowDivider()
    }
    ActionRow(stringResource(CleanTarget.ART.label), running = running is EngineCommand.CompileArt, enabled = !state.engine.busy) { recompile = true }
    RowDivider()
    CommandRow(stringResource(R.string.home_reapply_features), EngineCommand.Feature, state, model, stringResource(R.string.feat_reapply_desc))
    RowDivider()
    CommandRow(stringResource(R.string.feat_misc), EngineCommand.Misc, state, model)
  }
  state.engine.artProgress?.let { art ->
    AppCard {
      Text(stringResource(R.string.clean_art), style = MaterialTheme.typography.titleMedium)
      Text(stringResource(R.string.art_progress, art.completed, art.pending, art.failed, art.total), style = MaterialTheme.typography.bodyMedium)
      art.packageName?.let { Caption(it) }
      if (running is EngineCommand.CompileArt) TextButton(onClick = model::cancelCompile) { Text(stringResource(R.string.action_cancel)) }
      val result = state.engine.lastResult
      if (running == null && state.engine.lastCommand is EngineCommand.CompileArt && result != null) {
        var details by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { details = !details }) { Text(stringResource(R.string.art_details)) }
        if (details) Caption(result.output.takeLast(6000).ifBlank { stringResource(R.string.art_no_packages) })
      }
    }
  }
  RowGroup {
    SwitchRow(
      stringResource(R.string.feat_logging), f.disableLogs, { v -> model.updateFeatures { it.copy(disableLogs = v) } },
      description = listOfNotNull(stringResource(R.string.feat_logging_desc), rootNote).joinToString(". "), enabled = state.canUse(TuningFeature.LOGGING),
    )
    // Android 12L brought the controls for it.
    if (Build.VERSION.SDK_INT >= 32) {
      RowDivider()
      ChoiceRow(
        stringResource(R.string.feat_low_memory), LowMemory.entries, LowMemory.fromKey(f.lowMemory), { resources.getString(it.label) },
        { v -> model.updateFeatures { it.copy(lowMemory = v.key) } },
        description = stringResource(R.string.feat_low_memory_desc), sheetNote = stringResource(R.string.feat_low_memory_note),
        enabled = state.canUse(TuningFeature.MAINTENANCE),
      )
    }
    RowDivider()
    ChoiceRow(
      stringResource(R.string.feat_phantom), TuningSettings.PHANTOM_OPTIONS, f.phantomLimit,
      { if (it == 0) resources.getString(R.string.off) else "$it" }, { v -> model.updateFeatures { it.copy(phantomLimit = v) } },
      description = stringResource(R.string.feat_phantom_desc), enabled = state.canUse(TuningFeature.MAINTENANCE),
    )
  }
  if (recompile) RecompileDialog(onDismiss = { recompile = false }) { mode, system ->
    recompile = false
    model.run(EngineCommand.CompileArt(mode, system))
  }
}

@Composable
private fun RecompileDialog(onDismiss: () -> Unit, onStart: (ArtMode, Boolean) -> Unit) {
  val resources = LocalResources.current
  var mode by rememberSaveable { mutableStateOf(ArtMode.PROFILE_GUIDED) }
  var includeSystem by rememberSaveable { mutableStateOf(false) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.clean_art)) },
    text = {
      Column {
        Caption(stringResource(R.string.art_description))
        SwitchRow(stringResource(R.string.art_system), includeSystem, { includeSystem = it })
        ChoiceList(ArtMode.entries, mode, {
          resources.getString(
            when (it) {
              ArtMode.PROFILE_GUIDED -> R.string.art_profile
              ArtMode.SPEED -> R.string.art_speed
              ArtMode.VERIFY -> R.string.art_verify
            },
          )
        }, { mode = it })
      }
    },
    confirmButton = { TextButton(onClick = { onStart(mode, includeSystem) }) { Text(stringResource(R.string.art_start)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
  )
}

/** Runs one engine command. Stays tappable without a shell: the refusal then offers to connect. */
@Composable
private fun CommandRow(title: String, command: EngineCommand, state: TuneUiState, model: TuneActions, description: String? = null) =
  ActionRow(title, running = state.engine.running == command, enabled = !state.engine.busy, description = description) { model.run(command) }

@Composable
private fun AppsRow(kind: PickerKind, features: TuningSettings, description: String?, enabled: Boolean, onPick: (PickerKind) -> Unit) {
  val count = kind.picked(features).size
  NavRow(stringResource(kind.title), description = description, value = pluralApps(count), accent = count > 0, enabled = enabled) { onPick(kind) }
}

@Composable
internal fun pluralApps(count: Int) = pluralStringResource(R.plurals.apps_count, count, count)
