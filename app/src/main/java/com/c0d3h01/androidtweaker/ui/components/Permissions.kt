package com.c0d3h01.androidtweaker.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Returns a function that asks for POST_NOTIFICATIONS (Android 13+) when it is missing. */
@Composable
fun rememberNotificationPermission(): () -> Unit {
  val context = LocalContext.current
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  return remember(context, launcher) {
    {
      if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
      ) {
        runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
      }
    }
  }
}
