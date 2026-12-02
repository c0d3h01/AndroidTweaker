package com.c0d3h01.androidtweaker.core.common

import android.content.Context
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Locale- and 12/24h-aware time text. */
object TimeText {
  fun clock(context: Context, at: Long = System.currentTimeMillis()): String =
    DateFormat.getTimeFormat(context).format(Date(at))

  fun clockWithSeconds(context: Context, at: Long): String = format(context, null, at, seconds = true)

  fun dateTime(context: Context, at: Long = System.currentTimeMillis()): String = format(context, "yMd", at, seconds = true)

  fun dateClock(context: Context, at: Long): String = format(context, "MMMd", at, seconds = false)

  private fun format(context: Context, date: String?, at: Long, seconds: Boolean): String {
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val hour = if (DateFormat.is24HourFormat(context)) "H" else "h"
    val skeleton = listOfNotNull(date, "${hour}m", if (seconds) "s" else null).joinToString("")
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(at))
  }
}
