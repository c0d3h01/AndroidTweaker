package com.c0d3h01.androidtweaker.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.LocalStage
import com.c0d3h01.androidtweaker.ui.components.sheets.Message
import com.c0d3h01.androidtweaker.ui.text.label
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

@Composable
fun AppRoot(model: AppViewModel, deepLinks: Flow<DeepLink>) {
  val nav = rememberNavController()
  val backStack by nav.currentBackStackEntryAsState()
  val mode by model.mode.collectAsStateWithLifecycle()
  val connecting by model.connecting.collectAsStateWithLifecycle()
  val stage = LocalStage.current
  var showAccess by rememberSaveable { mutableStateOf(false) }
  // What the tweak that was tapped needs. Null when the user came to look.
  var need by rememberSaveable { mutableStateOf<Need?>(null) }
  var failure by remember { mutableStateOf<Pair<String, EngineResult>?>(null) }
  val resources = LocalResources.current

  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    // Backends come and go (Shizuku restarts, a root session dies); keep the UI honest.
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (true) {
        model.refreshAccess()
        delay(5_000)
      }
    }
  }
  LaunchedEffect(deepLinks) {
    deepLinks.collect { link -> nav.openTopLevelOrDetail(link.route()) }
  }
  LaunchedEffect(Unit) {
    model.events.collect { event ->
      val good = event is TuningEvent.Applied && (event.report?.failed ?: 0) == 0 || event is TuningEvent.CommandDone && event.result.ok
      val text = when (event) {
        is TuningEvent.Applied -> {
          val name = resources.getString(event.profile.label)
          val r = event.report
          when {
            r == null -> resources.getString(R.string.event_applied, name)
            r.failed > 0 -> resources.getString(R.string.event_applied_partial, name, r.written, r.failed)
            else -> resources.getString(R.string.event_applied_report, name, r.written, r.unchanged)
          }
        }
        is TuningEvent.ApplyFailed -> {
          failure = resources.getString(R.string.event_apply_failed_title, resources.getString(event.profile.label)) to event.result
          return@collect
        }
        is TuningEvent.CommandDone -> when {
          !event.result.ok && event.command == EngineCommand.Apps -> resources.getString(R.string.event_apps_unsupported)
          !event.result.ok -> resources.getString(R.string.event_command_failed, event.result.exitCode)
          event.command == EngineCommand.Clean(CleanTarget.RAM) -> resources.getString(R.string.event_memory_freed)
          else -> resources.getString(R.string.event_command_done)
        }
        TuningEvent.FeaturesFailed -> resources.getString(R.string.event_features_failed)
        is TuningEvent.Refused -> resources.getString(
          when (event.reason) {
            TuningEvent.Reason.NO_SHELL -> R.string.event_no_shell
            TuningEvent.Reason.ROOT_REQUIRED -> R.string.event_root_required
            TuningEvent.Reason.PRIMARY_USER_REQUIRED -> R.string.event_primary_user
            TuningEvent.Reason.BUSY -> R.string.event_busy
          },
        )
      }
      val missing = (event as? TuningEvent.Refused)?.let {
        when (it.reason) {
          TuningEvent.Reason.NO_SHELL -> Need.SHELL
          TuningEvent.Reason.ROOT_REQUIRED -> Need.ROOT
          else -> null
        }
      }
      stage.say(Message(text, good, if (missing != null) resources.getString(R.string.access_connect) else null) { need = missing; showAccess = true })
    }
  }

  LaunchedEffect(Unit) {
    model.accessEvents.collect { event ->
      val message = when (event) {
        AccessEvent.RootGranted -> resources.getString(R.string.access_root_granted)
        is AccessEvent.RootDenied -> resources.getString(R.string.access_root_denied, event.reason ?: resources.getString(R.string.access_root_denied_unknown))
        AccessEvent.ShizukuGranted -> resources.getString(R.string.access_shizuku_granted)
        AccessEvent.ShizukuDenied -> resources.getString(R.string.access_shizuku_denied)
      }
      if (event == AccessEvent.RootGranted || event == AccessEvent.ShizukuGranted) showAccess = false
      stage.say(Message(message, good = event == AccessEvent.RootGranted || event == AccessEvent.ShizukuGranted))
    }
  }

  CompositionLocalProvider(LocalShowAccess provides { need = it; showAccess = true }) {
    AppNavigation(TopLevel.entries.firstOrNull { backStack.isOn(it) }, nav::selectTopLevel) { Pages(nav) }
  }

  if (showAccess) {
    AccessSheet(
      need = need?.unmet(mode),
      mode = mode,
      connecting = connecting,
      shizukuRunning = model.shizukuRunning,
      shizukuInstalled = model.shizukuInstalled,
      onRoot = { model.connectRoot() },
      onShizuku = { model.connectShizuku() },
      onOpenShizuku = model::openShizuku,
      onDismiss = { showAccess = false },
    )
  }

  failure?.let { (title, result) ->
    val reason = result.output.trim().takeLast(600).ifBlank { stringResource(R.string.event_apply_failed_body, result.exitCode) }
    Ask(title, reason, { failure = null }) { close ->
      PetalButton(stringResource(R.string.action_view_log), weight = Weight.QUIET) { close { nav.navigate(Route.Logs) { launchSingleTop = true } } }
      PetalButton(stringResource(R.string.action_ok), weight = Weight.QUIET) { close {} }
    }
  }
}

private fun NavBackStackEntry?.isOn(top: TopLevel): Boolean =
  this?.destination?.hierarchy?.any { destination ->
    destination.hasRoute(top.route::class) || when (top) {
      TopLevel.HOME -> destination.hasRoute<Route.Monitor>()
      TopLevel.BATTERY -> destination.hasRoute<Route.BatteryAlerts>()
      TopLevel.SETTINGS -> destination.hasRoute<Route.Device>() || destination.hasRoute<Route.Diagnostics>() || destination.hasRoute<Route.Logs>() || destination.hasRoute<Route.Pattern>() || destination.hasRoute<Route.Icon>()
      TopLevel.TUNE -> destination.hasRoute<Route.Groups>() || destination.hasRoute<Route.Feature>() || destination.hasRoute<Route.AppRules>() ||
        destination.hasRoute<Route.AppRule>() || destination.hasRoute<Route.Smart>() || destination.hasRoute<Route.Advanced>() ||
        destination.hasRoute<Route.Scripts>() || destination.hasRoute<Route.Script>() || destination.hasRoute<Route.Live>()
    }
  } == true

fun NavHostController.openTopLevel(route: Route) {
  navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = route !is Route.Battery || !route.showHealth
  }
}

/** A tap in the navigation bar: back to the tab's own page if one of its pages is open, else to where the user left it. */
fun NavHostController.selectTopLevel(top: TopLevel) {
  if (currentDestination?.hasRoute(top.route::class) == true) return
  // Home is below every tab, so going there must keep what is open in the others.
  if (!popBackStack(top.route::class, inclusive = false, saveState = top == TopLevel.HOME)) openTopLevel(top.route)
}

fun NavHostController.openTopLevelOrDetail(route: Route) {
  if (TopLevel.entries.any { it.route::class == route::class }) openTopLevel(route) else navigate(route) { launchSingleTop = true }
}
