package com.c0d3h01.androidtweaker.ui.theme

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.c0d3h01.androidtweaker.domain.settings.AppSettings

/** The speed of animations in the phone's developer options. Android's "Remove animations" makes it 0. */
internal fun Context.animatorScale(): Float =
  runCatching { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)

/** What the Animations switch shows. Phones that Android calls low on memory start with it off. */
internal fun AppSettings.animate(context: Context): Boolean =
  animations ?: !context.getSystemService(ActivityManager::class.java).isLowRamDevice

@Composable
internal fun rememberReduceMotion(settings: AppSettings): Boolean {
  val context = LocalContext.current
  return remember(context, settings.animations) { !settings.animate(context) || context.animatorScale() == 0f }
}

/** Android 14's contrast slider: 0 is standard, 0.5 medium and 1 high. */
@Composable
internal fun rememberHighContrast(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
      ((context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.contrast ?: 0f) >= 0.5f
  }
}
