package com.c0d3h01.androidtweaker.core.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Refuses any download that is not this app, newer, and signed with the installed key. */
@Singleton
class ApkVerifier @Inject constructor(@param:ApplicationContext private val context: Context) {
  enum class Problem { UNREADABLE, WRONG_PACKAGE, NOT_NEWER, WRONG_BUILD, DIFFERENT_SIGNER }

  fun check(apk: File, expectedVersionCode: Int?): Problem? {
    val pm = context.packageManager
    val archive = archiveInfo(pm, apk.absolutePath) ?: return Problem.UNREADABLE
    if (archive.packageName != context.packageName) return Problem.WRONG_PACKAGE
    val installed = installedInfo(pm)
    val archiveCode = versionCode(archive)
    if (archiveCode <= versionCode(installed)) return Problem.NOT_NEWER
    if (expectedVersionCode != null && archiveCode != expectedVersionCode.toLong()) return Problem.WRONG_BUILD
    val theirs = signers(archive)
    val ours = signers(installed)
    if (theirs.isEmpty() || ours.isEmpty() || theirs.intersect(ours).isEmpty()) return Problem.DIFFERENT_SIGNER
    return null
  }

  private fun flags(): Int =
    if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

  private fun archiveInfo(pm: PackageManager, path: String): PackageInfo? =
    pm.getPackageArchiveInfo(path, flags())

  private fun installedInfo(pm: PackageManager): PackageInfo = pm.getPackageInfo(context.packageName, flags())

  private fun versionCode(info: PackageInfo): Long =
    if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

  private fun signers(info: PackageInfo): Set<String> {
    val raw = if (Build.VERSION.SDK_INT >= 28) {
      val signing = info.signingInfo ?: return emptySet()
      if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
    } else {
      @Suppress("DEPRECATION") info.signatures
    }
    return raw.orEmpty().map { sig ->
      MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
    }.toSet()
  }
}
