package com.c0d3h01.androidtweaker.domain.tuning

/**
 * Stored profile codes are stable; retired code 3 must never authorize a boot
 * reapply. [preferenceKey] keeps the 2.x per-profile prefix, where "gaming" was Performance.
 */
enum class Profile(val code: Int, val commandKey: String, val preferenceKey: String = commandKey) {
  BATTERY(1, "battery"),
  BALANCED(2, "balanced"),
  PERFORMANCE(4, "performance", "gaming"),
  GAMING(5, "gaming", "gaming5"),
  ;

  companion object {
    fun fromCode(code: Int?): Profile? = entries.firstOrNull { it.code == code }
  }
}
