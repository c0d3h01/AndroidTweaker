package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class StatGridTest : UiTest() {
  private val stats = listOf(Stat("CPU speed", "67%"), Stat("CPU temp", "47.5 °C"), Stat("Memory", "10.0 GB / 16.0 GB"))

  @Test @Config(qualifiers = "w320dp-h800dp-xhdpi") fun longValuesGetTheirOwnLineOnSmallPhones() {
    RuntimeEnvironment.setFontScale(1.3f)
    show { StatGrid(stats) }
    // One text, not one per character.
    val memory = text("10.0 GB / 16.0 GB").assertIsDisplayed()
    assertTrue(bounds(memory).right <= 320.dp)
    assertTrue(top("Memory") > top("CPU speed"))
  }

  @Test fun shortValuesShareARow() {
    show { StatGrid(stats.take(2) + Stat("Memory", "10 / 16 GB")) }
    assertEquals(top("CPU speed"), top("Memory"))
  }
}
