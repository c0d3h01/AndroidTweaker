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
  fun adopt(ids: Collection<Int>, look: LiveLook = widgetLook): LiveSettings = copy(widgets = ids.associateWith { look } + widgets)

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
