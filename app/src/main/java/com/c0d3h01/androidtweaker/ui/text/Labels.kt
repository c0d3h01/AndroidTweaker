package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.ChargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.StatusIconStyle
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthConfidence
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthGrade
import com.c0d3h01.androidtweaker.domain.battery.analysis.QualityTier
import com.c0d3h01.androidtweaker.domain.device.Warmth
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.LiveTap
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import com.c0d3h01.androidtweaker.domain.live.WidgetGroup
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.domain.scripts.ScriptRisk
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfilePreset
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSection
import com.c0d3h01.androidtweaker.domain.tuning.Resolution

/** Domain stays free of Android; presentation maps enums to localized resources here. */

@get:StringRes val Profile.label: Int
  get() = when (this) {
    Profile.BATTERY -> R.string.profile_battery
    Profile.BALANCED -> R.string.profile_balanced
    Profile.PERFORMANCE -> R.string.profile_performance
    Profile.GAMING -> R.string.profile_gaming
  }

@get:StringRes val Profile.description: Int
  get() = when (this) {
    Profile.BATTERY -> R.string.profile_battery_desc
    Profile.BALANCED -> R.string.profile_balanced_desc
    Profile.PERFORMANCE -> R.string.profile_performance_desc
    Profile.GAMING -> R.string.profile_gaming_desc
  }

@get:StringRes val AccessMode.label: Int
  get() = when (this) {
    AccessMode.ROOT -> R.string.access_root
    AccessMode.SHIZUKU_ROOT -> R.string.access_shizuku_root
    AccessMode.SHIZUKU -> R.string.access_shizuku
    AccessMode.NONE -> R.string.access_none
  }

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

@get:StringRes val ProfileSection.label: Int
  get() = when (this) {
    ProfileSection.CORE -> R.string.section_core
    ProfileSection.MEMORY -> R.string.section_memory
    ProfileSection.POWER -> R.string.section_power
    ProfileSection.NETWORK -> R.string.section_network
    ProfileSection.DISPLAY -> R.string.section_display
    ProfileSection.SYSTEM -> R.string.section_system
  }

@get:StringRes val ProfileGroup.label: Int
  get() = when (this) {
    ProfileGroup.CPU -> R.string.group_cpu
    ProfileGroup.GPU -> R.string.group_gpu
    ProfileGroup.KERNEL -> R.string.group_kernel
    ProfileGroup.SCHED -> R.string.group_sched
    ProfileGroup.STUNE -> R.string.group_stune
    ProfileGroup.IO -> R.string.group_io
    ProfileGroup.VM -> R.string.group_vm
    ProfileGroup.FS -> R.string.group_fs
    ProfileGroup.KSM -> R.string.group_ksm
    ProfileGroup.THERMAL -> R.string.group_thermal
    ProfileGroup.DOZE -> R.string.group_doze
    ProfileGroup.NETWORK -> R.string.group_network
    ProfileGroup.DISPLAY -> R.string.group_display
    ProfileGroup.RENICE -> R.string.group_renice
    ProfileGroup.SYSTEM -> R.string.group_system
  }

@get:StringRes val ProfileGroup.description: Int
  get() = when (this) {
    ProfileGroup.CPU -> R.string.group_cpu_desc
    ProfileGroup.GPU -> R.string.group_gpu_desc
    ProfileGroup.KERNEL -> R.string.group_kernel_desc
    ProfileGroup.SCHED -> R.string.group_sched_desc
    ProfileGroup.STUNE -> R.string.group_stune_desc
    ProfileGroup.IO -> R.string.group_io_desc
    ProfileGroup.VM -> R.string.group_vm_desc
    ProfileGroup.FS -> R.string.group_fs_desc
    ProfileGroup.KSM -> R.string.group_ksm_desc
    ProfileGroup.THERMAL -> R.string.group_thermal_desc
    ProfileGroup.DOZE -> R.string.group_doze_desc
    ProfileGroup.NETWORK -> R.string.group_network_desc
    ProfileGroup.DISPLAY -> R.string.group_display_desc
    ProfileGroup.RENICE -> R.string.group_renice_desc
    ProfileGroup.SYSTEM -> R.string.group_system_desc
  }

@get:StringRes val ProfilePreset.label: Int
  get() = when (this) {
    ProfilePreset.ALL -> R.string.preset_all
    ProfilePreset.RECOMMENDED -> R.string.preset_recommended
    ProfilePreset.NONE -> R.string.preset_none
  }

@get:StringRes val Resolution.label: Int
  get() = when (this) {
    Resolution.DEFAULT -> R.string.resolution_native
    Resolution.LOW -> R.string.resolution_low
    Resolution.WIDE -> R.string.resolution_wide
  }

@get:StringRes val LowMemory.label: Int
  get() = when (this) {
    LowMemory.DEFAULT -> R.string.sum_default
    LowMemory.KEEP -> R.string.low_memory_keep
    LowMemory.FREE -> R.string.low_memory_free
  }

@get:StringRes val CleanTarget.label: Int
  get() = when (this) {
    CleanTarget.RAM -> R.string.clean_ram
    CleanTarget.CACHE -> R.string.clean_cache
    CleanTarget.LOGS -> R.string.clean_logs
    CleanTarget.TRIM -> R.string.clean_trim
    CleanTarget.ART -> R.string.clean_art
  }

@get:StringRes val LogSource.label: Int
  get() = when (this) {
    LogSource.TWEAKS -> R.string.log_tweaks
    LogSource.KERNEL -> R.string.log_kernel
    LogSource.SYSTEM -> R.string.log_system
  }

@get:StringRes val ThemeMode.label: Int
  get() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
  }

@get:StringRes val StatusIconStyle.label: Int
  get() = when (this) {
    StatusIconStyle.OFF -> R.string.icon_off
    StatusIconStyle.PERCENT -> R.string.icon_percent
    StatusIconStyle.PERCENT_TEMP -> R.string.icon_percent_temp
    StatusIconStyle.RING -> R.string.icon_ring
  }

@get:StringRes val AutoReason.label: Int
  get() = when (this) {
    AutoReason.THERMAL -> R.string.auto_reason_thermal
    AutoReason.LOW_BATTERY -> R.string.auto_reason_low_battery
    AutoReason.APP -> R.string.auto_reason_app
    AutoReason.NIGHT -> R.string.auto_reason_night
    AutoReason.CHARGING -> R.string.auto_reason_charging
    AutoReason.BASE -> R.string.auto_reason_base
  }

@get:StringRes val Warmth.label: Int
  get() = when (this) {
    Warmth.COOL -> R.string.warmth_cool
    Warmth.WARM -> R.string.warmth_warm
    Warmth.HOT -> R.string.warmth_hot
  }

@get:StringRes val ScriptRisk.label: Int
  get() = when (this) {
    ScriptRisk.PARTITIONS -> R.string.risk_partitions
    ScriptRisk.SYSTEM -> R.string.risk_system
    ScriptRisk.DELETES -> R.string.risk_deletes
    ScriptRisk.SECURITY -> R.string.risk_security
    ScriptRisk.HEAT -> R.string.risk_heat
    ScriptRisk.RESTARTS -> R.string.risk_restarts
    ScriptRisk.NETWORK -> R.string.risk_network
    ScriptRisk.APPS -> R.string.risk_apps
    ScriptRisk.HIDDEN -> R.string.risk_hidden
  }

/** What can go wrong with it. */
@get:StringRes val ScriptRisk.body: Int
  get() = when (this) {
    ScriptRisk.PARTITIONS -> R.string.risk_partitions_body
    ScriptRisk.SYSTEM -> R.string.risk_system_body
    ScriptRisk.DELETES -> R.string.risk_deletes_body
    ScriptRisk.SECURITY -> R.string.risk_security_body
    ScriptRisk.HEAT -> R.string.risk_heat_body
    ScriptRisk.RESTARTS -> R.string.risk_restarts_body
    ScriptRisk.NETWORK -> R.string.risk_network_body
    ScriptRisk.APPS -> R.string.risk_apps_body
    ScriptRisk.HIDDEN -> R.string.risk_hidden_body
  }

@get:StringRes val Reading.label: Int
  get() = when (this) {
    Reading.FPS -> R.string.live_reading_fps
    Reading.CPU -> R.string.live_reading_cpu
    Reading.CPU_CLOCK -> R.string.live_reading_cpu_clock
    Reading.CPU_TEMP -> R.string.live_reading_cpu_temp
    Reading.GPU -> R.string.live_reading_gpu
    Reading.GPU_CLOCK -> R.string.live_reading_gpu_clock
    Reading.GPU_TEMP -> R.string.live_reading_gpu_temp
    Reading.RAM -> R.string.live_reading_ram
    Reading.POWER -> R.string.live_reading_power
    Reading.BATTERY -> R.string.live_reading_battery
    Reading.BATTERY_TEMP -> R.string.live_reading_battery_temp
    Reading.NETWORK -> R.string.live_reading_network
  }

@get:StringRes val LiveStyle.label: Int
  get() = when (this) {
    LiveStyle.LINE -> R.string.live_style_line
    LiveStyle.LIST -> R.string.live_style_list
    LiveStyle.DOTS -> R.string.live_style_dots
    LiveStyle.RINGS -> R.string.live_style_rings
    LiveStyle.CHART -> R.string.live_style_chart
    LiveStyle.BIG -> R.string.live_style_big
    LiveStyle.TILES -> R.string.live_style_tiles
    LiveStyle.STEMS -> R.string.live_style_stems
    LiveStyle.ORBIT -> R.string.live_style_orbit
    LiveStyle.BLOOM -> R.string.live_style_bloom
  }

@get:StringRes val LivePreset.label: Int
  get() = when (this) {
    LivePreset.RINGS -> R.string.live_preset_rings
    LivePreset.TILES -> R.string.live_preset_tiles
    LivePreset.ORBIT -> R.string.live_preset_orbit
    LivePreset.MODES -> R.string.widget_modes_name
    LivePreset.BOOST -> R.string.widget_boost_name
    LivePreset.PANEL -> R.string.live_preset_panel
    LivePreset.FLOWER -> R.string.live_preset_flower
    LivePreset.NUMBER -> R.string.live_preset_number
    LivePreset.CHARGE -> R.string.live_preset_charge
    LivePreset.PULSE -> R.string.live_preset_pulse
    LivePreset.GARDEN -> R.string.live_preset_garden
    LivePreset.HEAT -> R.string.live_preset_heat
  }

@get:StringRes val WidgetGroup.label: Int
  get() = when (this) {
    WidgetGroup.OVERVIEW -> R.string.widget_group_overview
    WidgetGroup.CONTROLS -> R.string.widget_group_controls
    WidgetGroup.BATTERY -> R.string.widget_group_battery
    WidgetGroup.SPEED -> R.string.widget_group_speed
  }

@get:StringRes val WidgetAction.label: Int
  get() = when (this) {
    WidgetAction.MEMORY -> R.string.home_free_memory
    WidgetAction.APPS -> R.string.widget_action_apps
    WidgetAction.CACHE -> R.string.clean_cache
    WidgetAction.OVERLAY -> R.string.live_tile
    else -> short
  }

/** The name on the button itself. */
@get:StringRes val WidgetAction.short: Int
  get() = when (this) {
    WidgetAction.BATTERY -> Profile.BATTERY.label
    WidgetAction.BALANCED -> Profile.BALANCED.label
    WidgetAction.PERFORMANCE -> Profile.PERFORMANCE.label
    WidgetAction.GAMING -> Profile.GAMING.label
    WidgetAction.MEMORY -> R.string.widget_boost_name
    WidgetAction.APPS -> R.string.widget_short_apps
    WidgetAction.CACHE -> R.string.clean_cache
    WidgetAction.OVERLAY -> R.string.widget_short_overlay
  }

@get:StringRes val LiveTap.label: Int
  get() = when (this) {
    LiveTap.REFRESH -> R.string.widget_tap_refresh
    LiveTap.OPEN -> R.string.widget_tap_open
  }

@get:StringRes val LiveColor.label: Int
  get() = when (this) {
    LiveColor.MODE -> R.string.live_color_mode
    LiveColor.TEAL -> R.string.live_color_teal
    LiveColor.BLUE -> R.string.live_color_blue
    LiveColor.OCHRE -> R.string.live_color_ochre
    LiveColor.RED -> R.string.live_color_red
    LiveColor.PLAIN -> R.string.live_color_plain
    LiveColor.OWN -> R.string.live_color_own
  }

@get:StringRes val LiveBackground.label: Int
  get() = when (this) {
    LiveBackground.DARK -> R.string.live_background_dark
    LiveBackground.LIGHT -> R.string.live_background_light
    LiveBackground.PHONE -> R.string.live_background_phone
    LiveBackground.NONE -> R.string.live_background_none
    LiveBackground.COLOR -> R.string.live_background_color
  }

@get:StringRes val LauncherIcon.label: Int
  get() = when (this) {
    LauncherIcon.FLOWER -> R.string.icon_flower
    LauncherIcon.NEON -> R.string.icon_neon
    LauncherIcon.REACTOR -> R.string.icon_reactor
    LauncherIcon.TARGET -> R.string.icon_target
    LauncherIcon.PIXEL -> R.string.icon_pixel
    LauncherIcon.INFERNO -> R.string.icon_inferno
    LauncherIcon.STEALTH -> R.string.icon_stealth
  }
