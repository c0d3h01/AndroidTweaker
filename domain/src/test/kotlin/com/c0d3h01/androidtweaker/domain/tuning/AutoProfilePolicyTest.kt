package com.c0d3h01.androidtweaker.domain.tuning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoProfilePolicyTest {
  private val game = "com.example.game"
  private val reader = "com.example.reader"
  private val rules = AutoProfileSettings(
    enabled = true,
    performanceApps = setOf(game),
    batteryApps = setOf(reader),
    lowBattery = 20,
    thermalLimit = 42,
  )

  private fun inputs(
    now: Long,
    level: Int = 80,
    charging: Boolean = false,
    temp: Float? = 33f,
    app: String? = null,
    minute: Int = 12 * 60,
  ) = AutoInputs(level, charging, temp, app, minute, now)

  @Test
  fun noRuleKeepsTheBaseWithoutApplying() {
    val d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(0), AutoState())
    assertNull(d.apply)
    assertEquals(AutoReason.BASE, d.reason)
  }

  @Test
  fun openingARuleAppSwitchesAfterForegroundSettles() {
    val first = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(1_000, app = game), AutoState(Tune(Profile.BALANCED), since = 900))
    assertNull(first.apply)
    assertEquals(4_000L, first.recheckInMs)
    val d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(5_000, app = game), first.state)
    assertEquals(Tune(Profile.PERFORMANCE), d.apply)
    assertEquals(AutoReason.APP, d.reason)
  }

  @Test
  fun leavingTheAppSettlesBeforeRevertingSoAGlanceCostsNothing() {
    var state = AutoState(Tune(Profile.PERFORMANCE), AutoReason.APP, since = 0)
    // Pull down the shade for a few seconds: the launcher is foreground, but not for long.
    var d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(60_000, app = "launcher"), state)
    assertNull(d.apply)
    assertEquals(10_000L, d.recheckInMs)
    state = d.state
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(64_000, app = game), state)
    assertNull(d.apply)
    assertNull(d.state.pending)
    // Really gone: revert after the settle time.
    state = d.state
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(70_000), state)
    state = d.state
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(80_000), state)
    assertEquals(Tune(Profile.BALANCED), d.apply)
    assertEquals(AutoReason.BASE, d.reason)
  }

  @Test
  fun dwellLimitsNonUrgentSwitchRate() {
    val state = AutoState(Tune(Profile.PERFORMANCE), AutoReason.APP, since = 0, pending = Tune(Profile.BALANCED), pendingSince = 2_000)
    val d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(15_000), state)
    assertNull(d.apply)
    assertEquals(15_000L, d.recheckInMs)
  }

  @Test
  fun heatOverridesEverythingAndReleasesWithHysteresis() {
    var d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(1_000, temp = 42.5f, app = game), AutoState(Tune(Profile.PERFORMANCE), AutoReason.APP, since = 900))
    assertEquals(Tune(Profile.BATTERY), d.apply)
    assertEquals(AutoReason.THERMAL, d.reason)
    // 40 °C is under the limit but not 3 °C under it: stay held.
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(120_000, temp = 40f, app = game), d.state)
    assertNull(d.apply)
    assertTrue(d.state.thermalHold)
    // Cooled to 38.9 °C: the game gets Performance after the foreground debounce.
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(240_000, temp = 38.9f, app = game), d.state)
    assertNull(d.apply)
    assertFalse(d.state.thermalHold)
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(244_000, temp = 38.9f, app = game), d.state)
    assertEquals(Tune(Profile.PERFORMANCE), d.apply)
  }

  @Test
  fun lowBatteryHoldsUntilChargedPastTheBand() {
    var d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(0, level = 20), AutoState(Tune(Profile.BALANCED), since = -60_000))
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(20_000, level = 20), d.state)
    assertEquals(Tune(Profile.BATTERY), d.apply)
    assertEquals(AutoReason.LOW_BATTERY, d.reason)
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(600_000, level = 23), d.state)
    assertTrue(d.state.lowHold)
    assertEquals(AutoReason.LOW_BATTERY, d.reason)
    // Plugging in lifts the hold.
    d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(700_000, level = 23, charging = true), d.state)
    assertFalse(d.state.lowHold)
    assertEquals(AutoReason.BASE, d.reason)
  }

  @Test
  fun batteryAppsWinOverPerformanceForTheSamePackage() {
    val both = rules.copy(performanceApps = setOf(game, reader))
    val first = AutoProfilePolicy.decide(both, Profile.BALANCED, inputs(0, app = reader), AutoState(Tune(Profile.BALANCED), since = -60_000))
    val d = AutoProfilePolicy.decide(both, Profile.BALANCED, inputs(4_000, app = reader), first.state)
    assertEquals(Tune(Profile.BATTERY), d.apply)
  }

  @Test
  fun nightWindowCrossesMidnightAndChargingProfileIsLowestRule() {
    val night = rules.copy(night = true, nightStart = 23 * 60, nightEnd = 7 * 60, chargingProfile = Profile.PERFORMANCE.code)
    val idle = AutoState(Tune(Profile.BALANCED), since = -60_000)
    val reasons = listOf(23 * 60 + 30, 3 * 60, 7 * 60).map { AutoProfilePolicy.decide(night, Profile.BALANCED, inputs(0, minute = it), idle).reason }
    assertEquals(listOf(AutoReason.NIGHT, AutoReason.NIGHT, AutoReason.BASE), reasons)
    val atNight = AutoProfilePolicy.decide(night, Profile.BALANCED, inputs(0, charging = true, minute = 2 * 60), idle)
    assertEquals(AutoReason.NIGHT, atNight.reason)
    val evening = AutoProfilePolicy.decide(night, Profile.BALANCED, inputs(0, charging = true, minute = 20 * 60), idle)
    assertEquals(AutoReason.CHARGING, evening.reason)
    assertEquals(Tune(Profile.PERFORMANCE), evening.target)
  }

  @Test
  fun settingsAreClampedAndCleaned() {
    val s = AutoProfileSettings(performanceApps = setOf("bad name", game), lowBattery = 90, thermalLimit = 10, nightStart = -60, chargingProfile = 3).sanitized()
    assertEquals(mapOf(game to AppRule(Profile.PERFORMANCE.code)), s.apps)
    assertEquals(50, s.lowBattery)
    assertEquals(36, s.thermalLimit)
    assertEquals(23 * 60, s.nightStart)
    assertEquals(-1, s.chargingProfile)
  }

  @Test
  fun anUnfinishedApplyIsRepeatedEvenForTheSameProfile() {
    val state = AutoState(Tune(Profile.BALANCED), unfinished = true, since = 0)
    val waiting = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(60_000), state)
    assertNull(waiting.apply)
    val d = AutoProfilePolicy.decide(rules, Profile.BALANCED, inputs(70_000), waiting.state)
    assertEquals(Tune(Profile.BALANCED), d.apply)
    assertFalse(d.state.unfinished)
  }

  @Test
  fun theTwoOldAppListsBecomeRules() {
    val old = AutoProfileSettings(performanceApps = setOf(game, reader), batteryApps = setOf(reader))
    assertTrue(old.hasLegacyApps)
    val now = old.sanitized()
    assertFalse(now.hasLegacyApps)
    assertEquals(mapOf(game to AppRule(Profile.PERFORMANCE.code), reader to AppRule(Profile.BATTERY.code)), now.apps)
    assertEquals(now, now.sanitized())
  }

  @Test
  fun aRuleCanAddARefreshRateAndCpuLimitToTheOwnProfile() {
    val custom = AutoProfileSettings(enabled = true).withApp(game, AppRule(refreshHz = 120, cpuCeiling = 90))
    val first = AutoProfilePolicy.decide(custom, Profile.BALANCED, inputs(0, app = game), AutoState(Tune(Profile.BALANCED)))
    val d = AutoProfilePolicy.decide(custom, Profile.BALANCED, inputs(4_000, app = game), first.state)
    assertEquals(Tune(Profile.BALANCED, 120, 90), d.apply)
    // Same profile, but the additions still have to go when the app closes.
    val left = AutoProfilePolicy.decide(custom, Profile.BALANCED, inputs(60_000), d.state)
    assertEquals(Tune(Profile.BALANCED), AutoProfilePolicy.decide(custom, Profile.BALANCED, inputs(70_000), left.state).apply)
  }

  @Test
  fun heatDropsWhatARuleAdded() {
    val custom = rules.withApp(game, AppRule(Profile.PERFORMANCE.code, refreshHz = 120))
    val playing = AutoState(Tune(Profile.PERFORMANCE, 120), AutoReason.APP)
    assertEquals(Tune(Profile.BATTERY), AutoProfilePolicy.decide(custom, Profile.BALANCED, inputs(1_000, temp = 45f, app = game), playing).apply)
  }

  @Test
  fun rulesAreClampedAndEmptyOnesRemoved() {
    val s = AutoProfileSettings(apps = mapOf(game to AppRule(3, 999, 5), reader to AppRule(), "bad name" to AppRule(1))).sanitized()
    assertEquals(mapOf(game to AppRule(-1, 240, 20)), s.apps)
    assertTrue(s.withApp(game, AppRule()).apps.isEmpty())
  }

  @Test
  fun aBatteryThatWontLastIsSavedUntilTheChosenTime() {
    val until = rules.copy(lastsUntil = 22 * 60)
    fun at(minute: Int, level: Int, pace: Float?, state: AutoState = AutoState(), charging: Boolean = false) =
      AutoProfilePolicy.decide(until, Profile.BALANCED, inputs(0, level = level, charging = charging, minute = minute).copy(pace = pace), state)
    // Ten hours at 5% an hour need more than half of the battery.
    assertEquals(AutoReason.BASE, at(12 * 60, 60, 5f).reason)
    val saving = at(12 * 60, 50, 5f)
    assertEquals(AutoReason.WONT_LAST, saving.reason)
    assertEquals(Tune(Profile.BATTERY), saving.target)
    // Saving makes the drain smaller, and that must not end it.
    assertEquals(AutoReason.WONT_LAST, at(13 * 60, 49, 2f, saving.state).reason)
    assertEquals(AutoReason.BASE, at(13 * 60, 49, 2f, saving.state, charging = true).reason)
    assertEquals(AutoReason.BASE, at(22 * 60, 40, 2f, saving.state).reason)
    // Nothing is guessed, and the night before doesn't count.
    assertEquals(AutoReason.BASE, at(12 * 60, 50, null).reason)
    assertEquals(AutoReason.BASE, at(23 * 60, 50, 5f).reason)
    assertEquals(-1, rules.copy(lastsUntil = 5_000).sanitized().lastsUntil)
  }
}
