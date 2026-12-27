package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfilePreset
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.BottomActionBar
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceChips
import com.c0d3h01.androidtweaker.ui.components.FeatureInfo
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SegmentedControl
import com.c0d3h01.androidtweaker.ui.components.ShapedIcon
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.rememberMorphShape
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.tagline
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Motion

internal val Profile.icon: ImageVector
  get() = when (this) {
    Profile.BATTERY -> Icons.Rounded.EnergySavingsLeaf
    Profile.BALANCED -> Icons.Rounded.Balance
    Profile.PERFORMANCE -> Icons.Rounded.RocketLaunch
    Profile.GAMING -> Icons.Rounded.SportsEsports
  }

@Composable
fun TuneScreen(initialTab: Int, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val apps by model.apps.collectAsStateWithLifecycle()
  TuneContent(state, apps, initialTab, model)
}

@Composable
fun TuneContent(state: TuneUiState, apps: List<com.c0d3h01.androidtweaker.core.platform.InstalledApp>?, initialTab: Int, model: TuneActions) {
  var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
  var selected by rememberSaveable { mutableStateOf<Profile?>(null) }
  val profile = selected ?: state.selection.profile ?: Profile.BALANCED
  var picker by remember { mutableStateOf<PickerKind?>(null) }
  var appRules by rememberSaveable { mutableStateOf(false) }
  val haptic = rememberHaptic()
  val canProfile = TuningFeature.PROFILES.available(state.mode) && !state.engine.busy
  val applying = state.engine.pendingProfile == profile

  ScreenScaffold(
    title = stringResource(R.string.nav_tune),
    subtitle = stringResource(state.mode.label),
    bottomAction = {
      AnimatedVisibility(tab == 0, enter = scaleIn(Motion.bouncy()) + fadeIn(), exit = scaleOut() + fadeOut()) {
        BottomActionBar {
          val interaction = rememberInteraction()
          Button(
            onClick = {
              haptic(HapticFeedbackType.Confirm)
              model.apply(profile)
            },
            shape = MaterialTheme.shapes.large,
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).pressScale(interaction),
          ) {
            if (applying) BusyIndicator(color = MaterialTheme.colorScheme.onPrimary, size = 28.dp)
            else Icon(if (state.mode.isRoot) Icons.Rounded.PlayArrow else Icons.Rounded.Lock, null)
            Text(
              stringResource(if (state.statusOf(profile) == ProfileStatus.EDITED) R.string.tune_apply_changes else R.string.tune_apply, stringResource(profile.label)),
              Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMediumEmphasized,
            )
          }
        }
      }
    },
  ) {
    if (!state.mode.isRoot) item(key = "access") { AccessBanner(state.mode) }
    item(key = "tabs") {
      SegmentedControl(
        listOf(stringResource(R.string.tune_tab_profiles), stringResource(R.string.tune_tab_features), stringResource(R.string.tune_tab_auto)),
        tab, { tab = it },
      )
    }
    item(key = "content") {
      AnimatedContent(
        tab,
        transitionSpec = {
          val forward = targetState > initialState
          (slideInHorizontally(Motion.offset) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(Motion.effects()))
            .togetherWith(slideOutHorizontally(Motion.offset) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(Motion.effects()))
        },
        label = "tuneTab",
      ) { current ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          val pick = { kind: PickerKind -> picker = kind; model.loadApps() }
          when (current) {
            0 -> ProfilesPanel(state, profile, canProfile, onSelect = { selected = it }, model = model)
            1 -> FeaturesPanel(state, onPick = pick, model = model)
            else -> AutoPanel(state, onAppRules = { appRules = true; model.loadApps() }, model = model)
          }
        }
      }
    }
  }

  if (appRules) {
    ModalBottomSheet(
      onDismissRequest = { appRules = false },
      sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
      AppRulesContent(
        rules = state.auto.apps, apps = apps, icon = model::icon,
        onChange = { name, rule -> model.updateSmart { it.withApp(name, rule) } },
      )
    }
  }

  picker?.let { kind ->
    val f = state.features
    AppPickerSheet(
      kind = kind,
      apps = apps,
      initial = when (kind) {
        PickerKind.HEAVY -> f.heavyApps
        PickerKind.LIGHT -> f.lightApps
        PickerKind.WHITELIST -> f.dozeWhitelist
        PickerKind.BLOAT -> f.bloat
      },
      icon = model::icon,
      onSave = { picked ->
        model.updateFeatures {
          when (kind) {
            PickerKind.HEAVY -> it.copy(heavyApps = picked)
            PickerKind.LIGHT -> it.copy(lightApps = picked)
            PickerKind.WHITELIST -> it.copy(dozeWhitelist = picked)
            PickerKind.BLOAT -> it.copy(bloat = picked)
          }
        }
        picker = null
      },
      onDismiss = { picker = null },
    )
  }
}

@Composable
internal fun AccessBanner(mode: AccessMode) {
  val show = LocalShowAccess.current
  AppCard(container = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      ShapedIcon(Icons.Rounded.Lock, shape = Silhouette.Gem, container = MaterialTheme.colorScheme.tertiary, content = MaterialTheme.colorScheme.onTertiary, size = 44.dp)
      Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(
          stringResource(if (mode.hasShell) R.string.tune_banner_shizuku else R.string.tune_banner_none),
          style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Text(
          stringResource(if (mode.hasShell) R.string.tune_banner_shizuku_body else R.string.tune_banner_none_body),
          style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
      }
      FilledTonalButton(onClick = show) { Text(stringResource(R.string.access_connect)) }
    }
  }
}

@Composable
private fun ProfilesPanel(state: TuneUiState, profile: Profile, enabled: Boolean, onSelect: (Profile) -> Unit, model: TuneActions) {
  val settings = state.overrides[profile]
  val resources = LocalResources.current
  // Side by side when every title fits on one line, else two by two, else stacked for large font sizes.
  val measurer = rememberTextMeasurer()
  val titleStyle = profileTitleStyle
  val titles = Profile.entries.map { stringResource(it.label) }
  val widestTitle = with(LocalDensity.current) { titles.maxOf { measurer.measure(it, titleStyle, softWrap = false).size.width }.toDp() }
  androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columns = listOf(titles.size, 2).firstOrNull { (maxWidth - CARD_GAP * (it - 1)) / it - CARD_PADDING * 2 >= widestTitle + 1.dp } ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
      Profile.entries.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
          row.forEach { p ->
            ProfileCard(
              p, selected = p == profile, status = state.statusOf(p), applying = state.engine.pendingProfile == p,
              onClick = { onSelect(p) }, modifier = Modifier.weight(1f).fillMaxHeight(), compact = columns == 1,
            )
          }
        }
      }
    }
  }
  AppCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
    Text(stringResource(profile.description), style = MaterialTheme.typography.bodyLarge)
    VSpace(14.dp)
    Text(stringResource(R.string.tune_groups_enabled, settings.enabledCount, ProfileGroup.entries.size), style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary)
    VSpace(8.dp)
    LinearMeter(settings.enabledCount / ProfileGroup.entries.size.toFloat(), MaterialTheme.colorScheme.primary, height = 8.dp)
  }
  when (state.statusOf(profile)) {
    ProfileStatus.EDITED -> Caption(stringResource(R.string.tune_status_edited_note))
    ProfileStatus.CLEARED -> Caption(stringResource(R.string.tune_status_cleared_note))
    else -> Unit
  }
  Caption(stringResource(R.string.tune_group_restart_note))
  if (state.selection.bootApplyPending) Caption(stringResource(R.string.tune_boot_paused))
  if (profile == Profile.BALANCED) {
    OutlinedButton(enabled = enabled, onClick = {
      model.updateProfile(profile) { it.copy(groups = setOf(ProfileGroup.CPU.key), cpuCeiling = 80) }
    }) { Text(stringResource(R.string.tune_sustained)) }
    Caption(stringResource(R.string.tune_sustained_note))
  }
  state.engine.lastResult?.takeIf { state.engine.lastCommand == EngineCommand.Apply(profile) }?.report?.let { report ->
    Caption(stringResource(R.string.tune_apply_coverage, report.written, report.unchanged, report.missing, report.failed))
    var showDetails by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { showDetails = !showDetails }) { Text(stringResource(R.string.art_details)) }
    if (showDetails) Caption(state.engine.lastResult.output)
  }
  SectionHeader(stringResource(R.string.tune_preset))
  ChoiceChips(ProfilePreset.entries, settings.preset, { resources.getString(it.label) }, { preset -> model.updateProfile(profile) { it.withPreset(preset) } }, enabled = enabled, inset = 4.dp)
  Caption(
    stringResource(
      when {
        settings.enabledCount == 0 -> R.string.tune_preset_none_note
        settings.preset == ProfilePreset.ALL -> R.string.tune_preset_all_note
        settings.preset == ProfilePreset.RECOMMENDED -> R.string.tune_preset_recommended_note
        else -> R.string.tune_preset_custom_note
      },
    ),
  )
  ProfileSection.entries.forEach { section ->
    val groups = ProfileGroup.entries.filter { it.section == section }
    SectionHeader(stringResource(section.label))
    RowGroup {
      groups.forEachIndexed { i, group ->
        if (i > 0) RowDivider()
        SwitchRow(
          title = stringResource(group.label),
          description = stringResource(group.description),
          checked = settings.has(group),
          enabled = enabled,
          onChange = { on -> model.updateProfile(profile) { it.toggle(group, on) } },
        )
      }
    }
  }
  SectionHeader(stringResource(R.string.tune_limits)) {
    FeatureInfo(R.string.tune_limits, R.string.help_limits)
    TextButton(onClick = { model.updateProfile(profile) { ProfileSettings() } }, enabled = enabled) {
      Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp))
      Text(stringResource(R.string.tune_reset), modifier = Modifier.padding(start = 6.dp))
    }
  }
  RowGroup {
    LimitRow(stringResource(R.string.tune_cpu_ceiling), settings.cpuCeiling, ProfileSettings.CEILING_OPTIONS, { "$it%" }, enabled) { v -> model.updateProfile(profile) { it.copy(cpuCeiling = v) } }
    RowDivider()
    LimitRow(stringResource(R.string.tune_gpu_ceiling), settings.gpuCeiling, ProfileSettings.CEILING_OPTIONS, { "$it%" }, enabled) { v -> model.updateProfile(profile) { it.copy(gpuCeiling = v) } }
    RowDivider()
    LimitRow(stringResource(R.string.tune_swappiness), settings.swappiness, ProfileSettings.SWAPPINESS_OPTIONS, { "$it" }, enabled) { v -> model.updateProfile(profile) { it.copy(swappiness = v) } }
    RowDivider()
    LimitRow(stringResource(R.string.tune_read_ahead), settings.readAheadKb, ProfileSettings.READ_AHEAD_OPTIONS, { "$it KB" }, enabled) { v -> model.updateProfile(profile) { it.copy(readAheadKb = v) } }
  }
  RowGroup {
    SwitchRow(
      title = stringResource(R.string.tune_boot_reapply),
      description = stringResource(if (state.selection.accessMode == AccessMode.ROOT) R.string.tune_boot_reapply_desc else R.string.tune_boot_reapply_locked),
      checked = state.selection.reapplyOnBoot,
      enabled = state.selection.accessMode == AccessMode.ROOT || state.selection.reapplyOnBoot,
      onChange = model::setBootReapply,
      icon = Icons.Rounded.RestartAlt,
    )

  }
}

@Composable
private fun LimitRow(title: String, value: Int?, options: List<Int>, format: (Int) -> String, enabled: Boolean, onPick: (Int?) -> Unit) {
  val resources = LocalResources.current
  Column(Modifier.padding(vertical = 10.dp)) {
    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
      Text(value?.let(format) ?: stringResource(R.string.tune_profile_default), style = MaterialTheme.typography.labelLargeEmphasized, color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
    }
    VSpace(8.dp)
    ChoiceChips(listOf<Int?>(null) + options, value, { it?.let(format) ?: resources.getString(R.string.tune_default_short) }, onPick, enabled = enabled)
  }
}

/** The silhouette each profile's icon morphs into when it is the one being edited. */
private val Profile.silhouette
  get() = when (this) {
    Profile.BATTERY -> Silhouette.Clover
    Profile.BALANCED -> Silhouette.Cookie
    Profile.PERFORMANCE -> Silhouette.SoftBurst
    Profile.GAMING -> Silhouette.VerySunny
  }

private val CARD_GAP = 10.dp
private val CARD_PADDING = 10.dp

/** Shared by the cards and the check that their titles fit side by side. */
private val profileTitleStyle
  @Composable get() = MaterialTheme.typography.titleMediumEmphasized

/**
 * A profile choice. The selected card takes the primary container, larger corners
 * and an icon that morphs from a circle into the profile's own silhouette; the
 * profile that is actually running carries a live status pill.
 */
@Composable
private fun ProfileCard(profile: Profile, selected: Boolean, status: ProfileStatus, applying: Boolean, onClick: () -> Unit, modifier: Modifier, compact: Boolean) {
  val c = MaterialTheme.colorScheme
  val effects = MaterialTheme.motionScheme
  val container by animateColorAsState(if (selected) c.primaryContainer else c.surfaceContainer, effects.defaultEffectsSpec(), label = "pc")
  val content by animateColorAsState(if (selected) c.onPrimaryContainer else c.onSurface, effects.defaultEffectsSpec(), label = "pcc")
  val badge by animateColorAsState(if (selected) c.primary else c.surfaceContainerHighest, effects.defaultEffectsSpec(), label = "pcb")
  val badgeContent by animateColorAsState(if (selected) c.onPrimary else c.onSurfaceVariant, effects.defaultEffectsSpec(), label = "pcbc")
  val lift by animateFloatAsState(if (selected) 1f else 0.96f, effects.fastSpatialSpec(), label = "lift")
  val interaction = rememberInteraction()
  val haptic = rememberHaptic()
  val iconShape = rememberMorphShape(Silhouette.Circle, profile.silhouette, atEnd = selected)
  Surface(
    onClick = {
      haptic(HapticFeedbackType.SegmentTick)
      onClick()
    },
    modifier = modifier.heightIn(min = if (compact) 76.dp else 156.dp).graphicsLayer { scaleX = lift; scaleY = lift }.pressScale(interaction)
      .semantics { this.selected = selected },
    shape = if (selected) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
    color = container,
    contentColor = content,
    border = if (status == ProfileStatus.ACTIVE) BorderStroke(2.dp, LocalSignals.current.good) else null,
    interactionSource = interaction,
  ) {
    val icon: @Composable () -> Unit = {
      Box(Modifier.size(if (compact) 44.dp else 52.dp).clip(iconShape).background(badge), contentAlignment = Alignment.Center) {
        Icon(profile.icon, null, tint = badgeContent, modifier = Modifier.size(24.dp))
      }
    }
    val pill: @Composable () -> Unit = {
      when {
        applying -> StatusPill(stringResource(R.string.engine_running), c.primary, dot = true)
        status == ProfileStatus.ACTIVE -> StatusPill(stringResource(R.string.tune_active), LocalSignals.current.good, dot = true)
        status == ProfileStatus.EDITED -> StatusPill(stringResource(R.string.tune_edited), LocalSignals.current.warn, dot = true)
        status == ProfileStatus.CLEARED -> StatusPill(stringResource(R.string.tune_cleared), LocalSignals.current.warn, dot = true)
      }
    }
    if (compact) {
      Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
          Text(stringResource(profile.label), style = profileTitleStyle)
          Text(stringResource(profile.tagline), style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.75f))
        }
        pill()
      }
    } else {
      Column(Modifier.padding(horizontal = CARD_PADDING, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
        icon()
        VSpace(18.dp)
        Text(stringResource(profile.label), style = profileTitleStyle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(stringResource(profile.tagline), style = MaterialTheme.typography.labelMedium, maxLines = 2, color = content.copy(alpha = 0.75f))
        VSpace(8.dp)
        pill()
      }
    }
  }
}
