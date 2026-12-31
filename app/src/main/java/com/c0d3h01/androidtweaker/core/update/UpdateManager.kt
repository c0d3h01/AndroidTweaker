package com.c0d3h01.androidtweaker.core.update

import android.content.Context
import android.os.Build
import com.c0d3h01.androidtweaker.BuildConfig
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.domain.update.UpdatePolicy
import com.c0d3h01.androidtweaker.domain.update.Version
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UpdateState {
  data object Idle : UpdateState
  data object Checking : UpdateState
  data class UpToDate(val checkedAt: Long) : UpdateState
  data class Available(val info: UpdateInfo) : UpdateState
  data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
  /** [session]: the system is asking the user about this install; tapping Install asks again. */
  data class Ready(val info: UpdateInfo, val file: File, val session: Int? = null) : UpdateState
  data class Installing(val info: UpdateInfo, val file: File, val session: Int? = null) : UpdateState
  data class NeedsPermission(val info: UpdateInfo, val file: File) : UpdateState
  data class Failed(val error: UpdateError, val detail: String? = null, val info: UpdateInfo? = null) : UpdateState

  /** Nothing is going on that keeps a check from running. */
  val isQuiet: Boolean get() = this is Idle || this is UpToDate || this is Available || this is Failed

  /** The install now depends on the user, who may never see or answer the dialog. */
  fun awaitingUser(id: Int): UpdateState = if (this is Installing && session == id) Ready(info, file, id) else this

  /** Results of sessions that a newer one replaced are ignored. */
  fun installFinished(id: Int, error: String?): UpdateState {
    val info = when (this) {
      is Installing -> info.takeIf { session == id }
      is Ready -> info.takeIf { session == id }
      else -> null
    } ?: return this
    return if (error == null) Idle else Failed(UpdateError.INSTALL, error, info)
  }
}

enum class UpdateError { NETWORK, CHECKSUM, SIGNATURE, BUILD, INSTALL }

/**
 * Checks GitHub for the newest release on the selected channel, downloads it, verifies the
 * SHA-256 and that it is this app signed with the same key, then hands it to
 * the system installer. Nothing is installed without the user's tap.
 */
@Singleton
class UpdateManager @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val client: GitHubReleaseClient,
  private val verifier: ApkVerifier,
  private val installer: ApkInstaller,
  private val settings: AppSettingsStore,
  @param:ApplicationScope private val scope: CoroutineScope,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val state: StateFlow<UpdateState> = mutableState.asStateFlow()

  val currentVersion: String = BuildConfig.VERSION_NAME
  private val current: Version = Version.parse(BuildConfig.VERSION_NAME) ?: Version(0, 0, 0)
  @Volatile private var job: Job? = null

  private val updatesDir get() = File(context.cacheDir, "updates")

  /** Checks when automatic checks are on and the last check is older than a day. */
  suspend fun checkIfDue() {
    val s = settings.current()
    if (!s.autoUpdateCheck) return
    // An update found earlier is only known by its version: look it up again after a restart of the app.
    val waiting = state.value == UpdateState.Idle && UpdatePolicy.isWaiting(current, s.availableVersion, s.skippedVersion)
    if (waiting || System.currentTimeMillis() - s.lastUpdateCheck >= DAY) check()
  }

  /**
   * Returns the offered update, or null when up to date / on failure. A check that the
   * user [asked] for reports failures and offers a skipped version again.
   */
  suspend fun check(asked: Boolean = false): UpdateInfo? {
    val previous = state.value
    // Leave a running check, download or install alone, and keep an update that is already downloaded.
    if (previous is UpdateState.Checking || previous is UpdateState.Downloading || previous is UpdateState.Installing ||
      previous is UpdateState.Ready || previous is UpdateState.NeedsPermission
    ) return null
    if (!mutableState.compareAndSet(previous, UpdateState.Checking)) return null
    return try {
      val releases = withContext(io) { client.releases() }
      val now = System.currentTimeMillis()
      val selected = settings.update { it.copy(lastUpdateCheck = now) }
      val info = UpdatePolicy.newest(
        current,
        releases,
        skipped = selected.skippedVersion.takeUnless { asked },
        currentVersionCode = BuildConfig.VERSION_CODE,
        abis = Build.SUPPORTED_ABIS.orEmpty().asList(),
      )
      settings.update { it.copy(availableVersion = info?.version?.toString()) }
      mutableState.value = info?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate(now)
      info
    } catch (e: CancellationException) {
      mutableState.value = previous
      throw e
    } catch (e: Exception) {
      mutableState.value = if (asked) UpdateState.Failed(UpdateError.NETWORK, e.message) else previous
      null
    }
  }

  fun checkNow() {
    scope.launch { check(asked = true) }
  }

  fun download(info: UpdateInfo) {
    val previous = state.value
    val offered = when (previous) {
      is UpdateState.Available -> previous.info
      is UpdateState.Failed -> previous.info
      else -> return
    }
    if (offered != info || !mutableState.compareAndSet(previous, UpdateState.Downloading(info, 0f))) return
    job = scope.launch {
      try {
        val file = withContext(io) {
          val target = File(updatesDir, "androidtweaker-${info.version}.apk")
          updatesDir.listFiles()?.filter { it != target }?.forEach { it.delete() }
          // Android may end the app while the user allows installs; don't download again then.
          val kept = info.sha256 != null && target.isFile && sha256(target) == info.sha256
          val actual = if (kept) info.sha256 else client.download(info.apk.url, target, info.apk.size) { p ->
            mutableState.value = UpdateState.Downloading(info, p)
          }
          val expected = info.sha256 ?: info.checksumAsset?.let { UpdatePolicy.parseChecksum(client.text(it.url)) }
          if (expected != actual) {
            target.delete()
            throw VerificationFailure(UpdateError.CHECKSUM, if (expected == null) "SHA-256 unavailable" else "SHA-256 mismatch")
          }
          verifier.check(target, info.apk.versionCode)?.let { problem ->
            target.delete()
            val error = if (problem == ApkVerifier.Problem.DIFFERENT_SIGNER) UpdateError.SIGNATURE else UpdateError.BUILD
            throw VerificationFailure(error, problem.name)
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

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        digest.update(buffer, 0, n)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  /** The user is back from Android's settings: go on if installs are allowed now. */
  fun resume() {
    if (state.value is UpdateState.NeedsPermission && installer.canInstall()) install()
  }

  /** Installs a verified download, asking for the install permission first when needed. */
  fun install() {
    val previous = state.value
    val (info, file) = when (previous) {
      is UpdateState.Ready -> previous.info to previous.file
      is UpdateState.NeedsPermission -> previous.info to previous.file
      else -> return
    }
    if (!installer.canInstall()) {
      if (mutableState.compareAndSet(previous, UpdateState.NeedsPermission(info, file))) {
        installer.openInstallPermission()
      }
      return
    }
    if (!mutableState.compareAndSet(previous, UpdateState.Installing(info, file))) return
    scope.launch {
      runCatching { withContext(io) { installer.install(file) { id -> mutableState.value = UpdateState.Installing(info, file, id) } } }
        .onFailure { mutableState.value = UpdateState.Failed(UpdateError.INSTALL, it.message, info) }
    }
  }

  /** Called by the installer receiver. On success the process is replaced, so this mostly reports failures. */
  fun onInstallFinished(session: Int, error: String?) = mutableState.update { it.installFinished(session, error) }

  fun onConfirmationNeeded(session: Int) = mutableState.update { it.awaitingUser(session) }

  fun skip(info: UpdateInfo) {
    if (!mutableState.compareAndSet(UpdateState.Available(info), UpdateState.Checking)) return
    scope.launch {
      try {
        settings.update { it.copy(skippedVersion = info.version.toString()) }
        mutableState.value = UpdateState.UpToDate(System.currentTimeMillis())
      } catch (e: CancellationException) {
        mutableState.value = UpdateState.Available(info)
        throw e
      } catch (e: Exception) {
        mutableState.value = UpdateState.Failed(UpdateError.NETWORK, e.message, info)
      }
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
