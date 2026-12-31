package com.c0d3h01.androidtweaker.feature.tune.automatic

import android.content.res.Resources
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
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
import com.c0d3h01.androidtweaker.feature.tune.AccessBanner
import com.c0d3h01.androidtweaker.feature.tune.SmartShape
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.feature.tune.pages.pluralApps
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SentenceScope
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

  Page(stringResource(R.string.auto_enable), onBack = onBack, glyph = SmartShape) {
    if (!canEdit) item(key = "access") { AccessBanner(state.mode) }
    item(key = "switch") {
      Sentence(gap = if (canEdit && !hasBase) 4.dp else 26.dp) {
        switch(stringResource(R.string.auto_switch), auto.enabled, enabled = canEdit && (hasBase || auto.enabled)) { on -> set { it.copy(enabled = on) } }
      }
      if (canEdit && !hasBase) Foot(stringResource(R.string.auto_needs_profile), Modifier.padding(bottom = 20.dp))
    }
    if (auto.enabled && auto.hasAppRules && !state.smart.usageAccess) item(key = "usage") {
      Note(stringResource(R.string.auto_usage_title), stringResource(R.string.auto_usage_body), action = stringResource(R.string.auto_usage_grant), onAction = model::openUsageAccess)
    }
    item(key = "rules") {
      Column(Modifier.padding(bottom = 26.dp)) {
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
        Rule(base ?: Profile.BALANCED, enabled) {
          words(stringResource(R.string.rule_otherwise, stringResource(base?.label ?: R.string.auto_my_mode)))
        }
      }
    }
    item(key = "foot") {
      Foot(stringResource(R.string.auto_rules), Modifier.padding(bottom = PAGE_END))
    }
  }
}

/** One rule under a dotted line, beside the pattern of the [profile] it leads to. */
@Composable
private fun Rule(profile: Profile, on: Boolean, content: @Composable SentenceScope.() -> Unit) {
  val paint = LocalPaint.current
  val strength by animateFloatAsState(if (on) 1f else 0.45f, Motion.fade(), label = "rule")
  Row(
    Modifier.fillMaxWidth().drawBehind {
      val pitch = 5.dp.toPx()
      repeat((size.width / pitch).toInt()) { drawLine(paint.off, Offset((it + 0.5f) * pitch, 0f), Offset((it + 0.5f) * pitch + 0.1f, 0f), 1.5.dp.toPx(), StrokeCap.Round) }
    }.padding(top = 7.5.dp, bottom = 6.dp),
  ) {
    Bloom(profile.bloom, paint.of(profile).fill, Modifier.padding(end = 16.dp, top = 6.dp).size(40.dp).alpha(strength), count = 34)
    Sentence(Modifier.weight(1f), small = true, content = content)
  }
}
