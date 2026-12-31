package com.c0d3h01.androidtweaker.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.common.CrashLog
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.common.Sharing
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.notify.ActivityNotifier
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.core.update.UpdateManager
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.access.RootInfo
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.domain.logs.LogQuery
import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.feature.settings.logs.LogLoader
import com.c0d3h01.androidtweaker.feature.settings.logs.LogState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
  val app: AppSettings = AppSettings(),
  val mode: AccessMode = AccessMode.NONE,
  val root: RootInfo? = null,
  val selection: ProfileSelection = ProfileSelection(),
  val engine: EngineActivity = EngineActivity(),
  val notificationsAllowed: Boolean = true,
)

interface SettingsActions {
  fun update(change: (AppSettings) -> AppSettings)
  fun openNotificationSettings()
  fun openUrl(url: String)
  fun openSponsors()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val settings: AppSettingsStore,
  private val access: ShellAccess,
  selection: ProfileSelectionStore,
  controller: TuningController,
  private val notifier: ActivityNotifier,
  private val files: EngineFiles,
  private val hardware: HardwareReader,
  val updates: UpdateManager,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel(), SettingsActions {
  val updateState: StateFlow<UpdateState> = updates.state

  override fun openSponsors() = openUrl(SPONSORS_URL)

  fun crashLog(): String? = CrashLog.read(context)

  fun clearCrashLog() = CrashLog.clear(context)

  private val allowed = MutableStateFlow(notifier.allowed())

  val state: StateFlow<SettingsUiState> = combine(
    settings.data, access.mode, access.rootInfo, selection.data, controller.state,
  ) { app, mode, root, sel, engine -> SettingsUiState(app, mode, root, sel, engine) }
    .combine(allowed) { s, a -> s.copy(notificationsAllowed = a) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

  val enginePath: String get() = files.directory.absolutePath
  val logPath: String get() = files.log.absolutePath

  fun refresh() {
    allowed.value = notifier.allowed()
    viewModelScope.launch { access.refresh(details = true) }
  }

  override fun update(change: (AppSettings) -> AppSettings) {
    viewModelScope.launch { settings.update(change) }
  }

  override fun openNotificationSettings() = notifier.openChannelSettings()

  override fun openUrl(url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
  }

  // Logs

  private val logs = LogLoader(viewModelScope, ::readLog)
  val log: StateFlow<LogState> = logs.state

  fun loadLog(source: LogSource) = logs.load(source)

  /** The engine log is app-private and needs no shell; kernel and system logs do. */
  private suspend fun readLog(source: LogSource): LogResult = withContext(io) {
    when (source) {
      LogSource.TWEAKS -> {
        val file = files.log
        if (!file.isFile) LogResult.Missing(source)
        else LogQuery.parse(source, file.readLines().takeLast(400).joinToString("\n"))
      }
      else -> {
        val shell = access.current() ?: return@withContext LogResult.Failed(source, "")
        runCatching { LogQuery.parse(source, shell.runner.run(LogQuery.command(source, logPath))) }
          .getOrElse { LogResult.Failed(source, it.message.orEmpty()) }
      }
    }
  }

  fun shareLog(source: String, lines: List<String>) {
    Sharing.shareText(context, "androidtweaker-log.txt", "text/plain", lines.joinToString("\n"), source)
    viewModelScope.launch { notifier.shared(source) }
  }

  fun clearEngineLog() {
    viewModelScope.launch {
      withContext(io) { runCatching { files.log.writeText("") } }
      loadLog(LogSource.TWEAKS)
    }
  }

  // Diagnostics

  private val mutableSnapshot = MutableStateFlow<TelemetrySnapshot?>(null)
  val snapshot: StateFlow<TelemetrySnapshot?> = mutableSnapshot.asStateFlow()

  fun loadDiagnostics() {
    refresh()
    viewModelScope.launch { mutableSnapshot.value = runCatching { hardware.read() }.getOrNull() }
  }

  fun shareDiagnostics(title: String) {
    val s = state.value
    val snap = snapshot.value
    val text = buildString {
      appendLine("AndroidTweaker diagnostics · ${TimeText.dateTime(context)}")
      appendLine("Engine ${TweakEngine.ENGINE_VERSION} at $enginePath")
      snap?.device?.let { d ->
        appendLine("Device: ${d.manufacturer} ${d.model} · ${d.soc}")
        appendLine("Android ${d.android} (API ${d.sdk}) · ${d.abi} · patch ${d.securityPatch}")
        appendLine("Kernel: ${d.kernel}")
      }
      appendLine("Access: ${s.mode.name}")
      s.root?.let { appendLine("Root: granted=${it.granted} manager=${it.manager} ${it.managerVersion.orEmpty()} selinux=${it.selinux} su=${it.suPath}") }
      appendLine("Profile: code=${s.selection.code} access=${s.selection.access} reapply=${s.selection.reapplyOnBoot}")
      s.engine.lastResult?.let { appendLine("Last run: ${s.engine.lastCommand} exit=${it.exitCode}\n${it.output.takeLast(1500)}") }
      snap?.cpu?.clusters?.forEach { appendLine("CPU ${it.label}: ${it.cores.size} cores, ${it.minKHz}-${it.maxKHz} kHz, ${it.governor}") }
      snap?.gpu?.let { appendLine("GPU: ${it.model} ${it.minHz}-${it.maxHz} Hz ${it.governor}") }
      CrashLog.read(context)?.let { appendLine("\nLast crash:\n${it.take(4000)}") }
    }
    Sharing.shareText(context, "androidtweaker-diagnostics.txt", "text/plain", text, title)
    viewModelScope.launch { notifier.shared(title) }
  }

  companion object {
    const val SPONSORS_URL = "https://github.com/sponsors/c0d3h01"
  }
}
