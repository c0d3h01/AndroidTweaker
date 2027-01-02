package com.c0d3h01.androidtweaker.app

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.battery.BatteryAlertsScreen
import com.c0d3h01.androidtweaker.feature.battery.BatteryScreen
import com.c0d3h01.androidtweaker.feature.device.DeviceScreen
import com.c0d3h01.androidtweaker.feature.device.MonitorScreen
import com.c0d3h01.androidtweaker.feature.home.HomeScreen
import com.c0d3h01.androidtweaker.feature.live.LiveScreen
import com.c0d3h01.androidtweaker.feature.live.WidgetScreen
import com.c0d3h01.androidtweaker.feature.scripts.ScriptScreen
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsScreen
import com.c0d3h01.androidtweaker.feature.settings.SettingsScreen
import com.c0d3h01.androidtweaker.feature.settings.logs.DiagnosticsScreen
import com.c0d3h01.androidtweaker.feature.settings.logs.LogsScreen
import com.c0d3h01.androidtweaker.feature.settings.look.IconScreen
import com.c0d3h01.androidtweaker.feature.settings.look.PatternScreen
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.TuneScreen
import com.c0d3h01.androidtweaker.feature.tune.advanced.AdvancedScreen
import com.c0d3h01.androidtweaker.feature.tune.advanced.GroupsScreen
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRuleScreen
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRulesScreen
import com.c0d3h01.androidtweaker.feature.tune.automatic.SmartScreen
import com.c0d3h01.androidtweaker.feature.tune.pages.FeatureScreen
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepingAppsScreen
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.flower
import kotlin.math.hypot
import kotlin.math.max

/** Which way the user goes, and where they touched. Each page opens from that spot and closes into it. */
internal class Journey {
  /** [SWITCH] to another tab, [RETURN] from a tab to Home, [OPEN] a page and go [BACK] from it. */
  enum class Way { SWITCH, RETURN, OPEN, BACK }

  var way by mutableStateOf(Way.SWITCH)
  var touch = Offset.Unspecified
  private val origins = mutableMapOf<String, Offset>()

  fun origin(entry: NavBackStackEntry) = origins.getOrPut(entry.id) { touch }
}

@Composable
internal fun Pages(nav: NavHostController) = PageHost(nav) { journey -> pages(nav, journey) }

@Composable
internal fun PageHost(nav: NavHostController, build: NavGraphBuilder.(Journey) -> Unit) {
  val journey = remember { Journey() }
  Box(
    Modifier.fillMaxSize().pointerInput(journey) {
      awaitPointerEventScope {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          if (event.type == PointerEventType.Press) journey.touch = event.changes.first().position
        }
      }
    },
  ) {
    fun way(from: NavBackStackEntry, to: NavBackStackEntry, back: Boolean) {
      val tabs = from.isTopLevel() && to.isTopLevel()
      journey.way = if (tabs) if (back) Journey.Way.RETURN else Journey.Way.SWITCH else if (back) Journey.Way.BACK else Journey.Way.OPEN
    }
    // The pages move themselves. These only say which way, and keep both until the last one is at rest.
    NavHost(
      nav, Route.Home,
      enterTransition = { way(initialState, targetState, back = false); EnterTransition.None },
      exitTransition = { way(initialState, targetState, back = false); ExitTransition.KeepUntilTransitionsFinished },
      popEnterTransition = { way(initialState, targetState, back = true); EnterTransition.None },
      popExitTransition = { way(initialState, targetState, back = true); ExitTransition.KeepUntilTransitionsFinished },
    ) { build(journey) }
    AndroidBack(nav)
  }
}

/**
 * Android's back button and gesture do what the back button of a page does, with the same motion.
 * NavHost has a motion of its own for them, which it leads by the finger. This comes after it, so it is asked first.
 */
@Composable
private fun AndroidBack(nav: NavHostController) {
  // Read here and not in the effect, so that every new page sets it again.
  val canLeave = nav.currentBackStackEntryAsState().value != null && nav.previousBackStackEntry != null
  val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return
  val callback = remember(nav) {
    object : OnBackPressedCallback(false) {
      override fun handleOnBackPressed() {
        nav.popBackStack()
      }
    }
  }
  SideEffect { callback.isEnabled = canLeave }
  // Not bound to the lifecycle: a new start would move it above the pages, which may want to ask before they close.
  DisposableEffect(dispatcher, callback) {
    dispatcher.addCallback(callback)
    onDispose { callback.remove() }
  }
}

private fun NavGraphBuilder.pages(nav: NavHostController, journey: Journey) {
  page<Route.Home>(journey) { HomeScreen(nav::openTopLevelOrDetail) }
  page<Route.Tune>(journey) { TuneScreen(nav::openTopLevelOrDetail) }
  page<Route.Battery>(journey) { BatteryScreen({ nav.openTopLevelOrDetail(Route.BatteryAlerts) }, it.toRoute<Route.Battery>().showHealth) }
  page<Route.Settings>(journey) { SettingsScreen(nav::openTopLevelOrDetail) }

  page<Route.Smart>(journey) { SmartScreen(nav::popBackStack, nav::openTopLevelOrDetail) }
  page<Route.Advanced>(journey) { AdvancedScreen(nav::popBackStack, nav::openTopLevelOrDetail) }
  page<Route.Groups>(journey) { GroupsScreen(Profile.fromCode(it.toRoute<Route.Groups>().code) ?: Profile.BALANCED, nav::popBackStack) }
  page<Route.Feature>(journey) { FeatureScreen(FeatureCategory.valueOf(it.toRoute<Route.Feature>().category), nav::popBackStack, nav::openTopLevelOrDetail) }
  page<Route.AppRules>(journey) { AppRulesScreen(nav::popBackStack, { name -> nav.openTopLevelOrDetail(Route.AppRule(name)) }) }
  page<Route.AppRule>(journey) { AppRuleScreen(it.toRoute<Route.AppRule>().packageName, nav::popBackStack) }
  page<Route.SleepingApps>(journey) { SleepingAppsScreen(nav::popBackStack) }
  page<Route.Live>(journey) { LiveScreen(nav::popBackStack, { nav.openTopLevelOrDetail(Route.Widget) }, it.toRoute<Route.Live>().widgets) }
  page<Route.Widget>(journey) { WidgetScreen(nav::popBackStack) }
  page<Route.Scripts>(journey) { ScriptsScreen(nav::popBackStack, nav::openTopLevelOrDetail) }
  page<Route.Script>(journey) { entry ->
    val script = entry.toRoute<Route.Script>()
    ScriptScreen(script.id, script.edit, nav::popBackStack, nav::openTopLevelOrDetail)
  }

  page<Route.BatteryAlerts>(journey) { BatteryAlertsScreen(nav::popBackStack) }
  page<Route.Device>(journey) { DeviceScreen(nav::popBackStack, { nav.openTopLevelOrDetail(Route.Monitor) }) }
  page<Route.Monitor>(journey) { MonitorScreen(nav::popBackStack) }
  page<Route.Pattern>(journey) { PatternScreen(nav::popBackStack) }
  page<Route.Icon>(journey) { IconScreen(nav::popBackStack) }
  page<Route.Logs>(journey) { LogsScreen(nav::popBackStack) }
  page<Route.Diagnostics>(journey) { DiagnosticsScreen(nav::popBackStack) }
}

internal inline fun <reified T : Any> NavGraphBuilder.page(journey: Journey, noinline content: @Composable (NavBackStackEntry) -> Unit) =
  composable<T> { entry -> Moving(journey, entry) { content(entry) } }

/**
 * Moves a page. One that opens grows as a flower out of the spot that was touched, in the color of
 * the mode at first, and the page below steps back a little. Back runs the same way in reverse.
 * Between tabs the new page fades in, or the old one out on the way back.
 */
@Composable
internal fun AnimatedContentScope.Moving(journey: Journey, entry: NavBackStackEntry, content: @Composable () -> Unit) {
  val still = LocalReduceMotion.current
  val color = LocalPaint.current.mode.fill
  val away by transition.animateFloat(
    {
      when {
        still -> snap()
        journey.way == Journey.Way.OPEN -> spring(stiffness = 130f, visibilityThreshold = 0.002f)
        journey.way == Journey.Way.BACK -> spring(stiffness = 170f, visibilityThreshold = 0.002f)
        else -> Motion.fade(300)
      }
    },
    label = "page",
  ) { if (it == EnterExitState.Visible) 0f else 1f }
  val entering = transition.targetState == EnterExitState.Visible
  val above = journey.way == if (entering) Journey.Way.OPEN else Journey.Way.BACK
  val origin = remember(entry.id) { journey.origin(entry) }
  val path = remember { Path() }
  Box(
    Modifier.fillMaxSize()
      .graphicsLayer {
        val q = away.coerceIn(0f, 1f)
        when {
          journey.way == Journey.Way.SWITCH -> {
            alpha = if (entering) 1 - q else 0f
            scaleX = 1 - 0.015f * q
            scaleY = scaleX
          }
          // Home lies below the tab that closes, so only the tab has to fade.
          journey.way == Journey.Way.RETURN -> if (!entering) alpha = 1 - q
          !above -> {
            scaleX = 1 - 0.05f * q
            scaleY = scaleX
          }
        }
      }
      .drawWithContent {
        val q = away.coerceIn(0f, 1f)
        if (!above || q == 0f) return@drawWithContent drawContent()
        // A spring creeps at its end. The flower is closed before that, so that no dot of it stays behind.
        val left = 1 - q / CLOSED
        if (left <= 0f) return@drawWithContent
        val from = if (origin.isValid()) origin else Offset(size.center.x, size.height * 0.45f)
        val radius = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y)) * 1.18f * left
        path.rewind()
        path.flower(from, radius, 13, 0.07f, q * 3)
        clipPath(path) {
          this@drawWithContent.drawContent()
          drawRect(color, alpha = (q * q * 1.5f).coerceAtMost(1f))
        }
      },
  ) { content() }
}

private const val CLOSED = 0.96f

private fun Offset.isValid() = this != Offset.Unspecified

private val topLevel = TopLevel.entries.map { it.route::class }

private fun NavBackStackEntry.isTopLevel() = topLevel.any { destination.hasRoute(it) }
