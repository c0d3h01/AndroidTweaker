package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

enum class HealthConfidence { LEARNING, APPROXIMATE, ESTIMATED, VERIFIED }

enum class HealthGrade { UNKNOWN, EXCELLENT, GOOD, OK, FAIR, BAD }

@Serializable
data class HealthEstimate(
  val capacityMah: Int?,
  val designMah: Int?,
  val percent: Int?,
  val confidence: HealthConfidence,
  val sessionsUsed: Int,
  val cycles: Int?,
) {
  val grade: HealthGrade
    get() = when {
      percent == null -> HealthGrade.UNKNOWN
      percent >= 90 -> HealthGrade.EXCELLENT
      percent >= 80 -> HealthGrade.GOOD
      percent >= 70 -> HealthGrade.OK
      percent >= 60 -> HealthGrade.FAIR
      else -> HealthGrade.BAD
    }
}

@Serializable
private data class HealthQuestion(
  val sessions: List<BatterySession>, val designMah: Int?, val phoneFullMah: Int?, val cycles: Int?, val counterFullMah: Int?,
)

/**
 * Confidence and capacity from charge sessions; phone-reported capacity wins when plausible.
 * [counterFullMah] is what the charge in the battery now says, for a first answer without waiting for charges.
 */
fun estimateHealth(
  sessions: List<BatterySession>, designMah: Int?, phoneFullMah: Int?, cycles: Int?, counterFullMah: Int? = null,
): HealthEstimate = HealthQuestion(sessions, designMah, phoneFullMah, cycles, counterFullMah).asked("health")
