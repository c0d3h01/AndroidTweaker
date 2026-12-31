package com.c0d3h01.androidtweaker.domain.live

import kotlinx.serialization.Serializable

/** How the readings are drawn. */
enum class LiveStyle {
  /** All in one slim line. */
  LINE,
  /** A name and a value per line. */
  LIST,
  /** Lines with a row of dots that fill up. */
  DOTS,
  /** A ring of seeds around each value. */
  RINGS,
  /** The first reading large, with its last moments as a chart. */
  CHART,
  /** The first reading as large as it can be, the others small below it. */
  BIG,
  /** A tile for each reading. */
  TILES,
  /** Stems of seeds that grow with the value. */
  STEMS,
  /** Rings inside each other, one for each reading. */
  ORBIT,
  /** The flower of the mode, with a seed for each percent of the first reading. */
  BLOOM,
}

enum class LiveColor {
  /** The color of the mode that runs. */
  MODE, TEAL, BLUE, OCHRE, RED,
  /** No color at all. */
  PLAIN,
  /** The [LiveLook.hue] that the user picked. */
  OWN,
}

enum class LiveBackground {
  DARK, LIGHT,
  /** Dark or light, as the phone. */
  PHONE,
  NONE,
  /** Filled with the color, and light text on it. */
  COLOR,
}

/** What a tap on a widget does. */
enum class LiveTap {
  /** Reads the phone again. */
  REFRESH,
  OPEN,
}

/** What the overlay and the widgets have in common. */
@Serializable
data class LiveLook(
  val style: LiveStyle = LiveStyle.LINE,
  val color: LiveColor = LiveColor.MODE,
  val background: LiveBackground = LiveBackground.DARK,
  /** Percent of the background that covers what is behind it. */
  val opacity: Int = 80,
  /** Percent of the usual size. Widgets fill their place instead. */
  val size: Int = 100,
  val names: Boolean = true,
  /** Place on the color wheel for [LiveColor.OWN]. */
  val hue: Int = 210,
  /** How round the corners of a widget are, in dp. */
  val corners: Int = 26,
  /** Values turn orange and red when they get high. */
  val warn: Boolean = true,
  val tap: LiveTap = LiveTap.REFRESH,
  val readings: List<Reading> = listOf(Reading.FPS, Reading.CPU, Reading.GPU, Reading.CPU_TEMP),
  /** The buttons of a widget that does something. It shows them instead of the readings. */
  val actions: List<WidgetAction> = emptyList(),
) {
  /** Android tells every app these, so nothing has to be measured for them. */
  val batteryOnly: Boolean get() = actions.isEmpty() && readings.all { it == Reading.BATTERY || it == Reading.BATTERY_TEMP || it == Reading.POWER }

  /** Readings in their usual order, after the one that [led] put first. The last one can't go. */
  fun with(reading: Reading, on: Boolean): LiveLook {
    val next = Reading.entries.filter { if (it == reading) on else it in readings }
    val first = readings.first().takeIf { it in next && readings != readings.sorted() }
    return if (next.isEmpty()) this else copy(readings = listOfNotNull(first) + (next - setOfNotNull(first)))
  }

  /** Buttons in their usual order. The last one can't go. */
  fun with(action: WidgetAction, on: Boolean): LiveLook =
    WidgetAction.entries.filter { if (it == action) on else it in actions }.let { if (it.isEmpty()) this else copy(actions = it) }

  /** Puts [reading] first: the one that is drawn large, and that stays in a small place. */
  fun led(reading: Reading): LiveLook = copy(readings = listOf(reading) + (readings - reading).sorted())

  /**
   * What there is to show. A reading that the phone doesn't give is left out. When that leaves
   * fewer than three of the chosen ones, those come instead that every phone gives.
   */
  fun cells(sample: LiveSample, screenHz: Float = 60f): List<LiveCell> {
    fun of(readings: List<Reading>) = readings.mapNotNull { reading -> reading.of(sample, screenHz)?.let { LiveCell(reading, it) } }
    val chosen = of(readings)
    val missing = minOf(readings.size, ENOUGH) - chosen.size
    return if (missing <= 0) chosen else chosen + of(ALWAYS - readings.toSet()).take(missing)
  }

  fun sanitized(): LiveLook = copy(
    opacity = opacity.coerceIn(OPACITY), size = size.coerceIn(SIZE), hue = hue.coerceIn(HUE), corners = corners.coerceIn(CORNERS),
    readings = readings.distinct().ifEmpty { LiveLook().readings }, actions = actions.distinct(),
  )

  companion object {
    val OPACITY = 0..100
    val SIZE = 60..200
    val HUE = 0..359
    val CORNERS = 0..40
    private const val ENOUGH = 3
    private val ALWAYS = listOf(Reading.CPU_CLOCK, Reading.RAM, Reading.BATTERY_TEMP, Reading.BATTERY)
  }
}
