package com.c0d3h01.androidtweaker.core.update

import android.content.Context
import com.c0d3h01.androidtweaker.BuildConfig
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.domain.update.UpdatePolicy
import com.c0d3h01.androidtweaker.domain.update.Version
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UpdateState {
  data object Idle : UpdateState
  data object Checking : UpdateState
  data class UpToDate(val checkedAt: Long) : UpdateState
  data class Available(val info: UpdateInfo) : UpdateState
  data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
  data class Ready(val info: UpdateInfo, val file: File) : UpdateState
  data class Installing(val info: UpdateInfo) : UpdateState
  data class NeedsPermission(val info: UpdateInfo, val file: File) : UpdateState
  data class Failed(val error: UpdateError, val detail: String? = null, val info: UpdateInfo? = null) : UpdateState
}

enum class UpdateError { NETWORK, CHECKSUM, SIGNATURE, INSTALL }

/**
 * Checks GitHub for the newest stable release, downloads it, verifies the
 * SHA-256 and that it is this app signed with the same key, then hands it to
 * the system installer. Nothing is installed without the user's tap.
 */
@Singleton
class UpdateManager @Inject constructor(
  @ApplicationContext private val context: Context,
  private val client: GitHubReleaseClient,
  private val verifier: ApkVerifier,
  private val installer: ApkInstaller,
  private val settings: AppSettingsStore,
  @ApplicationScope private val scope: CoroutineScope,
  @IoDispatcher private val io: CoroutineDispatcher,
) {
  private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val state: StateFlow<UpdateState> = mutableState.asStateFlow()

  val currentVersion: String = BuildConfig.VERSION_NAME
  private val current: Version = Version.parse(BuildConfig.VERSION_NAME) ?: Version(0, 0, 0)
  private var job: Job? = null

  private val updatesDir get() = File(context.cacheDir, "updates")

  /** Checks when automatic checks are on and the last check is older than a day. */
  suspend fun checkIfDue(): UpdateInfo? {
    val s = settings.current()
    if (!s.autoUpdateCheck || System.currentTimeMillis() - s.lastUpdateCheck < DAY) {
      return (state.value as? UpdateState.Available)?.info
    }
    return check()
  }

  /** Returns the offered update, or null when up to date / on failure. */
  suspend fun check(): UpdateInfo? {
    if (state.value is UpdateState.Checking || state.value is UpdateState.Downloading) return null
    mutableState.value = UpdateState.Checking
    return try {
      val releases = withContext(io) { client.releases() }
      val now = System.currentTimeMillis()
      val skipped = settings.update { it.copy(lastUpdateCheck = now) }.skippedVersion
      val info = UpdatePolicy.newest(current, releases, skipped)
      mutableState.value = info?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate(now)
      info
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      mutableState.value = UpdateState.Failed(UpdateError.NETWORK, e.message)
      null
    }
  }

  fun checkNow() {
    scope.launch { check() }
  }

  fun download(info: UpdateInfo) {
    if (job?.isActive == true) return
    job = scope.launch {
      mutableState.value = UpdateState.Downloading(info, 0f)
      try {
        val file = withContext(io) {
          updatesDir.listFiles()?.forEach { it.delete() }
          val target = File(updatesDir, "androidtweaker-${info.version}.apk")
          val actual = client.download(info.apk.url, target, info.apk.size) { p ->
            mutableState.value = UpdateState.Downloading(info, p)
          }
          val expected = info.sha256 ?: info.checksumAsset?.let { UpdatePolicy.parseChecksum(client.text(it.url)) }
          if (expected != null && expected != actual) {
            target.delete()
            throw VerificationFailure(UpdateError.CHECKSUM, "SHA-256 mismatch")
          }
          verifier.check(target)?.let { problem ->
            target.delete()
            throw VerificationFailure(UpdateError.SIGNATURE, problem.name)
          }
          target
        }
        mutableState.value = UpdateState.Ready(info, file)
        install()
      } catch (e: CancellationException) {
        mutableState.value = UpdateState.Available(info)
        throw e
      } catch (e: VerificationFailure) {
        mutableState.value = UpdateState.Failed(e.error, e.message, info)
      } catch (e: Exception) {
        mutableState.value = UpdateState.Failed(UpdateError.NETWORK, e.message, info)
      }
    }
  }

  fun cancelDownload() {
    job?.cancel()
  }

  /** Installs a verified download, asking for the install permission first when needed. */
  fun install() {
    val (info, file) = when (val s = state.value) {
      is UpdateState.Ready -> s.info to s.file
      is UpdateState.NeedsPermission -> s.info to s.file
      else -> return
    }
    if (!installer.canInstall()) {
      mutableState.value = UpdateState.NeedsPermission(info, file)
      installer.openInstallPermission()
      return
    }
    mutableState.value = UpdateState.Installing(info)
    scope.launch {
      runCatching { withContext(io) { installer.install(file) } }
        .onFailure { mutableState.value = UpdateState.Failed(UpdateError.INSTALL, it.message, info) }
    }
  }

  /** Called by the installer receiver. On success the process is replaced, so this mostly reports failures. */
  fun onInstallFinished(error: String?) {
    val info = (state.value as? UpdateState.Installing)?.info
    mutableState.value = if (error == null) UpdateState.Idle else UpdateState.Failed(UpdateError.INSTALL, error, info)
  }

  fun skip(info: UpdateInfo) {
    scope.launch {
      settings.update { it.copy(skippedVersion = info.version.toString()) }
      mutableState.value = UpdateState.UpToDate(System.currentTimeMillis())
    }
  }

  fun setAutoCheck(enabled: Boolean) {
    scope.launch { settings.update { it.copy(autoUpdateCheck = enabled) } }
  }

  private class VerificationFailure(val error: UpdateError, message: String) : Exception(message)

  private companion object {
    const val DAY = 24 * 3_600_000L
  }
}
