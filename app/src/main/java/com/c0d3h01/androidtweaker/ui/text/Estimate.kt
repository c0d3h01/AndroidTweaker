package com.c0d3h01.androidtweaker.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.formatDuration

/** How long the battery lasts, or until it is full, in words. */
@Composable
fun batteryEstimate(reading: BatteryReading?, estimateMs: Long?): String = when {
  reading == null -> stringResource(R.string.status_reading)
  reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
  estimateMs == null -> stringResource(R.string.home_estimate_pending)
  reading.isCharging -> stringResource(R.string.time_to_full, formatDuration(estimateMs))
  else -> stringResource(R.string.time_left, formatDuration(estimateMs))
}
