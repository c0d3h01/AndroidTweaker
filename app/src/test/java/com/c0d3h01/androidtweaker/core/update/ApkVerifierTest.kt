package com.c0d3h01.androidtweaker.core.update

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import com.c0d3h01.androidtweaker.core.update.ApkVerifier.Problem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ApkVerifierTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val packages = shadowOf(context.packageManager)
  private val apk = File("update.apk")

  private fun info(code: Long, signer: String, name: String = context.packageName) = PackageInfo().apply {
    packageName = name
    longVersionCode = code
    applicationInfo = ApplicationInfo().also { it.packageName = name }
    signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also { shadowOf(it).setSignatures(arrayOf(Signature(signer))) }
  }

  private fun check(archive: PackageInfo): Problem? {
    packages.setPackageArchiveInfo(apk.absolutePath, archive)
    return ApkVerifier(context).check(apk, null)
  }

  @Before
  fun install() = packages.installPackage(info(10, "aa"))

  @Test
  fun aNewerBuildFromTheSameSignerIsAccepted() = assertNull(check(info(11, "aa")))

  @Test
  fun anotherSignerIsRefused() = assertEquals(Problem.DIFFERENT_SIGNER, check(info(11, "bb")))

  @Test
  fun theSameBuildIsRefused() = assertEquals(Problem.NOT_NEWER, check(info(10, "aa")))

  @Test
  fun anotherAppIsRefused() = assertEquals(Problem.WRONG_PACKAGE, check(info(11, "aa", "other.app")))
}
