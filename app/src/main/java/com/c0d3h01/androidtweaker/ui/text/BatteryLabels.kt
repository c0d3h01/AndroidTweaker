package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.ChargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.StatusIconStyle
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthConfidence
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthGrade
import com.c0d3h01.androidtweaker.domain.battery.analysis.QualityTier
import com.c0d3h01.androidtweaker.domain.device.Warmth

@get:StringRes val Plugged.label: Int
  get() = when (this) {
    Plugged.AC -> R.string.plug_ac
    Plugged.USB -> R.string.plug_usb
    Plugged.WIRELESS -> R.string.plug_wireless
    Plugged.DOCK -> R.string.plug_dock
    Plugged.NONE -> R.string.plug_battery
  }

@get:StringRes val BatteryReading.statusLabel: Int
  get() = when {
    status == BatteryStatus.FULL -> R.string.status_full
    isCharging -> R.string.status_charging
    isPlugged -> R.string.status_plugged
    else -> R.string.status_on_battery
  }

@get:StringRes val ChargeSpeed.label: Int
  get() = when (this) {
    ChargeSpeed.NOT_CHARGING -> R.string.speed_none
    ChargeSpeed.SLOW -> R.string.speed_slow
    ChargeSpeed.STANDARD -> R.string.speed_standard
    ChargeSpeed.FAST -> R.string.speed_fast
    ChargeSpeed.SUPER_FAST -> R.string.speed_super
  }

@get:StringRes val QualityTier.label: Int
  get() = when (this) {
    QualityTier.GENTLE -> R.string.quality_gentle
    QualityTier.STANDARD -> R.string.quality_standard
    QualityTier.STRESSFUL -> R.string.quality_stressful
  }

@get:StringRes val HealthGrade.label: Int
  get() = when (this) {
    HealthGrade.UNKNOWN -> R.string.health_unknown
    HealthGrade.EXCELLENT -> R.string.health_excellent
    HealthGrade.GOOD -> R.string.health_good
    HealthGrade.OK -> R.string.health_ok
    HealthGrade.FAIR -> R.string.health_fair
    HealthGrade.BAD -> R.string.health_bad
  }

@get:StringRes val HealthConfidence.label: Int
  get() = when (this) {
    HealthConfidence.LEARNING -> R.string.confidence_learning
    HealthConfidence.APPROXIMATE -> R.string.confidence_approximate
    HealthConfidence.ESTIMATED -> R.string.confidence_estimated
    HealthConfidence.VERIFIED -> R.string.confidence_verified
  }

@get:StringRes val StatusIconStyle.label: Int
  get() = when (this) {
    StatusIconStyle.OFF -> R.string.icon_off
    StatusIconStyle.PERCENT -> R.string.icon_percent
    StatusIconStyle.PERCENT_TEMP -> R.string.icon_percent_temp
    StatusIconStyle.RING -> R.string.icon_ring
  }

@get:StringRes val Warmth.label: Int
  get() = when (this) {
    Warmth.COOL -> R.string.warmth_cool
    Warmth.WARM -> R.string.warmth_warm
    Warmth.HOT -> R.string.warmth_hot
  }
