package com.c0d3h01.androidtweaker.core.live

import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.RootProcess
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import java.io.Closeable
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Live values for the overlay and the widgets. One engine process measures all the time, which
 * costs far less than starting something for each value. It runs through root or Shizuku, or
 * else as the app itself, and then leaves out what Android hides from apps. What Android tells
 * every app comes even when the engine says nothing.
 */
@Singleton
class LiveSource @Inject constructor(
  private val access: ShellAccess,
  private val files: EngineFiles,
  private val battery: BatteryReader,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  private val mutableLatest = MutableStateFlow<LiveSample?>(null)
  val latest: StateFlow<LiveSample?> = mutableLatest.asStateFlow()

  /** Goes on until the collector leaves, and starts again when root or Shizuku comes or goes. */
  @OptIn(ExperimentalCoroutinesApi::class)
  fun samples(everyMs: Long): Flow<LiveSample> = access.mode.onStart { runCatching { access.restore() }.onFailure { if (it is CancellationException) throw it } }
    .flatMapLatest { from(everyMs) }.conflate().onEach { mutableLatest.value = it }.flowOn(io)

  private fun from(everyMs: Long): Flow<LiveSample> = channelFlow {
    val extras = Extras()
    val heard = AtomicLong(SystemClock.elapsedRealtime())
    launch {
      while (true) {
        delay(everyMs)
        if (SystemClock.elapsedRealtime() - heard.get() > everyMs + SILENCE_MS) trySend(extras.add(LiveSample()))
      }
    }
    while (true) {
      val started = SystemClock.elapsedRealtime()
      try {
        // In rounds, so that a process that nobody could end doesn't stay.
        watch(everyMs, (ROUND_MS / everyMs).toInt()) {
          heard.set(SystemClock.elapsedRealtime())
          trySend(extras.add(it))
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        // The shell ended. The next round takes the one that is there then.
        Log.w("LiveSource", "The live reader ended", failure)
      }
      if (SystemClock.elapsedRealtime() - started < ROUND_MS / 2) delay(RETRY_MS)
      // Notices when root or Shizuku is gone, and then this starts again without it.
      runCatching { access.restore() }.onFailure { if (it is CancellationException) throw it }
    }
  }

  /**
   * One moment for the widgets, or several short ones for a chart, the newest last. It takes half a
   * second at least, because usage is a difference. Without [engine] only what Android tells every app.
   */
  suspend fun once(count: Int = 1, engine: Boolean = true): List<LiveSample> {
    val extras = Extras()
    val read = Collections.synchronizedList(mutableListOf<LiveSample>())
    if (engine) try {
      // A root manager may ask first, and a widget has only a few seconds.
      withTimeoutOrNull(ONCE_WAIT_MS) {
        access.restore()
        watch(if (count > 1) BURST_MS else ONCE_MS, count) { read += extras.add(it) }
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (failure: Exception) {
      Log.w("LiveSource", "Unable to read once", failure)
    }
    if (read.isEmpty()) {
      val now = extras.add(LiveSample())
      // The engine said nothing. What it said last is better than widgets that lose half of their values.
      val last = mutableLatest.value
      read += last?.copy(powerW = now.powerW, batteryTemp = now.batteryTemp, battery = now.battery, network = now.network ?: last.network) ?: now
    }
    if (engine) mutableLatest.value = read.last()
    return read.toList()
  }

  private suspend fun watch(everyMs: Long, count: Int, onSample: (LiveSample) -> Unit) = runInterruptible(io) {
    val shared = access.current()?.runner
    // A session of its own, so that a mode can be applied in the meantime.
    val runner: CommandRunner = shared?.separate() ?: RootProcess(listOf("sh"))
    try {
      runner.run("${EngineScript.quote(files.program.path)} watch $everyMs $count ${Process.myPid()}", everyMs * count + 60_000L) { line ->
        LiveSample.parse(line)?.let(onSample)
      }
    } finally {
      if (runner !== shared) (runner as? Closeable)?.close()
    }
  }

  /** What Android tells every app, so the engine doesn't have to look for it. */
  private inner class Extras {
    private var bytes = traffic()
    private var at = SystemClock.elapsedRealtime()
    private var reading: BatteryReading? = null
    private var readAt = 0L

    @Synchronized
    fun add(sample: LiveSample): LiveSample {
      val now = SystemClock.elapsedRealtime()
      if (reading == null || now - readAt >= BATTERY_MS) {
        reading = runCatching { battery.read() }.getOrNull()
        readAt = now
      }
      val total = traffic()
      val before = bytes
      val rate = if (total == null || before == null || now - at < 200) null else (total - before).coerceAtLeast(0) * 1000 / (now - at)
      bytes = total
      at = now
      return sample.copy(powerW = reading?.powerW, batteryTemp = reading?.tempC, battery = reading?.level, network = rate)
    }

    private fun traffic(): Long? {
      val down = TrafficStats.getTotalRxBytes()
      val up = TrafficStats.getTotalTxBytes()
      return if (down < 0 || up < 0) null else down + up
    }
  }

  private companion object {
    const val ROUND_MS = 30 * 60_000L
    const val RETRY_MS = 3_000L
    const val ONCE_MS = 500L
    const val BURST_MS = 250L
    const val ONCE_WAIT_MS = 4_000L
    const val SILENCE_MS = 1_500L
    const val BATTERY_MS = 2_000L
  }
}
