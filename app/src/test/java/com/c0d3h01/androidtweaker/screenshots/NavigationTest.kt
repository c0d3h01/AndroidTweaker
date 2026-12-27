package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.app.openTopLevel
import com.c0d3h01.androidtweaker.app.openTopLevelOrDetail
import com.c0d3h01.androidtweaker.app.selectTopLevel
import org.junit.Before
import org.junit.Test

class NavigationTest : UiTest() {
  private lateinit var nav: NavHostController

  @Before fun start() = show {
    nav = rememberNavController()
    NavHost(nav, Route.Home) {
      composable<Route.Home> { Text("home") }
      composable<Route.Tune> { Text("tab ${it.toRoute<Route.Tune>().tab}") }
      composable<Route.Feature> { Text("page ${it.toRoute<Route.Feature>().category}") }
      composable<Route.Battery> { Text("battery") }
      composable<Route.Device> { Text("device") }
      composable<Route.Monitor> { Text("monitor") }
    }
  }

  private fun go(step: NavHostController.() -> Unit) = compose.runOnIdle { nav.step() }
  private fun shows(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

  @Test fun editOpensProfilesAfterLeavingOnFeatures() {
    go { openTopLevel(Route.Tune(1)) }
    go { selectTopLevel(TopLevel.HOME) }
    shows("home")
    go { openTopLevelOrDetail(Route.Tune(0)) }
    shows("tab 0")
  }

  @Test fun theBarBringsBackWhereTheUserLeftOff() {
    go { openTopLevel(Route.Tune(1)) }
    go { openTopLevelOrDetail(Route.Feature("HEAT")) }
    go { selectTopLevel(TopLevel.BATTERY) }
    go { selectTopLevel(TopLevel.TUNE) }
    shows("page HEAT")
  }

  @Test fun tweaksReturnsFromAPageToTheList() {
    go { selectTopLevel(TopLevel.TUNE) }
    go { openTopLevelOrDetail(Route.Feature("HEAT")) }
    go { selectTopLevel(TopLevel.TUNE) }
    shows("tab -1")
  }

  /** Heat links to the Live monitor, which belongs to Home. */
  @Test fun tweaksReturnsToTheListFromTheMonitorToo() {
    go { selectTopLevel(TopLevel.TUNE) }
    go { openTopLevelOrDetail(Route.Feature("HEAT")) }
    go { openTopLevelOrDetail(Route.Monitor) }
    go { selectTopLevel(TopLevel.TUNE) }
    shows("tab -1")
  }

  @Test fun homeKeepsWhatIsOpenInTweaks() {
    go { selectTopLevel(TopLevel.TUNE) }
    go { openTopLevelOrDetail(Route.Feature("HEAT")) }
    go { selectTopLevel(TopLevel.HOME) }
    go { selectTopLevel(TopLevel.TUNE) }
    shows("page HEAT")
  }

  @Test fun homeReturnsFromAPageToHome() {
    go { openTopLevelOrDetail(Route.Device) }
    go { selectTopLevel(TopLevel.HOME) }
    go { selectTopLevel(TopLevel.HOME) }
    shows("home")
    go { selectTopLevel(TopLevel.BATTERY) }
    go { selectTopLevel(TopLevel.HOME) }
    shows("home")
  }
}
