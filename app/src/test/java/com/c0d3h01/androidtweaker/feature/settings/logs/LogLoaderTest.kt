package com.c0d3h01.androidtweaker.feature.settings.logs

import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LogLoaderTest {
  private val slow = LogSource.entries.first()
  private val quick = LogSource.entries.last()

  @Test
  fun aSlowerEarlierLoadNeverReplacesTheSelectedLog() = runTest {
    val loader = LogLoader(this) { source ->
      delay(if (source == slow) 1_000 else 100)
      LogResult.Missing(source)
    }
    loader.load(slow)
    runCurrent()
    loader.load(quick)
    runCurrent()
    assertEquals(LogState(loading = true), loader.state.value)
    advanceTimeBy(101)
    assertEquals(LogState(LogResult.Missing(quick)), loader.state.value)
    advanceUntilIdle()
    assertEquals(LogState(LogResult.Missing(quick)), loader.state.value)
  }

  @Test
  fun refreshKeepsTheSameLogOnScreen() = runTest {
    val loader = LogLoader(this) { LogResult.Missing(it) }
    loader.load(quick)
    advanceUntilIdle()
    loader.load(quick)
    assertEquals(LogState(LogResult.Missing(quick), loading = true), loader.state.value)
  }
}
