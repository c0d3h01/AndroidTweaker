package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.AccessAction
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.ui.components.BottomActionBar
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.PageTabs
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun TuneScreen(initialTab: Int, onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val apps by model.apps.collectAsStateWithLifecycle()
  TuneContent(state, apps, initialTab, model, onOpen)
}

@Composable
fun TuneContent(state: TuneUiState, apps: List<InstalledApp>?, initialTab: Int, model: TuneActions, onOpen: (Route) -> Unit) {
  var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
  var selected by rememberSaveable { mutableStateOf<Profile?>(null) }
  val profile = selected ?: state.selection.profile ?: Profile.BALANCED
  var picker by remember { mutableStateOf<PickerKind?>(null) }
  var appRules by rememberSaveable { mutableStateOf(false) }
  val lists = List(3) { rememberLazyListState() }

  ScreenScaffold(
    title = stringResource(R.string.nav_tune),
    actions = { AccessAction(state.mode) },
    tabs = {
      PageTabs(listOf(stringResource(R.string.tune_tab_profiles), stringResource(R.string.tune_tab_features), stringResource(R.string.auto_enable)), tab) { tab = it }
    },
    listState = lists[tab],
    bottomAction = if (tab == 0) {
      { ApplyButton(state, profile) { model.apply(profile) } }
    } else null,
  ) {
    if (!state.mode.isRoot) item(key = "access") { AccessBanner(state.mode) }
    item(key = "tab$tab") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (tab) {
          0 -> ProfilesPanel(state, profile, onSelect = { selected = it }, model = model, onOpen = onOpen)
          1 -> FeaturesPanel(state, onPick = { picker = it; model.loadApps() }, model = model)
          else -> AutoPanel(state, onAppRules = { appRules = true; model.loadApps() }, model = model)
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
private fun ApplyButton(state: TuneUiState, profile: Profile, onApply: () -> Unit) = BottomActionBar {
  val interaction = rememberInteraction()
  val haptic = rememberHaptic()
  Button(
    onClick = {
      haptic(HapticFeedbackType.Confirm)
      onApply()
    },
    shape = MaterialTheme.shapes.medium,
    interactionSource = interaction,
    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).pressScale(interaction),
  ) {
    if (state.engine.pendingProfile == profile) {
      BusyIndicator(color = MaterialTheme.colorScheme.onPrimary)
    } else {
      Text(
        stringResource(if (state.statusOf(profile) == ProfileStatus.EDITED) R.string.tune_apply_changes else R.string.tune_apply, stringResource(profile.label)),
        style = MaterialTheme.typography.titleMediumEmphasized,
      )
    }
  }
}

/** Says what is missing without root, and connects it. */
@Composable
internal fun AccessBanner(mode: AccessMode) = RowGroup {
  NavRow(
    stringResource(if (mode.hasShell) R.string.tune_banner_shizuku else R.string.tune_banner_none),
    description = stringResource(if (mode.hasShell) R.string.tune_banner_shizuku_body else R.string.tune_banner_none_body),
    value = stringResource(R.string.access_connect), accent = true, onClick = LocalShowAccess.current,
  )
}
