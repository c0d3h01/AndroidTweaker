package com.c0d3h01.androidtweaker.feature.tune

import android.content.res.Resources
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.text.label

/** The feature pages, in the order of the list. [needsRoot]: Shizuku is not enough for everything on it. */
enum class FeatureCategory(@param:StringRes val section: Int, @param:StringRes val label: Int, @param:StringRes val help: Int, val icon: ImageVector, val needsRoot: Boolean = false) {
  CHARGING(R.string.features_power, R.string.feat_charging, R.string.help_feat_charging, Icons.Outlined.BatteryChargingFull, needsRoot = true),
  HEAT(R.string.features_power, R.string.feat_thermal, R.string.help_feat_thermal, Icons.Outlined.Thermostat, needsRoot = true),
  STANDBY(R.string.features_power, R.string.feat_doze, R.string.help_feat_doze, Icons.Outlined.Bedtime),
  DISPLAY(R.string.features_device, R.string.feat_display, R.string.help_feat_display, Icons.Outlined.Smartphone),
  NETWORK(R.string.features_device, R.string.feat_network, R.string.help_feat_network, Icons.Outlined.Wifi),
  APP_MODES(R.string.features_apps, R.string.feat_app_profiles, R.string.help_feat_app_profiles, Icons.Outlined.Apps),
  REMOVE_APPS(R.string.features_apps, R.string.picker_bloat, R.string.help_picker_bloat, Icons.Outlined.DeleteOutline),
  MAINTENANCE(R.string.features_apps, R.string.feat_maintenance, R.string.help_feat_maintenance, Icons.Outlined.CleaningServices, needsRoot = true),
  ;

  /** Game modes came with Android 12. Lists chosen before this check stay visible, so they can be emptied. */
  fun visible(features: TuningSettings): Boolean =
    this != APP_MODES || Build.VERSION.SDK_INT >= 31 || features.heavyApps.isNotEmpty() || features.lightApps.isNotEmpty()
}

/** What is on in a category, in a few words. */
fun FeatureCategory.summary(features: TuningSettings, resources: Resources): String {
  fun text(id: Int, vararg args: Any) = resources.getString(id, *args)
  fun join(none: Int, vararg parts: String?) =
    parts.filterNotNull().joinToString(", ").replaceFirstChar(Char::uppercaseChar).ifEmpty { text(none) }
  val f = features
  val charging = f.charging
  return when (this) {
    FeatureCategory.CHARGING -> join(
      R.string.off,
      text(R.string.sum_limit, charging.chargeLimit).takeIf { charging.chargeLimit != 0 },
      text(R.string.sum_fuse, charging.tempFuse).takeIf { charging.tempFuse != 0 },
      text(R.string.sum_bypass).takeIf { charging.chargeBypass },
    )
    FeatureCategory.HEAT -> join(
      R.string.off,
      text(if (f.throttleOff) R.string.sum_throttling_off else R.string.sum_throttling_on),
      text(R.string.sum_gpu_lock).takeIf { f.gpuLock },
    )
    FeatureCategory.STANDBY -> join(
      R.string.off,
      text(R.string.sum_doze).takeIf { f.forceDoze },
      text(R.string.sum_kill).takeIf { f.killBackground },
      text(R.string.sum_saver).takeIf { f.autoPowerSave },
      text(R.string.sum_data).takeIf { f.autoDataSaver },
    )
    FeatureCategory.DISPLAY -> join(
      R.string.off,
      text(R.string.app_rule_hz, f.peakFps).takeIf { f.peakFps != 0 },
      text(R.string.sum_resolution, text(f.resolutionPreset.label).lowercase()),
      text(R.string.sum_double_tap).takeIf { f.doubleTapWake },
    )
    FeatureCategory.NETWORK -> join(
      R.string.sum_default,
      text(R.string.sum_wifi).takeIf { f.wifiSleep },
      text(R.string.sum_scan).takeIf { f.scanAlways },
    )
    FeatureCategory.APP_MODES -> join(
      R.string.off,
      text(R.string.sum_heavy, f.heavyApps.size).takeIf { f.heavyApps.isNotEmpty() },
      text(R.string.sum_light, f.lightApps.size).takeIf { f.lightApps.isNotEmpty() },
    )
    FeatureCategory.REMOVE_APPS -> if (f.bloat.isEmpty()) text(R.string.sum_none) else text(R.string.picker_selected, f.bloat.size)
    FeatureCategory.MAINTENANCE -> text(R.string.sum_maintenance)
  }
}
