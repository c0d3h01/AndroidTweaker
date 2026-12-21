package com.c0d3h01.androidtweaker.core.shell

import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.access.RootInfo
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The single place that decides which privileged backend runs a command.
 *
 * Root is requested only after a user action (connect, or a tap on something
 * that needs root). Once granted, the consent is remembered and later process
 * starts reconnect quietly, so the app, the monitor and boot work keep root
 * without the user reconnecting every launch. A denial clears the consent.
 */
@Singleton
class ShellAccess @Inject constructor(
  private val root: RootShell,
  private val shizuku: ShizukuShell,
  private val settings: AppSettingsStore,
  @param:IoDispatcher private val io: CoroutineDispatcher,
  @ApplicationScope scope: CoroutineScope,
) {
  private val mutableMode = MutableStateFlow(AccessMode.NONE)
  val mode: StateFlow<AccessMode> = mutableMode.asStateFlow()

  private val mutableRoot = MutableStateFlow<RootInfo?>(null)
  val rootInfo: StateFlow<RootInfo?> = mutableRoot.asStateFlow()

  private val connectLock = Mutex()
  @Volatile private var lastRestoreAt = 0L
  @Volatile private var probed: Pair<CommandRunner, RootInfo>? = null

  init {
    // Shizuku's binder arrives asynchronously after process start.
    shizuku.observe { scope.launch { refresh() } }
  }

  val shizukuRunning: Boolean get() = shizuku.running()
  val shizukuInstalled: Boolean get() = shizuku.installed()

  /** Current backend without prompting. Never touches the root manager. */
  fun current(requireRoot: Boolean = false): Shell? {
    root.current()?.let { return Shell(AccessMode.ROOT, it) }
    val shell = shizuku.current() ?: return null
    return shell.takeIf { !requireRoot || it.mode.isRoot }
  }

  fun require(requireRoot: Boolean = false): Shell = current(requireRoot)
    ?: error(if (requireRoot) "Connect root to continue" else "Connect root or Shizuku to continue")

  suspend fun refresh(details: Boolean = false): AccessMode = withContext(io) {
    val mode = current()?.mode ?: AccessMode.NONE
    mutableMode.value = mode
    if (details) mutableRoot.value = probe()
    mode
  }

  /**
   * A backend for a user-initiated action. When nothing suitable is connected,
   * this asks for root (the user just tapped something that needs it).
   */
  suspend fun obtain(requireRoot: Boolean): Shell? {
    current(requireRoot)?.let { return it }
    restore(force = true)
    current(requireRoot)?.let { return it }
    connectRoot()
    return current(requireRoot)
  }

  /**
   * Quietly reopens a previously granted root session (after a restart, or when a
   * session ended). Retries at most every 30 s so a revoked grant is not hammered.
   */
  suspend fun restore(force: Boolean = false): AccessMode {
    val now = System.currentTimeMillis()
    val due = force || now - lastRestoreAt >= RESTORE_COOLDOWN_MS
    if (root.current() == null && due && settings.current().rootGranted) {
      lastRestoreAt = now
      connectLock.withLock {
        if (root.current() == null) withContext(io) { runCatching { root.request() } }
      }
    }
    return refresh()
  }

  /** Explicit request: may show the root manager's grant dialog. */
  suspend fun connectRoot(): RootInfo = connectLock.withLock {
    val info = withContext(io) {
      runCatching { root.request() }.fold(
        onSuccess = { probe() },
        onFailure = { RootInfo(granted = false, error = it.message ?: it.javaClass.simpleName) },
      )
    }
    lastRestoreAt = System.currentTimeMillis()
    settings.update { it.copy(rootGranted = info.granted && root.current() != null) }
    mutableRoot.value = info
    refresh()
    info
  }

  suspend fun connectShizuku(): Boolean {
    if (!shizuku.running()) {
      shizuku.openManager()
      return false
    }
    val granted = shizuku.requestPermission()
    refresh()
    return granted
  }

  fun openShizukuManager() = shizuku.openManager()

  /** Boot-time root request for an authorized reapply. */
  fun requestRootBlocking(): CommandRunner = root.request()

  private fun probe(): RootInfo {
    val runner = root.current()
    if (runner == null) {
      probed = null
      return if (shizuku.mode() == AccessMode.SHIZUKU_ROOT) RootInfo(true, manager = "Shizuku")
      else RootInfo(false, error = root.lastError)
    }
    probed?.takeIf { it.first === runner }?.let { return it.second }
    // The session itself proves root; a failed probe only loses the manager details.
    val info = runCatching { RootInfo.parseProbe(runner.run(RootInfo.PROBE_SCRIPT)) }.getOrElse { RootInfo(true) }
    probed = runner to info
    return info
  }

  private companion object {
    const val RESTORE_COOLDOWN_MS = 30_000L
  }
}
