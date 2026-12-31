package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatterySummary
import com.c0d3h01.androidtweaker.domain.battery.ScreenStats
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

@Serializable
private data class Since(val sessions: List<BatterySession>, val since: Long)

fun screenStatsOf(sessions: List<BatterySession>): ScreenStats = sessions.asked("screenStats")

fun summarySince(sessions: List<BatterySession>, since: Long): BatterySummary = Since(sessions, since).asked("summary")
