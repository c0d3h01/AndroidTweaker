package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfilePreset
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSection
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun GroupsScreen(profile: Profile, onBack: () -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  GroupsContent(profile, state, model, onBack)
}

/** Which groups of settings a profile changes. */
@Composable
fun GroupsContent(profile: Profile, state: TuneUiState, model: TuneActions, onBack: () -> Unit) {
  val settings = state.overrides[profile]
  val enabled = TuningFeature.PROFILES.available(state.mode) && !state.engine.busy
  val resources = LocalResources.current
  ScreenScaffold(stringResource(R.string.tune_groups_title, stringResource(profile.label)), onBack = onBack) {
    if (!state.mode.isRoot) item(key = "access") { AccessBanner(state.mode) }
    item(key = "preset") {
      RowGroup {
        ChoiceRow(
          stringResource(R.string.tune_preset), ProfilePreset.entries, settings.preset,
          { resources.getString(it?.label ?: R.string.preset_custom) },
          { preset -> if (preset != null) model.updateProfile(profile) { it.withPreset(preset) } },
          sheetNote = stringResource(R.string.tune_preset_recommended_note), enabled = enabled,
        )
      }
    }
    item(key = "note") { Caption(stringResource(R.string.tune_group_restart_note)) }
    ProfileSection.entries.forEach { section ->
      item(key = section.name) {
        SectionHeader(stringResource(section.label))
        RowGroup {
          ProfileGroup.entries.filter { it.section == section }.forEachIndexed { i, group ->
            if (i > 0) RowDivider()
            SwitchRow(
              stringResource(group.label), settings.has(group), { on -> model.updateProfile(profile) { it.toggle(group, on) } },
              description = stringResource(group.description), enabled = enabled,
            )
          }
        }
      }
    }
  }
}
