package com.c0d3h01.androidtweaker.feature.battery

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.charts.LegendRow
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.AppIcon
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

@Composable
internal fun UsagePanel(state: BatteryUiState, model: BatteryActions) {
  val paint = LocalPaint.current
  val screen = state.screen
  val total = screen?.let { it.screenOnMs + it.screenOffMs } ?: 0L
  if (screen == null || total == 0L) {
    Hero({ BatteryFlower(0, Profile.BATTERY, it) }) {
      Text(stringResource(R.string.battery_screen_week), style = Type.strong)
      Text(stringResource(R.string.battery_screen_empty), style = Type.value, color = paint.ink2)
    }
  } else {
    val on = screen.screenOnMs * 100f / total
    val awake = on + screen.awakeMs * 100f / total
    Hero({ BatteryFlower(100, Profile.BATTERY, it, colors = { seed -> if (seed < on) paint.balanced.fill else if (seed < awake) paint.heart else paint.battery.fill }) }) {
      Text(stringResource(R.string.battery_screen_week), Modifier.padding(bottom = 2.dp).semantics { heading() }, style = Type.strong)
      LegendRow(paint.balanced.fill, stringResource(R.string.battery_screen_on), formatDuration(screen.screenOnMs))
      LegendRow(paint.heart, stringResource(R.string.battery_awake), formatDuration(screen.awakeMs))
      LegendRow(paint.battery.fill, stringResource(R.string.battery_deep_sleep), formatDuration(screen.deepSleepMs))
    }
  }
  Section(stringResource(R.string.battery_apps_since_charge), foot = if (state.usageAccess && state.apps.isEmpty()) stringResource(R.string.battery_apps_empty) else null) {
    if (!state.usageAccess) {
      ActionRow(stringResource(R.string.battery_usage_access), description = stringResource(R.string.battery_usage_access_body), onClick = model::openUsageAccess)
      // Since Android 13, sensitive settings can be locked for apps installed from a file.
      if (Build.VERSION.SDK_INT >= 33) {
        NavRow(stringResource(R.string.battery_usage_restricted), description = stringResource(R.string.battery_usage_restricted_body), onClick = model::openAppInfo)
      }
    } else state.apps.forEach { app ->
      Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
      ) {
        AppIcon(app.packageName, app.label, load = model::icon)
        Column(Modifier.weight(1f)) {
          Text(app.label, Modifier.padding(bottom = 3.dp), style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
          DotMeter(app.share)
        }
        Text(formatDuration(app.screenMs), style = Type.body, color = paint.ink2)
      }
    }
  }
}
