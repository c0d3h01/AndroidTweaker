package com.c0d3h01.androidtweaker.core.update

import android.app.Application
import com.c0d3h01.androidtweaker.Saved
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.update.GitHubAsset
import com.c0d3h01.androidtweaker.domain.update.GitHubRelease
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Nothing that can't be verified may reach the installer. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class UpdateManagerTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val downloaded = "a".repeat(64)

  /** What is left after downloading a file with the SHA-256 [downloaded]. */
  private fun errorFor(digest: String?, checksumFile: String?): UpdateError? = runBlocking {
    val apk = GitHubAsset("androidtweaker-99.0.0-build.99999.apk", "apk", digest = digest)
    val checksum = checksumFile?.let { GitHubAsset("${apk.name}.sha256", "checksum") }
    val client = object : GitHubReleaseClient() {
      override suspend fun releases() = listOf(GitHubRelease("v99.0.0", assets = listOfNotNull(apk, checksum)))
      override fun text(url: String) = checkNotNull(checksumFile)
      override suspend fun download(url: String, target: File, expectedSize: Long, onProgress: (Float) -> Unit): String {
        target.parentFile?.mkdirs()
        target.writeText("apk")
        return downloaded
      }
    }
    val manager = UpdateManager(
      context, client, ApkVerifier(context), ApkInstaller(context), AppSettingsStore(Saved(AppSettings())),
      CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined,
    )
    manager.download(checkNotNull(manager.check()))
    assertEquals(emptyList<File>(), File(context.cacheDir, "updates").listFiles()?.toList())
    (manager.state.value as? UpdateState.Failed)?.error
  }

  @Test
  fun anUnreadableChecksumIsRefused() = assertEquals(UpdateError.CHECKSUM, errorFor(null, "<html>error</html>"))

  @Test
  fun anUpdateWithoutAnyChecksumIsRefused() = assertEquals(UpdateError.CHECKSUM, errorFor(null, null))

  @Test
  fun aWrongChecksumIsRefused() = assertEquals(UpdateError.CHECKSUM, errorFor("sha256:" + "b".repeat(64), null))

  @Test
  fun aRightChecksumGoesOnToTheApkCheck() {
    assertEquals(UpdateError.BUILD, errorFor("sha256:$downloaded", null))
    assertEquals(UpdateError.BUILD, errorFor(null, "$downloaded  androidtweaker.apk\n"))
  }
}
