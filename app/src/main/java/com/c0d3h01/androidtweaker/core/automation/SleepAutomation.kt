package com.c0d3h01.androidtweaker.core.automation

import android.os.SystemClock
import com.c0d3h01.androidtweaker.core.data.store.SleepStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.platform.AppHabit
import com.c0d3h01.androidtweaker.core.platform.AppHabits
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.tuning.SleepCounters
import com.c0d3h01.androidtweaker.domain.tuning.SleepGroup
import com.c0d3h01.androidtweaker.domain.tuning.SleepJudged
import com.c0d3h01.androidtweaker.domain.tuning.Sleeper
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One app, and what is known and decided about it. */
data class JudgedApp(val habit: AppHabit, val judged: SleepJudged)

/**
 * Puts apps that drain the battery to sleep. What they use is measured from the moment the
 * screen turns off until it turns on again, so that the time with an open app never counts.
 */
@Singleton
class SleepAutomation @Inject constructor(
  private val store: SleepStore,
  private val tuning: TuningStore,
  private val engine: TweakEngine,
  private val access: ShellAccess,
  private val habits: AppHabits,
) {
  private class Start(val counters: SleepCounters, val at: Long)

  private val lock = Mutex()
  private var start: Start? = null
  private var checkedAt: Long? = null

  suspend fun active(): Boolean = store.current().active

  /** Does something only when the screen turns on or off. */
  suspend fun tick(reading: BatteryReading, previous: BatteryReading?) {
    if (previous == null || previous.screenOn == reading.screenOn) return
    val began = start.also { start = null }
    if (!active()) return
    val shell = access.current() ?: return
    val now = SystemClock.elapsedRealtime()
    lock.withLock {
      if (reading.screenOn) {
        if (began != null && now - began.at >= SHORTEST_MS) {
          val after = count(shell) ?: return
          store.update { it.measured(began.counters, after, System.currentTimeMillis()) }
          review(shell)
        }
      } else if (checkedAt?.let { now - it >= PAUSE_MS } != false) {
        checkedAt = now
        renew(shell)
        if (store.current().enabled) start = count(shell)?.let { Start(it, SystemClock.elapsedRealtime()) }
      }
    }
  }

  private suspend fun count(shell: Shell): SleepCounters? =
    engine.run(shell, EngineCommand.Drain).takeIf { it.ok }?.let { SleepCounters.parse(it.output) }

  /** Every app with what is decided about it now. */
  suspend fun judged(): List<JudgedApp> {
    val state = store.current()
    val chosen = tuning.current().dozeWhitelist + state.awake
    val all = habits.read()
    val judged = state.judge(all.map { it.toSleepApp(it.packageName in chosen) }, System.currentTimeMillis())
    return all.mapNotNull { habit -> judged[habit.packageName]?.let { JudgedApp(habit, it) } }
  }

  private suspend fun review(shell: Shell) {
    if (!store.current().enabled) return
    val drains = judged().filter { it.judged.drains }.associate { it.habit.packageName to it.judged }
    if (drains.isEmpty() || !engine.run(shell, EngineCommand.Sleep(drains.keys.toList())).ok) return
    val now = System.currentTimeMillis()
    store.update { state ->
      state.withAsleep(drains.keys) { name -> Sleeper(now, auto = true, percent = drains.getValue(name).percent, awakeMs = drains.getValue(name).awakeMs) }
    }
  }

  /** Forgets apps that were opened or removed, and repeats the sleep that a notification can end. */
  private suspend fun renew(shell: Shell) {
    val state = store.current()
    val asleep = state.asleep
    if (asleep.isEmpty()) return
    val now = judged().associate { it.habit.packageName to it.judged }
    val gone = asleep.filter { (name, sleeper) -> now[name].let { it == null || it.opened && (sleeper.deep || sleeper.auto) } }.keys
    // Also what [enable] couldn't wake without a shell.
    val wanted = (asleep - gone).filter { (name, sleeper) -> now[name]?.group == SleepGroup.AWAKE || sleeper.auto && !state.enabled }.keys
    val woken = if (wanted.isEmpty() || engine.run(shell, EngineCommand.Wake(wanted.toList())).ok) gone + wanted else gone
    store.update { it.withAwake(woken, stay = false) }
    val light = asleep.filter { (name, sleeper) -> !sleeper.deep && name !in gone && name !in wanted }.keys
    if (light.isNotEmpty()) engine.run(shell, EngineCommand.Sleep(light.toList()))
  }

  /** Off wakes what was put to sleep for the user. What the user chose stays. */
  suspend fun enable(on: Boolean) {
    store.update { it.copy(enabled = on) }
    if (on) return
    start = null
    val auto = store.current().asleep.filterValues { it.auto }.keys
    val shell = access.current()
    if (auto.isEmpty() || shell == null) return
    lock.withLock { if (engine.run(shell, EngineCommand.Wake(auto.toList())).ok) store.update { it.withAwake(auto, stay = false) } }
  }

  /** The user's own choice for one app. Null when no shell is connected. */
  suspend fun set(packageName: String, command: (List<String>) -> EngineCommand): Pair<EngineCommand, EngineResult>? {
    val shell = access.obtain(requireRoot = false) ?: return null
    return lock.withLock {
      val wanted = command(listOf(packageName))
      val result = engine.run(shell, wanted)
      if (result.ok) store.update { state -> state.after(wanted, packageName) }
      wanted to result
    }
  }

  private fun Sleeping.after(command: EngineCommand, name: String): Sleeping =
    if (command is EngineCommand.Wake) withAwake(listOf(name), stay = true)
    else withAsleep(listOf(name)) { Sleeper(System.currentTimeMillis(), deep = command is EngineCommand.DeepSleep) }

  private companion object {
    /** Less tells nothing, and each check costs a second of work. */
    const val SHORTEST_MS = 20 * 60_000L
    const val PAUSE_MS = 30 * 60_000L
  }
}
