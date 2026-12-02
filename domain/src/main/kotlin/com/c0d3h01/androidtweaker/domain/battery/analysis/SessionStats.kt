package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatterySummary
import com.c0d3h01.androidtweaker.domain.battery.ScreenStats

fun screenStatsOf(sessions: List<BatterySession>): ScreenStats {
  val discharge = sessions.filter { !it.charging }
  return ScreenStats(
    screenOnMs = discharge.sumOf { it.screenOnMs },
    screenOffMs = discharge.sumOf { it.screenOffMs },
    awakeMs = discharge.sumOf { (it.screenOffMs - it.deepSleepMs).coerceAtLeast(0) },
    deepSleepMs = discharge.sumOf { it.deepSleepMs },
  )
}

fun summarySince(sessions: List<BatterySession>, since: Long): BatterySummary {
  val list = sessions.filter { it.end >= since }
  val charge = list.filter { it.charging }
  val discharge = list.filter { !it.charging }
  return BatterySummary(
    chargeCount = charge.size,
    addedMah = charge.sumOf { it.addedMah },
    averageQuality = if (charge.isEmpty()) null else charge.map { it.quality }.average().toInt(),
    screenOnMs = discharge.sumOf { it.screenOnMs },
    deepSleepMs = discharge.sumOf { it.deepSleepMs },
    drainPercent = discharge.sumOf { (it.startLevel - it.endLevel).coerceAtLeast(0) },
  )
}
