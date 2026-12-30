package com.c0d3h01.androidtweaker.domain.device

/** How the phone feels, in one word. */
enum class Warmth {
  COOL, WARM, HOT;

  companion object {
    /** Null without any reading. The battery is close to the hand; a busy CPU is always hotter than that. */
    fun of(batteryC: Float?, cpuC: Float?): Warmth? = when {
      batteryC == null && cpuC == null -> null
      (batteryC ?: 0f) >= 42f || (cpuC ?: 0f) >= 80f -> HOT
      (batteryC ?: 0f) >= 38f || (cpuC ?: 0f) >= 60f -> WARM
      else -> COOL
    }
  }
}
