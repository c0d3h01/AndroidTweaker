package com.c0d3h01.androidtweaker.core.common

import android.text.format.DateUtils
import android.content.Context
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Locale- and 12/24h-aware time text. */
object TimeText {
  fun clock(context: Context, at: Long = System.currentTimeMillis()): String =
    DateFormat.getTimeFormat(context).format(Date(at))

  fun dateTime(context: Context, at: Long = System.currentTimeMillis()): String = format(context, "yMd", at, seconds = true)

  /** Such as "Yesterday 10:30 PM", or the date for an older time. */
  fun dayClock(context: Context, at: Long, now: Long = System.currentTimeMillis()): String {
    val day = DateUtils.DAY_IN_MILLIS
    return if (DateUtils.isToday(at) || DateUtils.isToday(at + day)) "${DateUtils.getRelativeTimeSpanString(at, now, day)} ${clock(context, at)}" else dateClock(context, at)
  }

  fun dateClock(context: Context, at: Long): String = format(context, "MMMd", at, seconds = false)

  private fun format(context: Context, date: String, at: Long, seconds: Boolean): String {
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val hour = if (DateFormat.is24HourFormat(context)) "H" else "h"
    val skeleton = date + "${hour}m" + if (seconds) "s" else ""
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(at))
  }
}
