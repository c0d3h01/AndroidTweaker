package com.c0d3h01.androidtweaker.core.automation

import android.os.SystemClock
import android.util.Log
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.analysis.usualPace
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoInputs
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfilePolicy
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.AutoState
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What Smart switching is doing, for the Tune screen. */
data class SmartStatus(
  val active: Boolean = false,
  val profile: Profile? = null,
  val reason: AutoReason = AutoReason.BASE,
  val foreground: String? = null,
  val since: Long = 0L,
  val usageAccess: Boolean = true,
) {
  /** The profile of a rule that runs instead of the user's [own]. */
  fun ruleOver(own: Profile?): Profile? = profile?.takeIf { active && reason != AutoReason.BASE && it != own }
}

/**
 * Runs [AutoProfilePolicy] on every battery-monitor tick and applies what it
 * decides. Applies are not confirmed, so the user's own profile stays the base
 * that is restored when no rule matches or Smart switching is turned off. Which
 * profile is on the device comes from [DeviceLedger], because a restart of the
 * process or an apply by hand can change it without this class.
 */
@Singleton
class SmartSwitching @Inject constructor(
  private val store: AutoProfileStore,
  private val selection: ProfileSelectionStore,
  private val engine: TweakEngine,
  private val access: ShellAccess,
  private val usage: UsageReader,
  private val ledger: DeviceLedger,
  private val meter: AppMeter,
  private val history: BatteryHistoryRepository,
) {
  private var state = AutoState()
  private var retryAt = 0L
  private var pace: Float? = null
  private var paceAt = 0L
  private val mutableStatus = MutableStateFlow(SmartStatus())
  val status: StateFlow<SmartStatus> = mutableStatus.asStateFlow()

  /** Shows it now; the next tick starts to follow the app on screen. */
  fun usageGranted() = mutableStatus.update { it.copy(usageAccess = true) }

  /**
   * Returns how soon to call this again, or null. It reads nothing but the app on
   * screen, so the monitor can repeat it with its last [reading] in between.
   */
  suspend fun tick(reading: BatteryReading): Long? {
    val settings = store.current().sanitized()
    val selected = selection.current()
    if (selected.bootApplyPending) {
      meter.follow(null)
      state = AutoState()
      mutableStatus.value = SmartStatus()
      return null
    }
    val chosen = selected.profile
    if (ledger.current().refreshLeft && SystemClock.elapsedRealtime() >= retryAt) resetRefresh()
    if (!settings.enabled || chosen == null) {
      meter.follow(null)
      if (SystemClock.elapsedRealtime() >= retryAt) restoreBase(chosen)
      mutableStatus.value = SmartStatus()
      return null
    }
    val left = ledger.current()
    val onDevice = left.tune ?: Tune(chosen)
    if (onDevice != state.tune || left.profileUnfinished != state.unfinished) {
      state = state.copy(
        tune = onDevice,
        unfinished = left.profileUnfinished,
        reason = AutoReason.BASE,
        since = SystemClock.elapsedRealtime(),
        pending = null,
      )
    }
    val usageAccess = !settings.watchesApps || usage.hasAccess()
    val watching = reading.screenOn && settings.watchesApps && usageAccess
    val foreground = if (watching) usage.foreground() else null
    val unruled = foreground?.takeIf { settings.detect && it !in settings.apps }
    val detected = unruled?.let { meter.found(it) }
    val now = SystemClock.elapsedRealtime()
    val inputs = AutoInputs(
      // An unknown level never triggers the low-battery rule.
      level = reading.level ?: 100,
      charging = reading.isPlugged,
      tempC = reading.tempC,
      foreground = foreground,
      minuteOfDay = LocalTime.now().let { it.hour * 60 + it.minute },
      now = now,
      detected = detected,
      pace = if (settings.lastsUntil >= 0 && !reading.isPlugged) pace(reading, now) else null,
    )
    val decision = AutoProfilePolicy.decide(settings, chosen, inputs, state)
    // A hot phone is slower than it is, and a low battery needs its rest.
    val limited = decision.reason == AutoReason.THERMAL || decision.reason == AutoReason.LOW_BATTERY
    meter.follow(unruled.takeIf { detected == null && !limited })
    var next = decision.recheckInMs
    val target = decision.apply
    if (target == null) {
      state = decision.state
    } else if (now >= retryAt) {
      val shell = access.current(requireRoot = true)
      val ok = shell != null && engine.run(shell, EngineCommand.Apply(target), confirm = false).ok
      if (ok) {
        state = decision.state
      } else {
        Log.w(TAG, "Smart switching could not apply ${target.profile.commandKey}")
        retryAt = now + RETRY_MS
        state = decision.state.copy(tune = state.tune, unfinished = state.unfinished, since = state.since)
        next = RETRY_MS
      }
    }
    mutableStatus.value = SmartStatus(
      active = true,
      profile = state.tune?.profile,
      reason = state.reason,
      foreground = foreground,
      since = state.since,
      usageAccess = usageAccess,
    )
    // Watch the foreground app closely only while it can matter.
    val poll = if (watching) FOREGROUND_POLL_MS else null
    return listOfNotNull(next, poll).minOrNull()
  }

  /** It changes slowly, and this runs every few seconds. */
  private suspend fun pace(reading: BatteryReading, now: Long): Float? {
    if (paceAt == 0L || now - paceAt >= PACE_MS) {
      paceAt = now
      val rates = history.drainNow(System.currentTimeMillis()).refinedBy(reading.live)
      pace = usualPace(rates, history.sessionsNow())
    }
    return pace
  }

  /** Called when the monitor stops: nothing will watch the rules any more. */
  suspend fun release() {
    meter.follow(null)
    if (ledger.current().refreshLeft) resetRefresh()
    restoreBase(selection.current().profile)
    mutableStatus.value = SmartStatus()
  }

  /** Puts the user's profile back after Smart switching left something else applied. */
  private suspend fun restoreBase(chosen: Profile?) {
    state = AutoState()
    if (chosen == null || ledger.current().profile == null) return
    val shell = access.current(requireRoot = true) ?: return
    if (!engine.run(shell, EngineCommand.Apply(chosen), confirm = false).ok) retryAt = SystemClock.elapsedRealtime() + RETRY_MS
  }

  private suspend fun resetRefresh() {
    val shell = access.current(requireRoot = true) ?: return
    if (engine.run(shell, EngineCommand.AppRefreshReset).ok) ledger.update { it.undone(EngineCommand.AppRefreshReset) }
    else retryAt = SystemClock.elapsedRealtime() + RETRY_MS
  }

  private companion object {
    const val TAG = "SmartSwitching"
    const val FOREGROUND_POLL_MS = 4_000L
    const val RETRY_MS = 60_000L
    const val PACE_MS = 5 * 60_000L
  }
}
