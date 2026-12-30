package com.c0d3h01.androidtweaker.domain.battery

import java.util.Locale

private const val NBSP = ' '

fun formatDuration(ms: Long?): String {
  if (ms == null || ms < 0) return "—"
  val totalMinutes = ms / 60_000
  val hours = totalMinutes / 60
  val minutes = totalMinutes % 60
  return when {
    hours >= 24 -> String.format(Locale.US, "%dd$NBSP%dh", hours / 24, hours % 24)
    hours > 0 -> String.format(Locale.US, "%dh$NBSP%02dm", hours, minutes)
    else -> "${minutes}m"
  }
}

fun formatMah(mah: Int?): String = mah?.let { String.format(Locale.US, "%,d${NBSP}mAh", it) } ?: "—"

fun formatPowerValue(w: Float?): String = w?.let {
  val precision = when {
    it > 0f && it < 0.01f -> "%.3f"
    it > 0f && it < 0.1f -> "%.2f"
    else -> "%.1f"
  }
  String.format(Locale.US, precision, it)
} ?: "—"

fun formatPower(w: Float?): String = w?.let { "${formatPowerValue(it)}${NBSP}W" } ?: "—"

fun formatCurrent(ma: Int?): String =
  ma?.let { (if (it > 0) "+" else "") + String.format(Locale.US, "%d${NBSP}mA", it) } ?: "—"

fun formatVoltage(mv: Int?): String = mv?.let { String.format(Locale.US, "%.2f${NBSP}V", it / 1000f) } ?: "—"

fun formatTemp(c: Float?): String = c?.let { String.format(Locale.US, "%.1f$NBSP°C", it) } ?: "—"

enum class ChargeSpeed { NOT_CHARGING, SLOW, STANDARD, FAST, SUPER_FAST }

fun chargeSpeed(currentMa: Int?, powerW: Float?, plugged: Plugged): ChargeSpeed {
  val w = powerW ?: 0f
  val ma = currentMa ?: 0
  return when {
    plugged == Plugged.NONE -> ChargeSpeed.NOT_CHARGING
    w >= 15f || ma >= 3_000 -> ChargeSpeed.SUPER_FAST
    w >= 7f || ma >= 1_500 -> ChargeSpeed.FAST
    w >= 2f || ma >= 500 -> ChargeSpeed.STANDARD
    else -> ChargeSpeed.SLOW
  }
}
