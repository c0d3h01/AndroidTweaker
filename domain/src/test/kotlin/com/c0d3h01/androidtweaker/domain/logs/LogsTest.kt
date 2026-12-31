package com.c0d3h01.androidtweaker.domain.logs

import org.junit.Assert.assertEquals
import org.junit.Test

class LogsTest {
  @Test
  fun aRunWithoutFailuresIsNotAnError() {
    assertEquals(LogLevel.INFO, LogQuery.rate(listOf("summary: written=4 unchanged=2 missing=0 failed=0")).single().level)
    assertEquals(LogLevel.ERROR, LogQuery.rate(listOf("summary: written=4 unchanged=2 missing=0 failed=3")).single().level)
  }

  @Test
  fun systemLinesUseAndroidsOwnRating() {
    val lines = "12-26 13:17:19.941  9627  9627 I Tag: no error here\n12-26 13:17:19.941  9627  9627 E Tag: started\n--------- beginning of main"
    val result = LogQuery.parse(LogSource.SYSTEM, lines) as LogResult.Lines
    assertEquals(listOf(LogLevel.INFO, LogLevel.ERROR, LogLevel.INFO), result.lines.map { it.level })
  }
}
