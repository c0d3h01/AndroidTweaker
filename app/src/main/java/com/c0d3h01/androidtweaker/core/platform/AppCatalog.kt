package com.c0d3h01.androidtweaker.core.platform

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

data class InstalledApp(val packageName: String, val label: String, val system: Boolean)

/** Installed packages for the app pickers; icons load lazily per row. */
@Singleton
class AppCatalog @Inject constructor(
  @ApplicationContext private val context: Context,
  @IoDispatcher private val io: CoroutineDispatcher,
) {
  suspend fun installed(): List<InstalledApp> = withContext(io) {
    val pm = context.packageManager
    val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES
    pm.getInstalledApplications(flags)
      .filter { it.packageName != context.packageName }
      .map { info ->
        InstalledApp(
          packageName = info.packageName,
          label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
          system = info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
        )
      }
      .sortedWith(compareBy({ it.system }, { it.label.lowercase() }))
  }

  fun icon(packageName: String): Drawable? = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
}
