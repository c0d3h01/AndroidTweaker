package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.LiveTap
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import com.c0d3h01.androidtweaker.domain.live.WidgetGroup
import com.c0d3h01.androidtweaker.domain.tuning.Profile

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
