package com.c0d3h01.androidtweaker.feature.tune.automatic

import android.content.res.Resources
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.feature.tune.pages.pluralApps
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.NeedTag
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.dottedAbove
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SentenceScope
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion

/** A night window as minutes after midnight. */
private data class NightWindow(val start: Int, val end: Int) {
  fun label(resources: Resources): String =
    if (this in NIGHT_WINDOWS) resources.getString(R.string.auto_night_hours, (start / 60 + 11) % 12 + 1, end / 60)
    else resources.getString(R.string.auto_night_window, start / 60, start % 60, end / 60, end % 60)
}

private val NIGHT_WINDOWS = listOf(NightWindow(22 * 60, 7 * 60), NightWindow(23 * 60, 7 * 60), NightWindow(0, 8 * 60))

@Composable
fun SmartScreen(onBack: () -> Unit, onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  SmartContent(state, model, onBack, onOpen)
}

/** Smart switching as sentences, in the order they win. */
@Composable
fun SmartContent(state: TuneUiState, model: TuneActions, onBack: () -> Unit, onOpen: (Route) -> Unit) {
  val auto = state.auto
  val resources = LocalResources.current
  val base = state.selection.profile
  val hasBase = base != null && state.selection.accessMode == AccessMode.ROOT
  val canEdit = state.mode.isRoot
  val enabled = canEdit && auto.enabled
  val never = stringResource(R.string.auto_never)
  fun set(change: (AutoProfileSettings) -> AutoProfileSettings) = model.updateSmart(change)

  val need = Need.ROOT.unmet(state.mode)
  var help by remember { mutableStateOf(false) }
  Page(
    stringResource(R.string.auto_enable), onBack = onBack,
    actions = {
      NeedTag(need)
      RoundButton(Icons.Info, stringResource(R.string.help_page)) { help = true }
    },
  ) {
    item(key = "switch") {
      Locked(need) {
        Sentence(gap = if (canEdit && !hasBase) 0.dp else 4.dp) {
          switch(stringResource(R.string.auto_switch), auto.enabled, enabled = canEdit && (hasBase || auto.enabled)) { on -> set { it.copy(enabled = on) } }
        }
      }
      if (canEdit && !hasBase) Foot(stringResource(R.string.auto_needs_profile), Modifier.padding(bottom = 10.dp))
    }
    if (auto.enabled && auto.watchesApps && !state.smart.usageAccess) item(key = "usage") {
      Note(stringResource(R.string.auto_usage_title), stringResource(R.string.auto_usage_body), action = stringResource(R.string.auto_usage_grant), onAction = model::openUsageAccess)
    }
    item(key = "rules") {
      Locked(need) {
        Rule(Profile.BATTERY, enabled && auto.thermalLimit != 0) {
          words(stringResource(R.string.rule_above))
          pick(AutoProfileSettings.THERMAL_OPTIONS, auto.thermalLimit, { if (it == 0) never else "$it °C" }, { v -> set { it.copy(thermalLimit = v) } }, enabled = enabled)
          words(stringResource(R.string.rule_use_battery))
        }
        Rule(Profile.BATTERY, enabled && auto.lowBattery != 0) {
          words(stringResource(R.string.rule_below))
          pick(AutoProfileSettings.LOW_BATTERY_OPTIONS, auto.lowBattery, { if (it == 0) never else "$it%" }, { v -> set { it.copy(lowBattery = v) } }, enabled = enabled)
          words(stringResource(R.string.rule_use_battery))
        }
        Rule(Profile.GAMING, enabled && auto.hasAppRules) {
          petal(pluralApps(auto.apps.size), enabled = enabled) { onOpen(Route.AppRules) }
          words(stringResource(if (auto.apps.size == 1) R.string.rule_app_one else R.string.rule_app_many))
        }
        Rule(Profile.BATTERY, enabled && auto.night) {
          words(stringResource(R.string.rule_from))
          pick(
            listOf<NightWindow?>(null) + NIGHT_WINDOWS, if (auto.night) NightWindow(auto.nightStart, auto.nightEnd) else null,
            { it?.label(resources) ?: stringResource(R.string.auto_no_hours) },
            { w -> set { if (w == null) it.copy(night = false) else it.copy(night = true, nightStart = w.start, nightEnd = w.end) } }, enabled = enabled,
          )
          words(stringResource(R.string.rule_use_battery))
        }
        Rule(auto.charging ?: base ?: Profile.BALANCED, enabled && auto.charging != null) {
          words(stringResource(R.string.rule_charging))
          pick(
            listOf<Profile?>(null) + Profile.entries, auto.charging, { stringResource(it?.label ?: R.string.auto_my_mode) },
            { p -> set { it.copy(chargingProfile = p?.code ?: -1) } }, enabled = enabled,
          )
        }
        Rule(Profile.BATTERY, enabled && auto.lastsUntil >= 0) {
          words(stringResource(R.string.rule_wont_last))
          pick(
            AutoProfileSettings.LASTS_UNTIL_OPTIONS, auto.lastsUntil,
            { if (it < 0) never else if (it == 0) stringResource(R.string.auto_midnight) else stringResource(R.string.auto_pm, it / 60 - 12) },
            { v -> set { it.copy(lastsUntil = v) } }, enabled = enabled,
          )
          words(stringResource(R.string.rule_use_battery))
        }
        Rule(Profile.PERFORMANCE, enabled && auto.detect) {
          words(stringResource(R.string.rule_detect))
          pick(
            listOf(false, true), auto.detect, { stringResource(if (it) R.string.rule_detect_on else R.string.auto_my_mode) },
            { on -> set { it.copy(detect = on) } }, after = ".", enabled = enabled,
          )
        }
        Rule(base ?: Profile.BALANCED, enabled) {
          words(stringResource(R.string.rule_otherwise, stringResource(base?.label ?: R.string.auto_my_mode)))
        }
      }
    }
    item(key = "foot") {
      Foot(stringResource(R.string.auto_rules), Modifier.padding(bottom = PAGE_END))
    }
  }
  if (help) HelpSheet(R.string.auto_enable, R.string.help_smart, named = true) { help = false }
}

/** One rule, beside the pattern of the [profile] it leads to. */
@Composable
private fun Rule(profile: Profile, on: Boolean, content: @Composable SentenceScope.() -> Unit) {
  val paint = LocalPaint.current
  val strength by animateFloatAsState(if (on) 1f else 0.4f, Motion.fade(), label = "rule")
  Row(Modifier.dottedAbove().fillMaxWidth().padding(vertical = 1.dp)) {
    Bloom(profile.bloom, paint.of(profile).fill, Modifier.padding(end = 10.dp, top = 7.dp).size(28.dp).alpha(strength), count = 34)
    CompositionLocalProvider(LocalContentColor provides if (on) paint.ink else paint.ink2) { Sentence(Modifier.weight(1f), gap = 0.dp, content = content) }
  }
}
