package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.tuning.AppKind
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.FoundApp
import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfilePreset
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSection
import com.c0d3h01.androidtweaker.domain.tuning.Resolution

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

/** The mode that an app gets and why, as `measure/src/detect.rs` picks it. */
@get:StringRes val FoundApp?.label: Int
  get() = when {
    this == null -> R.string.app_found_not_yet
    hard -> R.string.app_found_hard
    kind == AppKind.VIDEO -> if (declared) R.string.app_found_video else R.string.app_found_like_video
    kind == AppKind.GAME -> R.string.app_found_light_game
    else -> R.string.app_found_light
  }

@get:StringRes val AutoReason.label: Int
  get() = when (this) {
    AutoReason.THERMAL -> R.string.auto_reason_thermal
    AutoReason.LOW_BATTERY -> R.string.auto_reason_low_battery
    AutoReason.APP -> R.string.auto_reason_app
    AutoReason.NIGHT -> R.string.auto_reason_night
    AutoReason.CHARGING -> R.string.auto_reason_charging
    AutoReason.WONT_LAST -> R.string.auto_reason_wont_last
    AutoReason.DETECTED -> R.string.auto_reason_detected
    AutoReason.BASE -> R.string.auto_reason_base
  }
