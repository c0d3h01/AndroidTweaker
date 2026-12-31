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
}

enum class LiveColor {
  /** The color of the mode that runs. */
  MODE, TEAL, BLUE, OCHRE, RED,
  /** No color at all. */
  PLAIN,
}

enum class LiveBackground {
  DARK, LIGHT,
  /** Dark or light, as the phone. */
  PHONE,
  NONE,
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
  /** Values turn orange and red when they get high. */
  val warn: Boolean = true,
  val readings: List<Reading> = listOf(Reading.FPS, Reading.CPU, Reading.GPU, Reading.CPU_TEMP),
) {
  /** Readings in their usual order. The last one can't go. */
  fun with(reading: Reading, on: Boolean): LiveLook {
    val next = Reading.entries.filter { if (it == reading) on else it in readings }
    return if (next.isEmpty()) this else copy(readings = next)
  }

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
    opacity = opacity.coerceIn(OPACITY), size = size.coerceIn(SIZE),
    readings = readings.distinct().ifEmpty { LiveLook().readings },
  )

  companion object {
    val OPACITY = 0..100
    val SIZE = 60..200
    private const val ENOUGH = 3
    private val ALWAYS = listOf(Reading.CPU_CLOCK, Reading.RAM, Reading.BATTERY_TEMP, Reading.BATTERY)
  }
}

@Serializable
data class LiveSettings(
  /** Whether the overlay is on the screen. */
  val overlay: Boolean = false,
  val overlayLook: LiveLook = LiveLook(),
  val intervalMs: Int = 1000,
  /** Touches go through the overlay to the app below. */
  val locked: Boolean = false,
  /** Where it stands: its share, in thousandths, of the room that is left beside and below it. */
  val x: Int = START_X,
  val y: Int = START_Y,
  val widgetLook: LiveLook = LiveLook(
    style = LiveStyle.RINGS, background = LiveBackground.PHONE, opacity = 100,
    readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP),
  ),
  /** Seconds between two updates of the widgets while the screen is on. 0: only when tapped and now and then. */
  val widgetSeconds: Int = 0,
) {
  /** Whether something has to run in the background for this. */
  val active: Boolean get() = overlay || widgetSeconds > 0

  /** How often the phone is read. */
  val readEveryMs: Long get() = if (overlay) intervalMs.coerceIn(500, 5000).toLong() else widgetSeconds.coerceAtLeast(1) * 1000L

  fun sanitized(): LiveSettings = copy(
    overlayLook = overlayLook.sanitized(), widgetLook = widgetLook.sanitized(), intervalMs = intervalMs.coerceIn(500, 5000),
    x = x.coerceIn(0, 1000), y = y.coerceIn(0, 1000), widgetSeconds = widgetSeconds.coerceIn(0, 3600),
  )

  companion object {
    const val START_X = 30
    const val START_Y = 60
    val INTERVALS = listOf(500, 1000, 2000)
    val WIDGET_SECONDS = listOf(0, 5, 15, 60)
  }
}

/** The last moments of one reading, oldest first and null where nothing was measured. */
class LiveHistory(private val length: Int = LENGTH) {
  private val shares = ArrayDeque<Float?>()

  val all: List<Float?> get() = List(length - shares.size) { null } + shares

  fun add(share: Float?) {
    if (shares.size == length) shares.removeFirst()
    shares.addLast(share)
  }

  fun clear() = shares.clear()

  companion object {
    const val LENGTH = 24
  }
}
