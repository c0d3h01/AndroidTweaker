package com.c0d3h01.androidtweaker.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun rememberReduceMotion(): Boolean {
  val resolver = LocalContext.current.contentResolver
  return remember(resolver) {
    runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
  }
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
