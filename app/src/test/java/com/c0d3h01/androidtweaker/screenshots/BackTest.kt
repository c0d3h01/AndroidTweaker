package com.c0d3h01.androidtweaker.screenshots

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.c0d3h01.androidtweaker.app.PageHost
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.app.openTopLevel
import com.c0d3h01.androidtweaker.app.openTopLevelOrDetail
import com.c0d3h01.androidtweaker.app.page
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Goes back as Android does it: with the button, and with a gesture. */
class BackTest : UiTest() {
  private lateinit var nav: NavHostController
  private lateinit var back: OnBackPressedDispatcher
  private var asked = 0

  @Before fun start() = show {
    nav = rememberNavController()
    back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
    PageHost(nav) { journey ->
      page<Route.Home>(journey) { Sheet("home", Color.Red) }
      page<Route.Tune>(journey) { Sheet("tune", Color.Green) }
      page<Route.Device>(journey) { Sheet("device", Color.Blue) }
      page<Route.Monitor>(journey) { Sheet("monitor", Color.White) }
      page<Route.Logs>(journey) {
        BackHandler { asked++ }
        Sheet("logs", Color.Yellow)
      }
    }
  }

  @Composable
  private fun Sheet(name: String, color: Color) = Box(Modifier.fillMaxSize().background(color)) { Text(name) }

  private fun go(step: () -> Unit) {
    compose.runOnIdle(step)
    compose.waitForIdle()
  }

  private fun swipe(progress: Float) = BackEventCompat(0f, 800f, progress, BackEventCompat.EDGE_LEFT)

  /** Away from the edges, which a page that steps back leaves free, and from the middle, where a flower closes. */
  private fun color() = compose.onRoot().captureToImage().toPixelMap().let { it[it.width / 8, it.height * 7 / 8] }

  private fun rests(name: String, color: Color) {
    compose.onNodeWithText(name).assertIsDisplayed()
    listOf("home", "tune", "device", "monitor", "logs").filter { it != name }.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    assertEquals(color, color())
  }

  @Test fun theButtonClosesAPage() {
    go { nav.openTopLevelOrDetail(Route.Device) }
    rests("device", Color.Blue)
    go { back.onBackPressed() }
    rests("home", Color.Red)
  }

  /** The whole point: nobody should see which of the two buttons was used. */
  @Test fun androidMovesAPageAsTheAppDoes() {
    fun frames(leave: () -> Unit): List<List<Color>> {
      go { nav.openTopLevelOrDetail(Route.Device) }
      compose.mainClock.autoAdvance = false
      compose.runOnUiThread(leave)
      val seen = List(8) {
        compose.mainClock.advanceTimeBy(80)
        val picture = compose.onRoot().captureToImage().toPixelMap()
        (1..15).flatMap { y -> (1..7).map { x -> picture[picture.width * x / 8, picture.height * y / 16] } }
      }
      compose.mainClock.autoAdvance = true
      rests("home", Color.Red)
      return seen
    }
    val app = frames { nav.popBackStack() }
    assertEquals(app, frames { back.onBackPressed() })
    assertEquals(app, frames {
      back.dispatchOnBackStarted(swipe(0f))
      back.dispatchOnBackProgressed(swipe(0.7f))
      back.onBackPressed()
    })
    // It moves at all: the page is there at first, and gone at the end.
    assertEquals(true, Color.Red !in app.first() || app.first() != app.last())
  }

  @Test fun aPageStaysWhileAFingerDecides() {
    go { nav.openTopLevelOrDetail(Route.Device) }
    go { back.dispatchOnBackStarted(swipe(0f)) }
    go { back.dispatchOnBackProgressed(swipe(0.9f)) }
    rests("device", Color.Blue)
    go { back.onBackPressed() }
    rests("home", Color.Red)
  }

  @Test fun aPageCanAskFirst() {
    go { nav.openTopLevelOrDetail(Route.Logs) }
    go { back.onBackPressed() }
    rests("logs", Color.Yellow)
    assertEquals(1, asked)
  }

  @Test fun aButtonThatStartsAGestureClosesAPage() {
    go { nav.openTopLevelOrDetail(Route.Device) }
    go { back.dispatchOnBackStarted(swipe(0f)) }
    go { back.onBackPressed() }
    rests("home", Color.Red)
  }

  @Test fun aGestureThatIsTakenBackKeepsThePage() {
    go { nav.openTopLevelOrDetail(Route.Device) }
    go { back.dispatchOnBackStarted(swipe(0f)) }
    go { back.dispatchOnBackProgressed(swipe(0.6f)) }
    go { back.dispatchOnBackCancelled() }
    rests("device", Color.Blue)
    go { back.onBackPressed() }
    rests("home", Color.Red)
  }

  @Test fun aTabFadesOffHome() {
    go { nav.openTopLevel(Route.Tune) }
    rests("tune", Color.Green)
    go { back.onBackPressed() }
    rests("home", Color.Red)
  }

  @Test fun backTwiceInARowEndsAtRest() {
    go { nav.openTopLevel(Route.Tune) }
    go { nav.openTopLevelOrDetail(Route.Device) }
    go { nav.openTopLevelOrDetail(Route.Monitor) }
    compose.mainClock.autoAdvance = false
    repeat(3) {
      compose.runOnUiThread { back.dispatchOnBackStarted(swipe(0f)) }
      compose.mainClock.advanceTimeBy(48)
      compose.runOnUiThread { back.onBackPressed() }
      compose.mainClock.advanceTimeBy(80)
    }
    compose.mainClock.autoAdvance = true
    rests("home", Color.Red)
  }
}
