package com.c0d3h01.androidtweaker.feature.tune.advanced

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfilePreset
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSection
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.NeedTag
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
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
  val need = Need.ROOT.unmet(state.mode)
  var help by remember { mutableStateOf(false) }
  Page(
    stringResource(R.string.tune_groups_title, stringResource(profile.label)), onBack = onBack,
    // There is room for one of them beside the long title.
    actions = { if (need != null) NeedTag(need) else RoundButton(Icons.Info, stringResource(R.string.help_page)) { help = true } },
  ) {
    item(key = "preset") {
      Section {
        Locked(need) {
          // None of them is chosen when the groups were picked one by one.
          Chips<ProfilePreset?>(
            stringResource(R.string.tune_preset), ProfilePreset.entries, settings.preset, { stringResource(it?.label ?: R.string.preset_custom) },
            { preset -> if (preset != null) model.updateProfile(profile) { it.withPreset(preset) } }, enabled = enabled,
          )
        }
      }
    }
    ProfileSection.entries.forEach { section ->
      item(key = section.name) {
        Section(stringResource(section.label)) {
          Locked(need) { ProfileGroup.entries.filter { it.section == section }.forEach { group ->
            SwitchRow(
              stringResource(group.label), settings.has(group), { on -> model.updateProfile(profile) { it.toggle(group, on) } },
              description = stringResource(group.description), enabled = enabled, tight = true,
            )
          } }
        }
      }
    }
  }
  if (help) HelpSheet(R.string.help_groups_title, R.string.help_groups) { help = false }
}
