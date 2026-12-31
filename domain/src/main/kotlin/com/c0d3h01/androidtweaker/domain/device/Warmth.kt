package com.c0d3h01.androidtweaker.domain.device

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** How the phone feels, in one word. */
@Serializable
enum class Warmth {
  COOL, WARM, HOT;

  companion object {
    /** Null without any reading. */
    fun of(batteryC: Float?, cpuC: Float?): Warmth? = listOf(batteryC, cpuC).asked("warmth")
  }
}
