package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.live.LiveSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionTest {
  private val game = LiveSample.parse("cpu=40.0 clock=2400000 top=3000000 gpu=80.0 gpuclock=600000000 gputop=800000000 fps=58.0")!!
  private val settings = AutoProfileSettings(enabled = true, detect = true)

  private fun measured(declared: AppKind?): DetectionStep {
    var step = Detection().measure(Measurement(), declared, game)
    repeat(100) { if (step.found == null) step = Detection().measure(step.progress, declared, game) }
    return step
  }

  private fun decide(settings: AutoProfileSettings, found: FoundApp?, charging: Boolean = false, level: Int = 80, temp: Float = 33f) =
    AutoProfilePolicy.decide(settings, Profile.BALANCED, AutoInputs(level, charging, temp, "com.app", 12 * 60, 100_000, found), AutoState())

  @Test fun whatIsFoundIsKeptForAMonth() {
    val step = measured(AppKind.GAME)
    assertEquals(FoundApp(AppKind.GAME, hard = true, declared = true, AppWork(gpu = 60f, cpu = 32f, fps = 58f, swing = 0f)), step.found)
    val day = 24 * 3_600_000L
    val kept = Detection().with("game", step, now = day)
    assertEquals(step.found, kept.of("game", now = 30 * day))
    assertNull(kept.of("game", now = 32 * day))
    assertNull(kept.of("other", now = day))
    assertEquals(setOf("other"), kept.with("other", step, now = 40 * day).apps.keys)
    assertTrue(kept.model.containsKey(AppKind.GAME))
  }

  @Test fun anUnfinishedMeasurementChangesNothing() {
    val step = Detection().measure(Measurement(), null, game)
    assertNull(step.found)
    assertEquals(Detection(), Detection().with("game", step, now = 1))
  }

  @Test fun theModeWaitsBeforeItChanges() {
    val first = decide(settings, measured(null).found)
    assertNull(first.apply)
    assertEquals(Tune(Profile.PERFORMANCE), first.target)
    assertEquals(AutoReason.DETECTED, first.reason)
    assertEquals(10_000L, first.recheckInMs)
  }

  @Test fun whatTheUserAskedForWins() {
    val found = measured(null).found
    assertEquals(AutoReason.BASE, decide(settings.copy(detect = false), found).reason)
    assertEquals(AutoReason.APP, decide(settings.withApp("com.app", AppRule(Profile.BATTERY.code)), found).reason)
    assertEquals(AutoReason.CHARGING, decide(settings.copy(chargingProfile = Profile.BALANCED.code), found, charging = true).reason)
    assertEquals(AutoReason.LOW_BATTERY, decide(settings, found, level = 10).reason)
    assertEquals(AutoReason.THERMAL, decide(settings, found, temp = 45f).reason)
  }
}
