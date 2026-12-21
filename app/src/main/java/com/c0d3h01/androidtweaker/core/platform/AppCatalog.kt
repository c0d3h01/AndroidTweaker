package com.c0d3h01.androidtweaker.core.platform

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

data class InstalledApp(val packageName: String, val label: String, val system: Boolean)

/**
 * Installed packages for the app pickers. Android 11+ hides most packages from
 * apps, so when a shell is connected `pm list packages` fills in the rest
 * (notably system bloat without a launcher icon). Icons load lazily per row.
 */
@Singleton
class AppCatalog @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val access: ShellAccess,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  suspend fun installed(): List<InstalledApp> = withContext(io) {
    val pm = context.packageManager
    val visible = pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES)
      .associateBy { it.packageName }
    val systemFromShell = shellPackages("-s")
    val userFromShell = shellPackages("-3")
    val all = visible.keys + systemFromShell + userFromShell - context.packageName
    all.map { pkg ->
      val info = visible[pkg] ?: runCatching { pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES) }.getOrNull()
      InstalledApp(
        packageName = pkg,
        label = info?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: pkg,
        system = info?.let { it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 }
          ?: (pkg in systemFromShell),
      )
    }.sortedWith(compareBy({ it.system }, { it.label.lowercase() }))
  }

  fun icon(packageName: String): Drawable? = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()

  /** `pm list packages <flag>` through the connected backend, or empty without one. */
  private fun shellPackages(flag: String): Set<String> {
    val shell = access.current() ?: return emptySet()
    return runCatching { shell.runner.run("pm list packages $flag 2>/dev/null") }.getOrDefault("")
      .lineSequence()
      .map { it.trim().removePrefix("package:") }
      .filter { it.isNotEmpty() && ' ' !in it }
      .toSet()
  }
}
