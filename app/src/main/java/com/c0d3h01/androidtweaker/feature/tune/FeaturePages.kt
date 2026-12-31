package com.c0d3h01.androidtweaker.feature.tune

import com.c0d3h01.androidtweaker.ui.components.justDone
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.engine.ArtMode
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.device.hottest
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.Ask
import com.c0d3h01.androidtweaker.ui.components.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.ChartHead
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.DotMeter
import com.c0d3h01.androidtweaker.ui.components.Foot
import com.c0d3h01.androidtweaker.ui.components.HelpSheet
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Lead
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.Note
import com.c0d3h01.androidtweaker.ui.components.Orbs
import com.c0d3h01.androidtweaker.ui.components.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.Page
import com.c0d3h01.androidtweaker.ui.components.PageTabs
import com.c0d3h01.androidtweaker.ui.components.PetalButton
import com.c0d3h01.androidtweaker.ui.components.Pill
import com.c0d3h01.androidtweaker.ui.components.RoundButton
import com.c0d3h01.androidtweaker.ui.components.Section
import com.c0d3h01.androidtweaker.ui.components.Sentence
import com.c0d3h01.androidtweaker.ui.components.SentenceScope
import com.c0d3h01.androidtweaker.ui.components.Sheet
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.Weight
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint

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
  var help by remember { mutableStateOf(false) }
  fun pick(kind: PickerKind) {
    picker = kind
    model.loadApps()
  }
  Page(
    // The flower of the battery stands on the first page, so it needs no other pattern.
    stringResource(category.label), onBack = onBack, glyph = category.shape.takeIf { category != FeatureCategory.CHARGING },
    actions = { RoundButton(Icons.Info, stringResource(R.string.help_page)) { help = true } },
  ) {
    if (if (category.needsRoot) !state.mode.isRoot else !state.mode.hasShell) item(key = "access") { AccessBanner(state.mode) }
    item(key = "page") {
      Column {
        when (category) {
          FeatureCategory.CHARGING -> Charging(state, model)
          FeatureCategory.HEAT -> Heat(state, model, onOpen)
          FeatureCategory.STANDBY -> Standby(state, model, ::pick)
          FeatureCategory.DISPLAY -> Display(state, model)
          FeatureCategory.NETWORK -> Network(state, model)
          FeatureCategory.APP_MODES -> AppModes(state, model, ::pick)
          FeatureCategory.REMOVE_APPS -> RemoveApps(state, apps, model, ::pick)
          FeatureCategory.MAINTENANCE -> Maintenance(state, model)
        }
      }
    }
  }
  if (help) HelpSheet(category.label, category.help) { help = false }
  picker?.let { kind ->
    AppPickerSheet(
      kind = kind, apps = apps, initial = kind.picked(state.features), icon = model::icon,
      onSave = { picked -> model.updateFeatures { kind.save(it, picked) } },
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
  val rooted = state.mode.isRoot
  val enabled = state.canUse(TuningFeature.CHARGING)
  fun set(change: (ChargingSettings) -> ChargingSettings) = model.updateFeatures { it.copy(charging = change(it.charging)) }

  BatteryFlower(
    state.reading?.level, state.selection.profile, Modifier.fillMaxWidth().padding(bottom = 22.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 330.dp),
    charging = state.reading?.isCharging == true, chargeLimit = charging.chargeLimit,
    onLimit = if (rooted) { limit -> set { it.copy(chargeLimit = limit) } } else null,
  )
  if (charging.active) {
    val paint = LocalPaint.current
    when (state.charging) {
      ChargingStatus.IDLE, ChargingStatus.HOLDING -> null
      ChargingStatus.NO_ROOT -> R.string.charging_no_root to paint.warn
      ChargingStatus.UNSUPPORTED -> R.string.charging_unsupported to paint.bad
    }?.let { (text, color) -> Pill(stringResource(text), color, Modifier.padding(bottom = 10.dp)) }
  }
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_stop_charging))
    LimitWord(charging.chargeLimit, enabled) { v -> set { it.copy(chargeLimit = v) } }
  }
  Sentence {
    words(stringResource(R.string.say_pause_above))
    FuseWord(state, model)
  }
  Sentence(small = true) {
    words(stringResource(R.string.say_plugged_in))
    switch(stringResource(R.string.say_rest), charging.chargeBypass, enabled = enabled) { v -> set { it.copy(chargeBypass = v) } }
  }
  Foot(stringResource(if (rooted) R.string.charging_foot else R.string.charging_foot_locked), Modifier.padding(top = 14.dp, bottom = PAGE_END))
}

/** The charge limit as a word, on Home and on the Charging page. */
@Composable
internal fun SentenceScope.LimitWord(limit: Int, enabled: Boolean, onSelect: (Int) -> Unit) =
  pick(ChargingSettings.LIMIT_OPTIONS.filter { it != 100 }, limit.takeIf { it != 100 } ?: 0, { if (it == 0) "100%" else "$it%" }, onSelect, enabled = enabled)

/** On the Charging and the Heat page. */
@Composable
private fun SentenceScope.FuseWord(state: TuneUiState, model: TuneActions) = pick(
  ChargingSettings.FUSE_OPTIONS, state.features.charging.tempFuse, { if (it == 0) stringResource(R.string.say_any_heat) else "$it °C" },
  { v -> model.updateFeatures { it.copy(charging = it.charging.copy(tempFuse = v)) } }, enabled = state.canUse(TuningFeature.CHARGING),
)

@Composable
private fun Heat(state: TuneUiState, model: TuneActions, onOpen: (Route) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.THERMAL)
  Orbs(
    listOf(
      stringResource(R.string.nav_battery) to state.reading?.tempC,
      stringResource(R.string.group_cpu) to state.thermal.hottest("CPU"),
      stringResource(R.string.group_gpu) to state.thermal.hottest("GPU"),
    ).map { (name, celsius) -> Triple(name, celsius, celsius?.let { "%.1f°".format(it) } ?: "—") },
  )
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_battery_mode_above))
    pick(
      AutoProfileSettings.THERMAL_OPTIONS, state.auto.thermalLimit, { if (it == 0) stringResource(R.string.auto_never) else "$it °C" },
      { v -> model.updateSmart { it.copy(thermalLimit = v) } }, enabled = state.mode.isRoot && state.auto.enabled,
    )
  }
  Sentence(gap = if (state.auto.enabled) 26.dp else 4.dp) {
    words(stringResource(R.string.say_pause_charging_above))
    FuseWord(state, model)
  }
  if (!state.auto.enabled) Foot(stringResource(R.string.heat_guard_needs_smart), Modifier.padding(bottom = 26.dp))
  Section(stringResource(R.string.heat_risky), action = stringResource(R.string.device_live_monitor), onAction = { onOpen(Route.Monitor) }) {
    SwitchRow(
      stringResource(R.string.feat_throttle), f.throttleOff, { v -> model.updateFeatures { it.copy(throttleOff = v) } },
      description = stringResource(R.string.feat_throttle_desc), enabled = enabled,
    )
    SwitchRow(
      stringResource(R.string.feat_gpu_lock), f.gpuLock, { v -> model.updateFeatures { it.copy(gpuLock = v) } },
      description = stringResource(if (f.gpuLock) R.string.feat_gpu_lock_on_desc else R.string.feat_gpu_lock_desc), enabled = enabled,
    )
  }
  if (f.throttleOff) Note(stringResource(R.string.warn_throttle), stringResource(R.string.warn_throttle_body))
  if (f.gpuLock) Note(stringResource(R.string.warn_gpu_lock), stringResource(R.string.warn_gpu_lock_body))
}

@Composable
private fun Standby(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.POWER)
  Sentence(gap = 0.dp) { words(stringResource(R.string.say_screen_off)) }
  Sentence {
    switch(stringResource(R.string.say_doze), f.forceDoze, enabled = enabled) { v -> model.updateFeatures { it.copy(forceDoze = v) } }
    switch(stringResource(R.string.say_kill), f.killBackground, enabled = enabled) { v -> model.updateFeatures { it.copy(killBackground = v) } }
    switch(stringResource(R.string.say_saver), f.autoPowerSave, enabled = enabled) { v -> model.updateFeatures { it.copy(autoPowerSave = v) } }
    switch(stringResource(R.string.say_data), f.autoDataSaver, enabled = enabled) { v -> model.updateFeatures { it.copy(autoDataSaver = v) } }
  }
  Sentence {
    words(stringResource(R.string.say_always_keep))
    petal(pluralApps(f.dozeWhitelist.size), enabled = enabled) { onPick(PickerKind.WHITELIST) }
    words(stringResource(R.string.say_awake))
  }
  Foot(stringResource(R.string.standby_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
private fun Display(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.DISPLAY)
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_refresh))
    pick(
      TuningSettings.FPS_OPTIONS, f.peakFps, { if (it == 0) stringResource(R.string.say_normal_speed) else stringResource(R.string.app_rule_hz, it) },
      { v -> model.updateFeatures { it.copy(peakFps = v) } }, enabled = enabled,
    )
  }
  Sentence {
    words(stringResource(R.string.say_in))
    pick(Resolution.entries, f.resolutionPreset, { stringResource(it.label) }, { v -> model.updateFeatures { it.copy(resolution = v.key) } }, enabled = enabled)
    words(stringResource(R.string.say_resolution))
  }
  Sentence { switch(stringResource(R.string.say_double_tap), f.doubleTapWake, enabled = enabled) { v -> model.updateFeatures { it.copy(doubleTapWake = v) } } }
  Foot(stringResource(R.string.display_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
private fun Network(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.NETWORK)
  Sentence(gap = 0.dp) { switch(stringResource(R.string.say_wifi), f.wifiSleep, enabled = enabled) { v -> model.updateFeatures { it.copy(wifiSleep = v) } } }
  Sentence { words(stringResource(R.string.say_wifi_when)) }
  Sentence {
    switch(stringResource(R.string.say_scan), f.scanAlways, enabled = enabled) { v -> model.updateFeatures { it.copy(scanAlways = v) } }
    words(stringResource(R.string.say_scan_what))
  }
  Foot(stringResource(R.string.network_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
private fun AppModes(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val enabled = state.canUse(TuningFeature.PACKAGES)
  Section {
    AppsRow(PickerKind.HEAVY, state.features, stringResource(R.string.feat_heavy_desc), enabled, onPick)
    AppsRow(PickerKind.LIGHT, state.features, stringResource(R.string.feat_light_desc), enabled, onPick)
  }
  Section { CommandRow(stringResource(R.string.feat_apps_apply), EngineCommand.Apps, state, model) }
}

@Composable
private fun RemoveApps(state: TuneUiState, apps: List<InstalledApp>?, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val bloat = state.features.bloat
  val enabled = state.canUse(TuningFeature.PACKAGES)
  var confirm by remember { mutableStateOf(false) }
  androidx.compose.runtime.LaunchedEffect(Unit) { if (bloat.isNotEmpty()) model.loadApps() }
  Section(foot = stringResource(R.string.feat_bloat_note)) {
    NavRow(stringResource(R.string.feat_bloat_pick), value = pluralApps(bloat.size), enabled = enabled) { onPick(PickerKind.BLOAT) }
  }
  if (bloat.isNotEmpty()) {
    Section(stringResource(R.string.feat_selected)) {
      val names = remember(apps) { apps.orEmpty().associate { it.packageName to it.label } }
      bloat.sorted().forEach { name ->
        AppRow(name, names[name] ?: name, model::icon, name.takeIf { names[name] != null }) {
          RoundButton(Icons.Undo, stringResource(R.string.feat_restore_pkg, names[name] ?: name), enabled = enabled) { model.run(EngineCommand.Restore(name)) }
        }
      }
    }
    PetalButton(stringResource(R.string.feat_bloat_remove, pluralApps(bloat.size)), Modifier.padding(bottom = 26.dp), Weight.DANGER, enabled = enabled) { confirm = true }
  }
  if (confirm) Ask(stringResource(R.string.feat_bloat_confirm, pluralApps(bloat.size)), stringResource(R.string.feat_bloat_confirm_body), { confirm = false }) { close ->
    PetalButton(stringResource(R.string.feat_bloat_remove_short), weight = Weight.SOLID_DANGER, height = 50.dp) { close { model.run(EngineCommand.Bloat) } }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
  }
}

@Composable
private fun Maintenance(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val running = state.engine.running
  val rootNote = stringResource(R.string.needs_root).takeIf { !state.mode.isRoot }
  var recompile by rememberSaveable { mutableStateOf(false) }
  Section(stringResource(R.string.clean_title)) {
    CommandRow(stringResource(CleanTarget.RAM.label), EngineCommand.Clean(CleanTarget.RAM), state, model)
    CommandRow(stringResource(CleanTarget.CACHE.label), EngineCommand.Clean(CleanTarget.CACHE), state, model)
    CommandRow(stringResource(R.string.home_doze_now), EngineCommand.DozeNow, state, model, stringResource(R.string.clean_doze_desc))
    listOf(CleanTarget.LOGS, CleanTarget.TRIM).forEach { target ->
      CommandRow(stringResource(target.label), EngineCommand.Clean(target), state, model, rootNote.takeIf { target.requiresRoot }, enabled = !target.requiresRoot || state.mode.isRoot || !state.mode.hasShell)
    }
  }
  state.engine.artProgress?.let { art ->
    var details by rememberSaveable { mutableStateOf(false) }
    val done = art.completed + art.failed
    Section {
      ChartHead(stringResource(R.string.clean_art), stringResource(R.string.art_count, done, art.total))
      DotMeter(if (art.total == 0) 0f else done.toFloat() / art.total)
      Foot(if (running is EngineCommand.CompileArt && art.packageName != null) art.packageName!! else stringResource(R.string.art_progress, art.completed, art.failed), Modifier.padding(top = 4.dp, bottom = 6.dp))
      if (running is EngineCommand.CompileArt) ActionRow(stringResource(R.string.action_cancel), danger = true, onClick = model::cancelCompile)
      val result = state.engine.lastResult
      if (running == null && state.engine.lastCommand is EngineCommand.CompileArt && result != null) {
        ActionRow(stringResource(R.string.art_details)) { details = true }
        if (details) Sheet(stringResource(R.string.clean_art), { details = false }) { EngineWords(result.output) }
      }
    }
  }
  Section(stringResource(R.string.clean_run)) {
    ActionRow(stringResource(R.string.clean_recompile), running = running is EngineCommand.CompileArt, enabled = !state.engine.busy) { recompile = true }
    CommandRow(stringResource(R.string.home_reapply_features), EngineCommand.Feature, state, model, stringResource(R.string.feat_reapply_desc))
    CommandRow(stringResource(R.string.feat_misc), EngineCommand.Misc, state, model)
  }
  // Android 12L brought the controls for low memory.
  val lowMemory = Build.VERSION.SDK_INT >= 32
  Section(stringResource(R.string.clean_background), foot = if (lowMemory) stringResource(R.string.feat_low_memory_note) else null) {
    SwitchRow(
      stringResource(R.string.feat_logging), f.disableLogs, { v -> model.updateFeatures { it.copy(disableLogs = v) } },
      description = listOfNotNull(stringResource(R.string.feat_logging_desc), rootNote).joinToString(". "), enabled = state.canUse(TuningFeature.LOGGING),
    )
    if (lowMemory) {
      ChoiceRow(
        stringResource(R.string.feat_low_memory), LowMemory.entries, LowMemory.fromKey(f.lowMemory), { stringResource(it.label) },
        { v -> model.updateFeatures { it.copy(lowMemory = v.key) } }, enabled = state.canUse(TuningFeature.MAINTENANCE),
      )
    }
    ChoiceRow(
      stringResource(R.string.feat_phantom), TuningSettings.PHANTOM_OPTIONS, f.phantomLimit,
      { if (it == 0) stringResource(R.string.off) else "$it" }, { v -> model.updateFeatures { it.copy(phantomLimit = v) } },
      description = stringResource(R.string.feat_phantom_desc), enabled = state.canUse(TuningFeature.MAINTENANCE),
    )
  }
  if (recompile) RecompileSheet({ recompile = false }) { mode, system -> model.run(EngineCommand.CompileArt(mode, system)) }
}

@Composable
private fun RecompileSheet(onDismiss: () -> Unit, onStart: (ArtMode, Boolean) -> Unit) {
  var mode by rememberSaveable { mutableStateOf(ArtMode.PROFILE_GUIDED) }
  var includeSystem by rememberSaveable { mutableStateOf(false) }
  Sheet(
    stringResource(R.string.clean_art), onDismiss,
    foot = { PetalButton(stringResource(R.string.art_start)) { close { onStart(mode, includeSystem) } } },
  ) {
    Lead(stringResource(R.string.art_description))
    PageTabs(ArtMode.entries.map { stringResource(it.label) }, mode.ordinal) { mode = ArtMode.entries[it] }
    SwitchRow(stringResource(R.string.art_system), includeSystem, { includeSystem = it })
  }
}

private val ArtMode.label: Int
  get() = when (this) {
    ArtMode.PROFILE_GUIDED -> R.string.art_profile
    ArtMode.SPEED -> R.string.art_speed
    ArtMode.VERIFY -> R.string.art_verify
  }

/** Runs one engine command. Stays tappable without a shell: the refusal then offers to connect. */
@Composable
private fun CommandRow(title: String, command: EngineCommand, state: TuneUiState, model: TuneActions, description: String? = null, enabled: Boolean = true) =
  ActionRow(title, running = state.engine.running == command, done = state.engine.justDone(command), enabled = enabled && !state.engine.busy, description = description) { model.run(command) }

@Composable
private fun AppsRow(kind: PickerKind, features: TuningSettings, description: String?, enabled: Boolean, onPick: (PickerKind) -> Unit) {
  NavRow(stringResource(kind.title), description = description, value = pluralApps(kind.picked(features).size), enabled = enabled) { onPick(kind) }
}

@Composable
internal fun pluralApps(count: Int) = pluralStringResource(R.plurals.apps_count, count, count)
