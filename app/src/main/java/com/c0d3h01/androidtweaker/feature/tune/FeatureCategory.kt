package com.c0d3h01.androidtweaker.feature.tune

import android.content.res.Resources
import android.os.Build
import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.components.Need

/** The feature pages, each with a [shape] of its own. [needsRoot]: Shizuku is not enough for everything on it. */
enum class FeatureCategory(@param:StringRes val label: Int, @param:StringRes val help: Int, val shape: BloomShape, val needsRoot: Boolean = false) {
  CHARGING(R.string.feat_charging, R.string.help_feat_charging, BloomShape(137.508f, 0.2f, 0.7f, 0f), needsRoot = true),
  HEAT(R.string.feat_thermal, R.string.help_feat_thermal, BloomShape(108.6f, 2f, 0.44f, 0.5f), needsRoot = true),
  STANDBY(R.string.feat_doze, R.string.help_feat_doze, BloomShape(99.502f, 0f, 0.74f, 0f)),
  DISPLAY(R.string.feat_display, R.string.help_feat_display, BloomShape(90.8f, 0.3f, 0.56f, 0f)),
  NETWORK(R.string.feat_network, R.string.help_feat_network, BloomShape(135.9f, 0.4f, 0.5f, 0.5f)),
  APP_MODES(R.string.feat_app_profiles, R.string.help_feat_app_profiles, BloomShape(151.1f, 0.8f, 0.56f, 0.6f)),
  REMOVE_APPS(R.string.picker_bloat, R.string.help_picker_bloat, BloomShape(85f, 1.3f, 0.48f, 0.8f)),
  MAINTENANCE(R.string.feat_maintenance, R.string.help_feat_maintenance, BloomShape(138.4f, 0.9f, 0.52f, 0.4f)),
  ;

  val need: Need get() = if (needsRoot) Need.ROOT else Need.SHELL

  /** What to say when Android is too old for this page. Game modes came with Android 12. Lists chosen before this check can still be emptied. */
  @StringRes
  fun missing(features: TuningSettings): Int? =
    R.string.needs_android_12.takeIf { this == APP_MODES && Build.VERSION.SDK_INT < 31 && features.heavyApps.isEmpty() && features.lightApps.isEmpty() }

  /** Whether the page changes something, or guards it: its plot is then in color. [sleeps]: it puts apps to sleep. */
  fun isOn(f: TuningSettings, sleeps: Boolean = false): Boolean = when (this) {
    CHARGING -> f.charging.active
    HEAT -> !f.throttleOff
    STANDBY -> sleeps || screenOffCount(f) > 0
    DISPLAY -> f.peakFps != 0 || f.doubleTapWake || f.resolutionPreset.ordinal != 0
    NETWORK -> f.wifiSleep || f.scanAlways
    APP_MODES -> f.heavyApps.isNotEmpty() || f.lightApps.isNotEmpty()
    REMOVE_APPS -> f.bloat.isNotEmpty()
    MAINTENANCE -> false
  }

  /** What is on, in two or three words. */
  fun summary(f: TuningSettings, resources: Resources, sleeps: Boolean = false): String = when (this) {
    CHARGING -> when {
      f.charging.chargeLimit != 0 -> resources.getString(R.string.sum_limit, f.charging.chargeLimit)
      f.charging.chargeBypass -> resources.getString(R.string.sum_bypass)
      f.charging.tempFuse != 0 -> resources.getString(R.string.sum_fuse, f.charging.tempFuse)
      else -> resources.getString(R.string.sum_no_limit)
    }
    HEAT -> resources.getString(if (f.throttleOff) R.string.sum_throttling_off else R.string.sum_throttling_on)
    STANDBY -> (screenOffCount(f) + if (sleeps) 1 else 0).let { if (it == 0) resources.getString(R.string.off) else resources.getString(R.string.sum_on, it) }
    DISPLAY -> when {
      f.peakFps != 0 -> resources.getString(R.string.app_rule_hz, f.peakFps)
      isOn(f) -> resources.getString(R.string.sum_changed)
      else -> resources.getString(R.string.sum_standard)
    }
    NETWORK -> resources.getString(if (isOn(f)) R.string.sum_changed else R.string.sum_standard)
    APP_MODES -> (f.heavyApps.size + f.lightApps.size).let { resources.getQuantityString(R.plurals.apps_count, it, it) }
    REMOVE_APPS -> if (f.bloat.isEmpty()) resources.getString(R.string.sum_none) else resources.getString(R.string.sum_picked, f.bloat.size)
    MAINTENANCE -> resources.getString(R.string.sum_maintenance)
  }

  private fun screenOffCount(f: TuningSettings) = listOf(f.forceDoze, f.killBackground, f.autoPowerSave, f.autoDataSaver).count { it }
}

val SmartShape = BloomShape(137.508f, 0.9f, 0.58f, 0.5f)
val AdvancedShape = BloomShape(144.75f, 0.5f, 0.5f, 0.3f)
val ModesShape = BloomShape(142f, 2f, 0.42f, 0.9f)
