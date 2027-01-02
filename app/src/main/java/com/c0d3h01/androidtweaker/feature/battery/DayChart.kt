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
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

private const val COLUMNS = 24

private const val SLEEP_COLUMNS = 6
private const val DAY_MS = 24 * 3_600_000L

/**
 * The level over the last 24 hours as a low chart, and with [heat] the temperature as a line of dots
 * below it. The dots stay unlit where nothing was recorded.
 */
@Composable
internal fun DayChart(samples: List<BatterySample>, reading: BatteryReading?, heat: Boolean) {
  val context = LocalContext.current
  val paint = LocalPaint.current
  val now = reading?.at ?: remember { System.currentTimeMillis() }
  // The level now is always known, so the last column is always lit.
  val slots = remember(samples, reading) { slots(samples + listOfNotNull(reading?.toSample()), now) }
  val temps = slots.mapNotNull { it?.tempC }
  val warm = heat && temps.isNotEmpty()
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
      Text(TimeText.clock(context, now - DAY_MS), style = Type.label, color = paint.ink2)
      Text(if (warm) stringResource(R.string.battery_warmth_note) else "", Modifier.weight(1f), style = Type.label, color = paint.ink2, textAlign = TextAlign.Center)
      Text(stringResource(R.string.auto_status_title), style = Type.label, color = paint.ink2)
    }
  }
}

/** The last sample in each of [COLUMNS] equal parts of the day before [now]. Null where nothing was recorded. */
private fun slots(samples: List<BatterySample>, now: Long): List<BatterySample?> {
  val slots = arrayOfNulls<BatterySample>(COLUMNS)
  samples.forEach { slots[((it.at - now + DAY_MS) * COLUMNS / DAY_MS).toInt().coerceIn(0, COLUMNS - 1)] = it }
  // A sleeping phone lets the app write only every few hours. The level ran evenly enough in between.
  slots.indices.filter { slots[it] != null }.zipWithNext { a, b ->
    val from = slots[a]!!
    val to = slots[b]!!
    if (b - a <= SLEEP_COLUMNS && from.charging == to.charging) for (i in a + 1 until b) {
      slots[i] = from.copy(at = from.at + (to.at - from.at) * (i - a) / (b - a), level = from.level + (to.level - from.level) * (i - a) / (b - a))
    }
  }
  return slots.asList()
}
