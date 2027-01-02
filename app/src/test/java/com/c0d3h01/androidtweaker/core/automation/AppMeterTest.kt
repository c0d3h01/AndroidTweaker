package com.c0d3h01.androidtweaker.core.automation

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.c0d3h01.androidtweaker.Saved
import com.c0d3h01.androidtweaker.core.data.store.DetectionStore
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.tuning.AppKind
import com.c0d3h01.androidtweaker.domain.tuning.Detection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AppMeterTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val store = DetectionStore(Saved(Detection()))
  private val sample = LiveSample.parse("cpu=40.0 clock=2400000 top=3000000 gpu=80.0 gpuclock=600000000 gputop=800000000 fps=58.0")!!
  private var reading = 0
  private val samples = flow {
    reading++
    try {
      while (true) {
        delay(5_000)
        emit(sample)
      }
    } finally {
      reading--
    }
  }

  private fun install(name: String, kind: Int) = shadowOf(context.packageManager).installPackage(
    PackageInfo().apply {
      packageName = name
      applicationInfo = ApplicationInfo().apply { packageName = name; category = kind }
    },
  )

  @Test fun aGameIsKnownAfterAMinuteAndThenNothingIsMeasured() = runTest {
    install("game", ApplicationInfo.CATEGORY_GAME)
    val meter = AppMeter(context, store, backgroundScope) { samples }
    meter.follow("game")
    advanceTimeBy(60_001)
    assertNull(meter.found("game"))
    advanceTimeBy(5_000)
    assertEquals(AppKind.GAME, meter.found("game")?.kind)
    assertEquals(0, reading)
  }

  @Test fun shortVisitsAddUpAndLeavingStopsTheReader() = runTest {
    install("game", ApplicationInfo.CATEGORY_GAME)
    val meter = AppMeter(context, store, backgroundScope) { samples }
    meter.follow("game")
    advanceTimeBy(35_001)
    assertEquals(1, reading)
    meter.follow(null)
    advanceTimeBy(10)
    assertEquals(0, reading)
    assertNull(meter.found("game"))
    meter.follow("game")
    advanceTimeBy(35_001)
    assertNotNull(meter.found("game"))
  }

  @Test fun anAppThatTellsNothingIsGuessedAndTeachesNothing() = runTest {
    install("other", ApplicationInfo.CATEGORY_UNDEFINED)
    val meter = AppMeter(context, store, backgroundScope) { samples }
    meter.follow("other")
    advanceTimeBy(130_000)
    assertEquals(false, meter.found("other")?.declared)
    assertEquals(emptyMap<Any, Any>(), store.current().model)
  }

  @Test fun itNeverMeasuresItself() = runTest {
    AppMeter(context, store, backgroundScope) { samples }.follow(context.packageName)
    advanceTimeBy(10_000)
    assertEquals(0, reading)
  }
}
