package com.c0d3h01.androidtweaker.core.engine

import android.content.Context
import android.os.UserManager
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.notify.ActivityNotifier
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.engine.ApplyReport
import com.c0d3h01.androidtweaker.domain.engine.ArtProgress
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.engine.FeatureTransitions
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningAccess
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What is running right now; drives progress UI across every screen. */
data class EngineActivity(
  val running: EngineCommand? = null,
  val lastResult: EngineResult? = null,
  val lastCommand: EngineCommand? = null,
  val artProgress: ArtProgress? = null,
  /** How many times the switches went to the phone since the app started. */
  val pushes: Int = 0,
) {
  val busy: Boolean get() = running != null
  val pendingProfile: Profile? get() = (running as? EngineCommand.Apply)?.profile
}

/** One-shot outcomes the UI turns into snackbars or dialogs. */
sealed interface TuningEvent {
  data class Applied(val profile: Profile, val report: ApplyReport?) : TuningEvent
  data class ApplyFailed(val profile: Profile, val result: EngineResult) : TuningEvent
  data class CommandDone(val command: EngineCommand, val result: EngineResult) : TuningEvent
  data object FeaturesFailed : TuningEvent
  data class Refused(val reason: Reason) : TuningEvent

  enum class Reason { NO_SHELL, ROOT_REQUIRED, PRIMARY_USER_REQUIRED, BUSY }
}

/**
 * Every tuning mutation goes through here: one gate, one engine, consistent
 * access checks, and results published to whoever is listening.
 */
@Singleton
class TuningController @Inject constructor(
  @param:ApplicationContext private val context: Context,
  @param:ApplicationScope private val scope: CoroutineScope,
  private val engine: TweakEngine,
  private val access: ShellAccess,
  private val tuning: TuningStore,
  private val overrides: ProfileOverridesStore,
  private val autoProfiles: AutoProfileStore,
  private val activity: ActivityNotifier,
  private val monitor: MonitorLauncher,
  private val ledger: DeviceLedger,
) {
  private val mutableState = MutableStateFlow(EngineActivity())
  val state: StateFlow<EngineActivity> = mutableState.asStateFlow()

  private val mutableEvents = MutableSharedFlow<TuningEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<TuningEvent> = mutableEvents.asSharedFlow()

  private val featureLock = Mutex()
  private var featureJob: Job? = null
  @Volatile private var commandJob: Job? = null

  fun apply(profile: Profile) = launchCommand(EngineCommand.Apply(profile))

  fun run(command: EngineCommand) = launchCommand(command)

  /** Tells the user why something didn't start. */
  fun refuse(reason: TuningEvent.Reason) {
    mutableEvents.tryEmit(TuningEvent.Refused(reason))
  }

  /** Tells the user how a command ended that didn't run through here. */
  fun tell(command: EngineCommand, result: EngineResult) {
    mutableEvents.tryEmit(TuningEvent.CommandDone(command, result))
  }

  /** What Android says about the chosen apps, without showing a command as running. */
  suspend fun appModes(): EngineResult? = access.current()?.let { engine.run(it, EngineCommand.AppModes) }

  /** Stops after the app that is being compiled now. */
  fun cancelCompile() {
    if (state.value.running is EngineCommand.CompileArt) commandJob?.cancel()
  }

  /**
   * Persists only what the live backend can enforce, then (debounced) pushes the
   * switches and undoes whatever was turned off since the last push.
   */
  fun updateFeatures(change: (TuningSettings) -> TuningSettings) {
    scope.launch {
      featureLock.withLock {
        val mode = access.restore()
        val before = tuning.current()
        val after = TuningAccess.allowedChanges(before, change(before), mode)
        if (after == before) return@withLock
        // Saved first: undo commands need the old switches even after a restart.
        if (mode.hasShell) ledger.update { it.copy(featuresBefore = it.featuresBefore ?: before) }
        tuning.update { after }
        if (!mode.hasShell) return@withLock
        // Charging rules and screen-off automations are enforced by the monitor; start it for them.
        val needsMonitor = after.charging.active || after.screenAutomation
        if (needsMonitor && !(before.charging.active || before.screenAutomation)) monitor.enable()
        featureJob?.cancel()
        featureJob = scope.launch {
          delay(350)
          featureLock.withLock { pushFeatures() }
        }
      }
    }
  }

  /** Finishes a push that an earlier process didn't. */
  fun resumeFeatures() {
    scope.launch {
      featureLock.withLock { if (ledger.current().featuresBefore != null) pushFeatures() }
    }
  }

  private suspend fun pushFeatures() {
    val shell = access.current() ?: return
    val target = tuning.current()
    val before = ledger.current().featuresBefore ?: target
    val pushed = engine.run(shell, EngineCommand.Feature).ok
    val failed = FeatureTransitions.followUps(before, target).filterNot { engine.run(shell, it).ok }
    val left = FeatureTransitions.outstanding(before, target, failed) ?: target.takeIf { !pushed }
    ledger.update { it.copy(featuresBefore = left) }
    mutableState.update { it.copy(pushes = it.pushes + 1) }
    if (left != null) mutableEvents.tryEmit(TuningEvent.FeaturesFailed)
  }

  fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings) {
    scope.launch {
      if (!TuningFeature.PROFILES.available(access.restore()) || state.value.busy) return@launch
      overrides.update { it.with(profile, change(it[profile])) }
    }
  }

  /** Smart switching runs in the battery monitor, so turning it on starts the monitor. */
  fun updateSmartSwitching(change: (AutoProfileSettings) -> AutoProfileSettings) {
    scope.launch {
      val updated = autoProfiles.update { change(it).sanitized() }
      if (updated.enabled) monitor.enable()
    }
  }

  private fun launchCommand(command: EngineCommand) {
    if (state.value.busy) {
      mutableEvents.tryEmit(TuningEvent.Refused(TuningEvent.Reason.BUSY))
      return
    }
    if (command.requiresPrimaryUser && context.getSystemService(UserManager::class.java)?.isSystemUser != true) {
      mutableEvents.tryEmit(TuningEvent.Refused(TuningEvent.Reason.PRIMARY_USER_REQUIRED))
      return
    }
    mutableState.update {
      it.copy(running = command, artProgress = if (command is EngineCommand.CompileArt) null else it.artProgress)
    }
    commandJob = scope.launch {
      var ended: EngineResult? = null
      val result = try {
        // A tap is consent: ask for root here if nothing suitable is connected.
        val shell = access.obtain(requireRoot = command.requiresRoot)
        if (shell == null) {
          val reason = if (access.current() == null) TuningEvent.Reason.NO_SHELL else TuningEvent.Reason.ROOT_REQUIRED
          mutableEvents.tryEmit(TuningEvent.Refused(reason))
          return@launch
        }
        engine.run(shell, command, onArtProgress = { progress ->
          mutableState.update { it.copy(artProgress = progress) }
        }).also { ended = it }
      } finally {
        // In one step, so that nobody sees the command gone and still the result of the one before.
        mutableState.update { it.copy(running = null, lastResult = ended ?: it.lastResult, lastCommand = if (ended == null) it.lastCommand else command) }
      }
      when (command) {
        is EngineCommand.Apply -> if (result.ok) {
          activity.profileApplied(command.profile)
          mutableEvents.tryEmit(TuningEvent.Applied(command.profile, result.report))
        } else {
          mutableEvents.tryEmit(TuningEvent.ApplyFailed(command.profile, result))
        }
        else -> {
          // A restored app would otherwise be removed again with the next removal.
          if (command is EngineCommand.Restore && result.ok) tuning.update { it.copy(bloat = it.bloat - command.packageName) }
          mutableEvents.tryEmit(TuningEvent.CommandDone(command, result))
        }
      }
      access.refresh()
    }
  }
}
