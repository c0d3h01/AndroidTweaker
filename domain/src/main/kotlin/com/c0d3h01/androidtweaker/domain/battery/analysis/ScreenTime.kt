package com.c0d3h01.androidtweaker.domain.battery.analysis

enum class ScreenEventType { SHOWN, HIDDEN, SCREEN_OFF }

/** One change of what is on screen. [activity] tells the screens of one app apart. */
data class ScreenEvent(val at: Long, val type: ScreenEventType, val packageName: String = "", val activity: String? = null)

/**
 * How long each app was on screen between [since] and [now]. [events] are in order
 * and may start before [since], so that an app already open then counts from there.
 */
fun screenTime(events: Sequence<ScreenEvent>, since: Long, now: Long): Map<String, Long> {
  val total = mutableMapOf<String, Long>()
  val visible = mutableMapOf<String, MutableSet<String?>>()
  val shownAt = mutableMapOf<String, Long>()
  fun close(name: String, at: Long) {
    visible.remove(name)
    val from = shownAt.remove(name) ?: return
    val time = at.coerceAtMost(now) - from.coerceAtLeast(since)
    if (time > 0) total[name] = (total[name] ?: 0L) + time
  }
  for (event in events) {
    val name = event.packageName
    when (event.type) {
      ScreenEventType.SHOWN -> {
        visible.getOrPut(name, ::mutableSetOf) += event.activity
        shownAt.getOrPut(name) { event.at }
      }
      ScreenEventType.HIDDEN -> visible[name]?.let {
        it -= event.activity
        if (it.isEmpty()) close(name, event.at)
      }
      ScreenEventType.SCREEN_OFF -> shownAt.keys.toList().forEach { close(it, event.at) }
    }
  }
  shownAt.keys.toList().forEach { close(it, now) }
  return total
}
