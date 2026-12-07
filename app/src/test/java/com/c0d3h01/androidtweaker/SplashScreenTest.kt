package com.c0d3h01.androidtweaker

import android.app.Application
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.VectorDrawable
import android.view.ContextThemeWrapper
import androidx.core.splashscreen.R as SplashR
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SplashScreenTest {
  @Test
  @Config(sdk = [31])
  fun android12UsesTheAnimatedVector() {
    assertTrue(loadSplashIcon() is AnimatedVectorDrawable)
  }

  @Test
  @Config(sdk = [30])
  fun android11UsesTheStaticVector() {
    assertTrue(loadSplashIcon() is VectorDrawable)
  }

  private fun loadSplashIcon(): android.graphics.drawable.Drawable? {
    val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_AndroidTweaker_Splash)
    val attributes = context.obtainStyledAttributes(intArrayOf(SplashR.attr.windowSplashScreenAnimatedIcon))
    return try {
      attributes.getDrawable(0)
    } finally {
      attributes.recycle()
    }
  }
}
