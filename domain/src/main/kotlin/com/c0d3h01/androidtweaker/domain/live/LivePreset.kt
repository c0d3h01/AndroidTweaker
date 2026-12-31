package com.c0d3h01.androidtweaker.domain.live

/** What a widget is for. */
enum class WidgetGroup { OVERVIEW, CONTROLS, BATTERY, SPEED }

/** Finished widgets to start from, in groups. Everything about them can be changed afterwards. */
enum class LivePreset(val group: WidgetGroup, val look: LiveLook) {
  RINGS(WidgetGroup.OVERVIEW, LiveLook(LiveStyle.RINGS, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP))),
  TILES(WidgetGroup.OVERVIEW, LiveLook(LiveStyle.TILES, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.POWER))),
  ORBIT(WidgetGroup.OVERVIEW, LiveLook(LiveStyle.ORBIT, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  MODES(WidgetGroup.CONTROLS, LiveLook(background = LiveBackground.PHONE, opacity = 100, actions = WidgetAction.MODES)),
  BOOST(WidgetGroup.CONTROLS, LiveLook(background = LiveBackground.PHONE, opacity = 100, actions = listOf(WidgetAction.MEMORY))),
  PANEL(WidgetGroup.CONTROLS, LiveLook(background = LiveBackground.PHONE, opacity = 100, actions = WidgetAction.entries)),
  FLOWER(WidgetGroup.BATTERY, LiveLook(LiveStyle.BLOOM, LiveColor.MODE, LiveBackground.PHONE, 100, tap = LiveTap.OPEN, readings = listOf(Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  NUMBER(WidgetGroup.BATTERY, LiveLook(LiveStyle.BIG, LiveColor.MODE, LiveBackground.COLOR, 100, tap = LiveTap.OPEN, readings = listOf(Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  CHARGE(WidgetGroup.BATTERY, LiveLook(LiveStyle.TILES, LiveColor.TEAL, LiveBackground.DARK, 100, tap = LiveTap.OPEN, readings = listOf(Reading.BATTERY, Reading.POWER, Reading.BATTERY_TEMP))),
  PULSE(WidgetGroup.SPEED, LiveLook(LiveStyle.CHART, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.CPU_TEMP))),
  GARDEN(WidgetGroup.SPEED, LiveLook(LiveStyle.STEMS, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.GPU, Reading.RAM, Reading.CPU_TEMP))),
  HEAT(WidgetGroup.SPEED, LiveLook(LiveStyle.DOTS, LiveColor.RED, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU_TEMP, Reading.GPU_TEMP, Reading.BATTERY_TEMP))),
}
