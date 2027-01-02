package com.c0d3h01.androidtweaker

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.c0d3h01.androidtweaker.app.AppRoot
import com.c0d3h01.androidtweaker.app.AppViewModel
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.live.LiveController
import com.c0d3h01.androidtweaker.core.platform.LauncherIcons
import com.c0d3h01.androidtweaker.feature.guide.UserGuide
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import com.c0d3h01.androidtweaker.ui.theme.MotionSpeed
import com.c0d3h01.androidtweaker.ui.theme.animate
import com.c0d3h01.androidtweaker.ui.theme.animatorScale
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AppActivity : ComponentActivity() {
  @Inject lateinit var live: LiveController
  private val model: AppViewModel by viewModels()
  private val motion by lazy { MotionSpeed(animatorScale()) }
  private val deepLinks = Channel<DeepLink>(Channel.BUFFERED)

  override fun onCreate(savedInstanceState: Bundle?) {
    val splash = installSplashScreen()
    splash.setKeepOnScreenCondition { model.look.value == null }
    splash.setOnExitAnimationListener(::animateSplashExit)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) DeepLink.from(intent)?.let(deepLinks::trySend)
    // Created here, so that the settings load while the window is being set up.
    val saved = model.look
    setContent(motionRecomposer()) {
      // The splash screen covers this: building the screens with the wrong theme first costs time.
      val (settings, profile) = saved.collectAsStateWithLifecycle().value ?: return@setContent
      SideEffect { motion.enabled = settings.animate(this) }
      AppTheme(settings, profile) {
        AppRoot(model, deepLinks.receiveAsFlow())
        if (!settings.onboarded) {
          val askNotifications = rememberNotificationPermission()
          UserGuide(onClose = { askNotifications(); model.finishGuide() })
        }
      }
    }
  }

  /** Compose asks [motion] for the speed of every animation in this window. */
  @OptIn(ExperimentalComposeUiApi::class)
  private fun motionRecomposer() = window.decorView.createLifecycleAwareWindowRecomposer(motion, lifecycle)

  override fun onStart() {
    super.onStart()
    motion.system = animatorScale()
    // Android or the phone's maker may have ended the overlay since.
    lifecycleScope.launch { live.startIfActive() }
  }

  override fun onStop() {
    super.onStop()
    // Some phones close the app when its icon changes, so this waits until the user leaves.
    if (!isChangingConfigurations) model.look.value?.let { LauncherIcons.show(this, it.settings.icon) }
  }

  private fun animateSplashExit(splash: SplashScreenViewProvider) {
    if (!ValueAnimator.areAnimatorsEnabled() || model.look.value?.settings?.animate(this) == false) {
      splash.remove()
      return
    }

    // Let the flower finish opening as the splash fades over the ready app.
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
