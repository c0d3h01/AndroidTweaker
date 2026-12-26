package com.c0d3h01.androidtweaker.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Installs a verified APK through a PackageInstaller session (the system shows its confirmation). */
@Singleton
class ApkInstaller @Inject constructor(@param:ApplicationContext private val context: Context) {
  /** Android 8+ requires the per-app "Install unknown apps" grant. */
  fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

  fun openInstallPermission() {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      )
    }
  }

  /** [onSession] gets the session's ID before the system can report on it. */
  fun install(apk: File, onSession: (Int) -> Unit) {
    val installer = context.packageManager.packageInstaller
    installer.mySessions.forEach { old -> runCatching { installer.abandonSession(old.sessionId) } }
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
      setAppPackageName(context.packageName)
      setSize(apk.length())
      if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
    }
    val id = installer.createSession(params)
    onSession(id)
    installer.openSession(id).use { session ->
      apk.inputStream().use { input ->
        session.openWrite("base.apk", 0, apk.length()).use { out ->
          input.copyTo(out)
          session.fsync(out)
        }
      }
      val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
      val status = PendingIntent.getBroadcast(context, id, Intent(context, UpdateInstallReceiver::class.java), flags)
      session.commit(status.intentSender)
    }
  }
}
