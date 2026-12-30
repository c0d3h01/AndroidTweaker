package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import kotlin.math.roundToInt

enum class HealthConfidence { LEARNING, APPROXIMATE, ESTIMATED, VERIFIED }

enum class HealthGrade { UNKNOWN, EXCELLENT, GOOD, OK, FAIR, BAD }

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

/**
 * Confidence and capacity from charge sessions; phone-reported capacity wins when plausible.
 * [counterFullMah] is what the charge in the battery now says, for a first answer without waiting for charges.
 */
fun estimateHealth(
  sessions: List<BatterySession>,
  designMah: Int?,
  phoneFullMah: Int?,
  cycles: Int?,
  counterFullMah: Int? = null,
): HealthEstimate {
  val usable = sessions.filter {
    it.charging && it.levelDelta >= 15 && it.addedMah > 0 && it.durationMs >= 5 * 60_000
  }
  val design = designMah
  val phoneCapacity = phoneFullMah?.takeIf { full -> design == null || full.toFloat() / design in 0.40f..1.30f }
  if (phoneCapacity != null) {
    return HealthEstimate(
      capacityMah = phoneCapacity,
      designMah = design,
      percent = design?.let { (phoneCapacity * 100f / it).roundToInt().coerceIn(0, 130) },
      confidence = if (usable.size >= 2) HealthConfidence.VERIFIED else HealthConfidence.ESTIMATED,
      sessionsUsed = usable.size,
      cycles = cycles,
    )
  }
  val measured = if (design == null) emptyList() else usable.mapNotNull { it.capacityMah }.filter { it.toFloat() / design in 0.4f..1.3f }
  if (counterFullMah != null && measured.size < 2) {
    return HealthEstimate(
      capacityMah = counterFullMah,
      designMah = design,
      percent = design?.let { (counterFullMah * 100f / it).roundToInt().coerceIn(0, 130) },
      confidence = HealthConfidence.APPROXIMATE,
      sessionsUsed = measured.size,
      cycles = cycles,
    )
  }
  if (usable.isEmpty() || design == null) {
    return HealthEstimate(null, design, null, HealthConfidence.LEARNING, usable.size, cycles)
  }
  if (measured.isEmpty()) return HealthEstimate(null, design, null, HealthConfidence.LEARNING, 0, cycles)
  val sorted = measured.sorted()
  val median = sorted[sorted.size / 2]
  val spread = (sorted.last() - sorted.first()).toFloat() / median
  val confidence = when {
    measured.size < 2 -> HealthConfidence.LEARNING
    measured.size < 4 -> HealthConfidence.APPROXIMATE
    spread <= 0.04f -> HealthConfidence.VERIFIED
    else -> HealthConfidence.ESTIMATED
  }
  return HealthEstimate(
    capacityMah = median,
    designMah = design,
    percent = (median * 100f / design).roundToInt().coerceIn(0, 130),
    confidence = confidence,
    sessionsUsed = measured.size,
    cycles = cycles,
  )
}
