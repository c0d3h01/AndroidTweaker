package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

enum class ScreenEventType { SHOWN, HIDDEN, SCREEN_OFF }

/** One change of what is on screen. [activity] tells the screens of one app apart. */
@Serializable
data class ScreenEvent(val at: Long, val type: ScreenEventType, val packageName: String = "", val activity: String? = null)

@Serializable
private data class Screen(val events: List<ScreenEvent>, val since: Long, val now: Long)

/**
 * How long each app was on screen between [since] and [now]. [events] are in order
 * and may start before [since], so that an app already open then counts from there.
 */
fun screenTime(events: Sequence<ScreenEvent>, since: Long, now: Long): Map<String, Long> = Screen(events.toList(), since, now).asked("screenTime")
