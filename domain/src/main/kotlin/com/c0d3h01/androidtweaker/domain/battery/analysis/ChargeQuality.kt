package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

@Serializable
private data class Charge(val startLevel: Int, val endLevel: Int, val peakTempC: Float?, val peakPowerW: Float?)

/** What share of a charge was easy on the battery. */
fun chargeQuality(startLevel: Int, endLevel: Int, peakTempC: Float?, peakPowerW: Float?): Int =
  Charge(startLevel, endLevel, peakTempC, peakPowerW).asked("chargeQuality")

enum class QualityTier { GENTLE, STANDARD, STRESSFUL }

fun qualityTier(score: Int): QualityTier = when {
  score >= 80 -> QualityTier.GENTLE
  score >= 55 -> QualityTier.STANDARD
  else -> QualityTier.STRESSFUL
}
