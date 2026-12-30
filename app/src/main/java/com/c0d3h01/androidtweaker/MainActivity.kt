package com.c0d3h01.androidtweaker

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.app.AppRoot
import com.c0d3h01.androidtweaker.app.AppViewModel
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.ui.components.UserGuide
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  private val model: AppViewModel by viewModels()
  private val deepLinks = Channel<DeepLink>(Channel.BUFFERED)

  override fun onCreate(savedInstanceState: Bundle?) {
    val splash = installSplashScreen()
    splash.setKeepOnScreenCondition { model.look.value == null }
    splash.setOnExitAnimationListener(::animateSplashExit)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) DeepLink.from(intent)?.let(deepLinks::trySend)
    // Created here, so that the settings load while the window is being set up.
    val saved = model.look
    setContent {
      // The splash screen covers this: building the screens with the wrong theme first costs time.
      val (settings, profile) = saved.collectAsStateWithLifecycle().value ?: return@setContent
      AppTheme(settings, profile) {
        AppRoot(model, deepLinks.receiveAsFlow())
        if (!settings.onboarded) UserGuide(onClose = model::finishGuide)
      }
    }
  }

  private fun animateSplashExit(splash: SplashScreenViewProvider) {
    if (!ValueAnimator.areAnimatorsEnabled()) {
      splash.remove()
      return
    }

    // Let the needle finish its sweep as the splash fades over the ready app.
    val elapsed = System.currentTimeMillis() - splash.iconAnimationStartMillis
    val delay = (splash.iconAnimationDurationMillis - elapsed - 120L).coerceIn(0L, 200L)
    val duration = 180L
    splash.iconView.animate()
      .translationY(-8f * resources.displayMetrics.density)
      .scaleX(0.92f)
      .scaleY(0.92f)
      .setStartDelay(delay)
      .setDuration(duration)
      .setInterpolator(DecelerateInterpolator())
      .start()
    splash.view.animate()
      .alpha(0f)
      .setStartDelay(delay)
      .setDuration(duration)
      .setInterpolator(AccelerateInterpolator())
      .withEndAction(splash::remove)
      .start()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    DeepLink.from(intent)?.let(deepLinks::trySend)
  }
}
