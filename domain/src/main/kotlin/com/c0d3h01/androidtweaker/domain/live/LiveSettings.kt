package com.c0d3h01.androidtweaker.domain.live

import kotlinx.serialization.Serializable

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
