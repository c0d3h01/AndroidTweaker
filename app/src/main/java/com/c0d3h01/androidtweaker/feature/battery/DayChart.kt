package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

private const val COLUMNS = 24

/** The recorded level of a day as a low chart, and with [heat] the temperature as a line of dots below it. */
@Composable
internal fun DayChart(samples: List<BatterySample>, heat: Boolean) {
  if (samples.size < 2) return
  val context = LocalContext.current
  val paint = LocalPaint.current
  val slots = remember(samples) { slots(samples) }
  val temps = slots.mapNotNull { it?.tempC }
  val warm = heat && temps.size >= 2
  Section(stringResource(R.string.battery_day), trailing = {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      Canvas(Modifier.size(9.dp)) { drawCircle(paint.heart) }
      Text(stringResource(R.string.battery_day_key), style = Type.label, color = paint.ink2)
    }
  }) {
    SeedChart(slots.map { slot -> ChartColumn(slot?.let { it.level / 100f }, slot?.let { "${it.level}%, ${TimeText.clock(context, it.at)}" } ?: "—", bright = slot?.charging == true) }, rows = 5)
    if (warm) {
      // The span of a normal day, so that a tenth of a degree doesn't look like heat.
      val low = minOf(29f, temps.min())
      val high = maxOf(39f, temps.max())
      SeedChart(
        slots.map { slot ->
          val celsius = slot?.tempC
          ChartColumn(celsius?.let { (it - low) / (high - low) }, if (celsius == null) "—" else "${formatTemp(celsius)}, ${TimeText.clock(context, slot.at)}", bright = (celsius ?: 0f) > 36f)
        },
        Modifier.padding(top = 4.dp), rows = 1,
      )
    }
    Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(TimeText.clock(context, samples.first().at), style = Type.label, color = paint.ink2)
      Text(if (warm) stringResource(R.string.battery_warmth_note) else "", Modifier.weight(1f), style = Type.label, color = paint.ink2, textAlign = TextAlign.Center)
      Text(stringResource(R.string.auto_status_title), style = Type.label, color = paint.ink2)
    }
  }
}

/** The last sample in each of [COLUMNS] equal parts of the time. Null where the monitor was off. */
private fun slots(samples: List<BatterySample>): List<BatterySample?> {
  val start = samples.first().at
  val span = (samples.last().at - start).coerceAtLeast(1)
  val slots = arrayOfNulls<BatterySample>(COLUMNS)
  samples.forEach { slots[((it.at - start) * COLUMNS / span).toInt().coerceAtMost(COLUMNS - 1)] = it }
  return slots.asList()
}
