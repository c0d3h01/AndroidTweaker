package com.c0d3h01.androidtweaker.core.shell

import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.access.RootInfo
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The single place that decides which privileged backend runs a command.
 * Root wins over Shizuku; nothing here prompts unless explicitly asked.
 */
@Singleton
class ShellAccess @Inject constructor(
  private val root: RootShell,
  private val shizuku: ShizukuShell,
  @IoDispatcher private val io: CoroutineDispatcher,
) {
  private val mutableMode = MutableStateFlow(AccessMode.NONE)
  val mode: StateFlow<AccessMode> = mutableMode.asStateFlow()

  private val mutableRoot = MutableStateFlow<RootInfo?>(null)
  val rootInfo: StateFlow<RootInfo?> = mutableRoot.asStateFlow()

  @Volatile private var probed: Pair<CommandRunner, RootInfo>? = null

  val shizukuRunning: Boolean get() = shizuku.running()
  val shizukuInstalled: Boolean get() = shizuku.installed()

  /** Current backend without prompting. Blocking-safe: does not touch the root manager. */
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

  /** Explicit user action: may show the root manager's grant dialog. */
  suspend fun connectRoot(): RootInfo = withContext(io) {
    val info = runCatching { root.request() }.fold(
      onSuccess = { probe() },
      onFailure = { RootInfo(granted = false, error = it.message) },
    )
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
    return runCatching { RootInfo.parseProbe(runner.run(RootInfo.PROBE_SCRIPT)) }
      .getOrElse { RootInfo(false, error = it.message) }
      .also { probed = runner to it }
  }
}
