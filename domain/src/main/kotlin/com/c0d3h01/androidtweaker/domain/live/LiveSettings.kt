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
    opacity = opacity.coerceIn(OPACITY), size = size.coerceIn(SIZE), hue = hue.coerceIn(HUE), corners = corners.coerceIn(CORNERS),
    readings = readings.distinct().ifEmpty { LiveLook().readings },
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

/** Finished looks to start from. Everything about them can be changed afterwards. */
enum class LivePreset(val look: LiveLook) {
  RINGS(LiveLook(LiveStyle.RINGS, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP))),
  FLOWER(LiveLook(LiveStyle.BLOOM, LiveColor.MODE, LiveBackground.PHONE, 100, readings = listOf(Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  ORBIT(LiveLook(LiveStyle.ORBIT, LiveColor.TEAL, LiveBackground.DARK, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  GAME(LiveLook(LiveStyle.CHART, LiveColor.RED, LiveBackground.DARK, 100, readings = listOf(Reading.FPS, Reading.CPU, Reading.GPU))),
  POSTER(LiveLook(LiveStyle.BIG, LiveColor.BLUE, LiveBackground.COLOR, 100, readings = listOf(Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  TILES(LiveLook(LiveStyle.TILES, LiveColor.OCHRE, LiveBackground.LIGHT, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.GPU, Reading.BATTERY))),
  GARDEN(LiveLook(LiveStyle.STEMS, LiveColor.TEAL, LiveBackground.COLOR, 100, readings = listOf(Reading.CPU, Reading.GPU, Reading.RAM, Reading.BATTERY))),
  HEAT(LiveLook(LiveStyle.DOTS, LiveColor.RED, LiveBackground.PHONE, 100, readings = listOf(Reading.CPU_TEMP, Reading.GPU_TEMP, Reading.BATTERY_TEMP))),
  GLASS(LiveLook(LiveStyle.TILES, LiveColor.PLAIN, LiveBackground.DARK, 35, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  PAPER(LiveLook(LiveStyle.LIST, LiveColor.PLAIN, LiveBackground.LIGHT, 100, corners = 8, readings = listOf(Reading.CPU, Reading.RAM, Reading.POWER, Reading.NETWORK))),
  VIOLET(LiveLook(LiveStyle.ORBIT, LiveColor.OWN, LiveBackground.COLOR, 100, hue = 275, readings = listOf(Reading.BATTERY, Reading.RAM, Reading.CPU))),
  CLEAR(LiveLook(LiveStyle.BIG, LiveColor.PLAIN, LiveBackground.NONE, readings = listOf(Reading.BATTERY, Reading.CPU, Reading.RAM))),
  SUNSET(LiveLook(LiveStyle.CHART, LiveColor.OWN, LiveBackground.COLOR, 100, hue = 18, readings = listOf(Reading.RAM, Reading.CPU, Reading.BATTERY))),
  OCEAN(LiveLook(LiveStyle.BLOOM, LiveColor.BLUE, LiveBackground.COLOR, 100, readings = listOf(Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  FOREST(LiveLook(LiveStyle.RINGS, LiveColor.OWN, LiveBackground.DARK, 100, hue = 140, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  ROSE(LiveLook(LiveStyle.BLOOM, LiveColor.OWN, LiveBackground.LIGHT, 100, hue = 340, readings = listOf(Reading.BATTERY, Reading.RAM, Reading.POWER))),
  LAVENDER(LiveLook(LiveStyle.TILES, LiveColor.OWN, LiveBackground.LIGHT, 100, hue = 260, readings = listOf(Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP, Reading.POWER))),
  MIDNIGHT(LiveLook(LiveStyle.LIST, LiveColor.BLUE, LiveBackground.DARK, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.NETWORK))),
  NEON(LiveLook(LiveStyle.STEMS, LiveColor.OWN, LiveBackground.DARK, 100, hue = 165, readings = listOf(Reading.CPU, Reading.GPU, Reading.RAM, Reading.BATTERY))),
  MOSS(LiveLook(LiveStyle.BIG, LiveColor.OWN, LiveBackground.COLOR, 100, hue = 75, readings = listOf(Reading.RAM, Reading.BATTERY))),
  COPPER(LiveLook(LiveStyle.DOTS, LiveColor.OCHRE, LiveBackground.DARK, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.GPU, Reading.BATTERY))),
  CHERRY(LiveLook(LiveStyle.BIG, LiveColor.RED, LiveBackground.COLOR, 100, corners = 36, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY_TEMP))),
  SKY(LiveLook(LiveStyle.ORBIT, LiveColor.OWN, LiveBackground.LIGHT, 100, hue = 200, readings = listOf(Reading.BATTERY, Reading.RAM, Reading.CPU))),
  MONO(LiveLook(LiveStyle.RINGS, LiveColor.PLAIN, LiveBackground.DARK, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP))),
  INK(LiveLook(LiveStyle.BIG, LiveColor.PLAIN, LiveBackground.LIGHT, 100, corners = 0, readings = listOf(Reading.BATTERY, Reading.POWER, Reading.BATTERY_TEMP))),
  PULSE(LiveLook(LiveStyle.CHART, LiveColor.TEAL, LiveBackground.LIGHT, 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY_TEMP))),
  WHISPER(LiveLook(LiveStyle.LINE, LiveColor.PLAIN, LiveBackground.NONE, 0, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  TRAVEL(LiveLook(LiveStyle.LIST, LiveColor.OWN, LiveBackground.COLOR, 100, hue = 30, readings = listOf(Reading.BATTERY, Reading.POWER, Reading.NETWORK))),
  CHARGE(LiveLook(LiveStyle.BIG, LiveColor.TEAL, LiveBackground.DARK, 100, readings = listOf(Reading.POWER, Reading.BATTERY, Reading.BATTERY_TEMP))),
  SIGNAL(LiveLook(LiveStyle.BIG, LiveColor.BLUE, LiveBackground.DARK, 100, readings = listOf(Reading.NETWORK, Reading.BATTERY, Reading.RAM))),
  MEMORY(LiveLook(LiveStyle.BLOOM, LiveColor.TEAL, LiveBackground.COLOR, 100, readings = listOf(Reading.RAM, Reading.CPU_CLOCK, Reading.BATTERY))),
  ENGINE(LiveLook(LiveStyle.ORBIT, LiveColor.OCHRE, LiveBackground.DARK, 100, readings = listOf(Reading.CPU, Reading.GPU, Reading.RAM, Reading.BATTERY))),
  GRAPHICS(LiveLook(LiveStyle.RINGS, LiveColor.RED, LiveBackground.COLOR, 100, readings = listOf(Reading.GPU, Reading.GPU_TEMP, Reading.RAM))),
  FROST(LiveLook(LiveStyle.DOTS, LiveColor.PLAIN, LiveBackground.LIGHT, 45, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY))),
  SMOKE(LiveLook(LiveStyle.CHART, LiveColor.PLAIN, LiveBackground.DARK, 45, readings = listOf(Reading.RAM, Reading.BATTERY))),
  BLOCK(LiveLook(LiveStyle.TILES, LiveColor.MODE, LiveBackground.COLOR, 100, corners = 4, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.POWER))),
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
  /** What the next widget will look like. */
  val widgetLook: LiveLook = LivePreset.RINGS.look,
  /** The look of each widget on the home screen, by the number that Android gave it. */
  val widgets: Map<Int, LiveLook> = emptyMap(),
  /** Seconds between two updates of the widgets while the screen is on. 0: only when tapped and now and then. */
  val widgetSeconds: Int = 0,
) {
  /** Whether something has to run in the background for this. */
  val active: Boolean get() = overlay || widgetSeconds > 0

  /** How often the phone is read. */
  val readEveryMs: Long get() = if (overlay) intervalMs.coerceIn(500, 5000).toLong() else widgetSeconds.coerceAtLeast(1) * 1000L

  fun lookOf(widget: Int?): LiveLook = widgets[widget] ?: widgetLook

  /** Changes one widget, or the next one when [widget] is null. */
  fun withLook(widget: Int?, look: LiveLook): LiveSettings = if (widget == null) copy(widgetLook = look) else copy(widgets = widgets + (widget to look))

  /** New widgets keep the look that was chosen when they were added. */
  fun adopt(ids: Collection<Int>): LiveSettings = copy(widgets = ids.associateWith { widgetLook } + widgets)

  /** Restoring a phone gives the widgets new numbers. */
  fun renumbered(ids: Map<Int, Int>): LiveSettings = copy(widgets = widgets.mapKeys { (id, _) -> ids[id] ?: id })

  fun sanitized(): LiveSettings = copy(
    overlayLook = overlayLook.sanitized(), widgetLook = widgetLook.sanitized(), widgets = widgets.mapValues { it.value.sanitized() }, intervalMs = intervalMs.coerceIn(500, 5000),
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
