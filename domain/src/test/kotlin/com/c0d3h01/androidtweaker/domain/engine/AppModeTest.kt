package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModeTest {
  private val tuning = TuningSettings(heavyApps = setOf("a.game", "b.scaled"), lightApps = setOf("c.light"), scaledApps = setOf("b.scaled"))

  private fun state(name: String, answer: String): Pair<ModeState, Boolean> =
    AppMode.parse("mode $name $answer\n", tuning).getValue(name).let { it.state to it.canLower }

  /** These answers come from Android 17 and Android 13. */
  @Test fun androidsAnswersBecomeStates() {
    fun listed(current: String, vararg offers: String) = "x current mode: $current, available game modes: [${offers.joinToString(",")}]"
    assertEquals(ModeState.ON to false, state("a.game", listed("performance", "standard", "performance", "custom")))
    assertEquals(ModeState.OFF to false, state("a.game", listed("standard", "standard", "performance", "custom")))
    assertEquals(ModeState.UNSUPPORTED to true, state("a.game", listed("standard", "standard", "custom")))
    assertEquals(ModeState.UNSUPPORTED to false, state("a.game", "Game mode: performance not supported by a.game"))
    assertEquals(ModeState.NOT_A_GAME to false, state("a.game", "Package a.game is not of game type, to use the game mode commands"))
    assertEquals(ModeState.NOT_INSTALLED to false, state("a.game", "Package a.game is not found for user 0"))
    assertEquals(ModeState.LOWERED to true, state("b.scaled", listed("custom", "standard", "custom")))
    assertEquals(ModeState.NOT_LOWERED to true, state("b.scaled", listed("standard", "standard", "custom")))
    assertEquals(ModeState.UNSUPPORTED to false, state("c.light", listed("standard", "standard", "custom")))
    assertEquals(ModeState.ON to false, state("c.light", "current mode: battery"))
  }

  @Test fun anUnknownAnswerIsKeptInAndroidsWords() {
    val modes = AppMode.parse("mode a.game Error: something new\nother line", tuning)
    assertEquals(mapOf("a.game" to AppMode(ModeState.UNKNOWN, answer = "Error: something new")), modes)
  }

  @Test fun onlyHeavyAppsCanBeScaledAndTheFullResolutionComesBack() {
    assertTrue(tuning.copy(heavyApps = emptySet()).sanitized().scaledApps.isEmpty())
    val after = tuning.copy(scaledApps = emptySet())
    val undo = EngineCommand.AppsUnscale(listOf("b.scaled"))
    assertEquals(listOf(undo), FeatureTransitions.followUps(tuning, after))
    assertEquals(listOf(undo), FeatureTransitions.followUps(FeatureTransitions.outstanding(tuning, after, listOf(undo))!!, after))
  }

  @Test fun theFullResolutionIsNotForgottenWhenAGameMovesToTheBatteryApps() {
    val after = TuningSettings(heavyApps = setOf("a.game"), lightApps = setOf("b.scaled", "c.light"))
    val undo = EngineCommand.AppsUnscale(listOf("b.scaled"))
    assertEquals(listOf(undo), FeatureTransitions.followUps(tuning, after))
    assertEquals(listOf(undo), FeatureTransitions.followUps(FeatureTransitions.outstanding(tuning, after, listOf(undo))!!, after))
  }
}
