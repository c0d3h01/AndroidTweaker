package com.c0d3h01.androidtweaker.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.feature.battery.BatteryAlertsScreen
import com.c0d3h01.androidtweaker.feature.battery.BatteryScreen
import com.c0d3h01.androidtweaker.feature.device.DeviceScreen
import com.c0d3h01.androidtweaker.feature.device.MonitorScreen
import com.c0d3h01.androidtweaker.feature.home.HomeScreen
import com.c0d3h01.androidtweaker.feature.settings.DiagnosticsScreen
import com.c0d3h01.androidtweaker.feature.settings.LogsScreen
import com.c0d3h01.androidtweaker.feature.settings.SettingsScreen
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.tune.AppRulesScreen
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.FeatureScreen
import com.c0d3h01.androidtweaker.feature.tune.GroupsScreen
import com.c0d3h01.androidtweaker.feature.tune.TuneScreen
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.Motion
import kotlinx.coroutines.flow.Flow

/** Opens the shell access sheet from any screen. */
val LocalShowAccess = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun AppRoot(model: AppViewModel, deepLinks: Flow<DeepLink>) {
  val nav = rememberNavController()
  val backStack by nav.currentBackStackEntryAsState()
  val mode by model.mode.collectAsStateWithLifecycle()
  val connecting by model.connecting.collectAsStateWithLifecycle()
  val snackbar = remember { SnackbarHostState() }
  var showAccess by rememberSaveable { mutableStateOf(false) }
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
      val message = when (event) {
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
          null
        }
        is TuningEvent.CommandDone -> when {
          !event.result.ok && event.command == EngineCommand.Apps -> resources.getString(R.string.event_apps_unsupported)
          !event.result.ok -> resources.getString(R.string.event_command_failed, event.result.exitCode)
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
      if (message != null) {
        val action = if (event is TuningEvent.Refused && event.reason == TuningEvent.Reason.NO_SHELL) resources.getString(R.string.access_connect) else null
        if (snackbar.showSnackbar(message, actionLabel = action, withDismissAction = action != null,
          duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long) == SnackbarResult.ActionPerformed) showAccess = true
      }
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
      snackbar.showSnackbar(message)
    }
  }

  CompositionLocalProvider(LocalShowAccess provides { showAccess = true }) {
    AppNavigation(
      selection = TopLevel.entries.firstOrNull { backStack.isOn(it) },
      onSelect = nav::selectTopLevel,
      overlay = { SnackbarHost(snackbar) },
    ) {
      NavHost(
        navController = nav,
        startDestination = Route.Home,
        enterTransition = { if (isTopLevelSwitch()) fadeThroughIn() else slideIn() },
        exitTransition = { if (isTopLevelSwitch()) fadeThroughOut() else slideOut() },
        popEnterTransition = { if (isTopLevelSwitch()) fadeThroughIn() else slideIn(back = true) },
        popExitTransition = { if (isTopLevelSwitch()) fadeThroughOut() else slideOut(back = true) },
      ) {
        composable<Route.Home> { HomeScreen(onOpen = nav::openTopLevelOrDetail) }
        composable<Route.Battery> { entry ->
          BatteryScreen(onOpenAlerts = { nav.navigate(Route.BatteryAlerts) }, showUsage = entry.toRoute<Route.Battery>().showUsage)
        }
        composable<Route.Tune> { entry -> TuneScreen(initialTab = entry.toRoute<Route.Tune>().tab, onOpen = nav::openTopLevelOrDetail) }
        composable<Route.Groups> { entry ->
          GroupsScreen(Profile.fromCode(entry.toRoute<Route.Groups>().code) ?: Profile.BALANCED, onBack = nav::popBackStack)
        }
        composable<Route.Feature> { entry ->
          FeatureScreen(FeatureCategory.valueOf(entry.toRoute<Route.Feature>().category), onBack = nav::popBackStack, onOpen = nav::openTopLevelOrDetail)
        }
        composable<Route.AppRules> { AppRulesScreen(onBack = nav::popBackStack) }
        composable<Route.Device> { DeviceScreen(onBack = nav::popBackStack, onOpenMonitor = { nav.navigate(Route.Monitor) }) }
        composable<Route.Settings> { SettingsScreen(onOpen = nav::openTopLevelOrDetail) }
        composable<Route.Monitor> { MonitorScreen(onBack = nav::popBackStack) }
        composable<Route.Logs> { LogsScreen(onBack = nav::popBackStack) }
        composable<Route.Diagnostics> { DiagnosticsScreen(onBack = nav::popBackStack) }
        composable<Route.BatteryAlerts> { BatteryAlertsScreen(onBack = nav::popBackStack) }
      }
    }
  }

  if (showAccess) {
    AccessSheet(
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
    AlertDialog(
      onDismissRequest = { failure = null },
      title = { Text(title) },
      text = {
        Text(
          result.output.trim().takeLast(600).ifBlank { stringResource(R.string.event_apply_failed_body, result.exitCode) },
          style = MaterialTheme.typography.bodySmall,
        )
      },
      confirmButton = { TextButton(onClick = { failure = null }) { Text(stringResource(R.string.action_ok)) } },
      dismissButton = {
        TextButton(onClick = {
          failure = null
          nav.navigate(Route.Logs)
        }) { Text(stringResource(R.string.action_view_log)) }
      },
    )
  }
}

private fun NavBackStackEntry?.isOn(top: TopLevel): Boolean =
  this?.destination?.hierarchy?.any { destination ->
    destination.hasRoute(top.route::class) || when (top) {
      TopLevel.HOME -> destination.hasRoute<Route.Monitor>()
      TopLevel.BATTERY -> destination.hasRoute<Route.BatteryAlerts>()
      TopLevel.SETTINGS -> destination.hasRoute<Route.Device>() || destination.hasRoute<Route.Diagnostics>() || destination.hasRoute<Route.Logs>()
      TopLevel.TUNE -> destination.hasRoute<Route.Groups>() || destination.hasRoute<Route.Feature>() || destination.hasRoute<Route.AppRules>()
    }
  } == true

private val topLevelClasses = TopLevel.entries.map { it.route::class }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTopLevelSwitch(): Boolean =
  topLevelClasses.any { initialState.destination.hasRoute(it) } && topLevelClasses.any { targetState.destination.hasRoute(it) }

// Top-level switches fade through with a slight scale (effects spring for opacity,
// slow spatial spring for the scale). Detail screens slide on the shared axis with a
// critically damped spring so the page edge never overshoots past the screen.
private val pageOffset = spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1))

private fun fadeThroughIn(): EnterTransition =
  fadeIn(Motion.effectsSlow()) + scaleIn(Motion.spatialSlow(), initialScale = 0.94f)

private fun fadeThroughOut(): ExitTransition = fadeOut(Motion.effectsFast())

private fun slideIn(back: Boolean = false): EnterTransition =
  slideInHorizontally(pageOffset) { w -> if (back) -w / 4 else w } + fadeIn(Motion.effects())

private fun slideOut(back: Boolean = false): ExitTransition =
  slideOutHorizontally(pageOffset) { w -> if (back) w else -w / 4 } + fadeOut(Motion.effectsFast())

fun NavHostController.openTopLevel(route: Route) {
  navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = when (route) {
      is Route.Tune -> route.tab < 0
      is Route.Battery -> !route.showUsage
      else -> true
    }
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

