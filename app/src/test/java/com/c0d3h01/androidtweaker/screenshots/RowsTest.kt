package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import org.junit.Assert.assertTrue
import org.junit.Test

class RowsTest : UiTest() {
  @Test fun rowsAreCompactButEasyToTap() {
    show { Section { NavRow("Swappiness", Modifier.testTag("row"), value = "Default") {} } }
    val row = compose.onNodeWithTag("row").assertHeightIsAtLeast(46.dp)
    assertTrue(bounds(row).let { it.bottom - it.top } <= 50.dp)
  }

  @Test fun theTitleTakesOneLineAndIsTheOnlyHeading() {
    show { Page("Tweaks") { item { Box(Modifier.size(20.dp).testTag("first")) } } }
    compose.onAllNodes(isHeading()).assertCountEquals(1)
    assertTrue(bounds(compose.onNodeWithTag("first")).top <= 80.dp)
  }

  @Test fun tabsReportTheSelectedOne() {
    show {
      var selected by remember { mutableIntStateOf(0) }
      PageTabs(listOf("Live", "Health"), selected) { selected = it }
    }
    compose.onNodeWithText("Health").performClick().assertIsSelected()
  }

  @Test fun runningActionCannotStartTwice() {
    show { ActionRow("Free RAM", running = true) {} }
    compose.onNodeWithText("Free RAM").assertIsNotEnabled()
  }
}
