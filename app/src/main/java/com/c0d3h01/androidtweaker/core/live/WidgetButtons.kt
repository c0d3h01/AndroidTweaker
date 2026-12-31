package com.c0d3h01.androidtweaker.core.live

import android.app.ActivityManager
import android.content.Context
import android.text.format.Formatter
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.live.ButtonNote
import com.c0d3h01.androidtweaker.domain.live.ButtonState
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Does what a button on a widget says, the same way as the app does it, and keeps the buttons up to date. */
@Singleton
class WidgetButtons @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val tuning: TuningController,
  private val smart: SmartSwitching,
  private val selection: ProfileSelectionStore,
  private val ledger: DeviceLedger,
  private val settings: LiveSettingsStore,
  private val live: LiveController,
  private val source: LiveSource,
  private val painter: WidgetPainter,
) {
  private val note = MutableStateFlow<ButtonNote?>(null)

  /** Draws the buttons again when something else is on, also when that was changed in the app. */
  suspend fun follow() = combine(selection.data, smart.status, tuning.state, settings.data, note) { chosen, smart, engine, live, note ->
    // Its settings don't matter here, only whether a restart undid it.
    val own = chosen.profile?.takeIf { chosen.statusOf(it, ProfileSettings(), ledger.boot) != ProfileStatus.CLEARED }
    ButtonState(
      smart.ruleOver(chosen.profile) ?: own, WidgetAction.entries.firstOrNull { it.command != null && it.command == engine.running },
      live.overlay && this.live.mayDraw(), note,
    )
  }.distinctUntilChanged().conflate().collect { now ->
    painter.buttons = now
    if (settings.current().widgets.values.any { it.actions.isNotEmpty() }) painter.live(listOf(source.latest.value ?: source.once().last()), fresh = false)
  }

  /** Returns when the button is back to normal. */
  suspend fun press(action: WidgetAction) {
    note.value = null
    val command = action.command
    val end = (if (command == null) toggleOverlay(action) else run(action, command)) ?: return
    note.value = end
    delay(if (end.good) 3_000 else 10_000)
    note.compareAndSet(end, null)
  }

  private suspend fun toggleOverlay(action: WidgetAction): ButtonNote? {
    if (!live.mayDraw()) return ButtonNote(action, context.getString(R.string.widget_allow), false)
    live.update { it.copy(overlay = !it.overlay) }
    return null
  }

  private suspend fun run(action: WidgetAction, command: EngineCommand): ButtonNote? = coroutineScope {
    val before = freeMemory()
    // It listens before the command starts, so that no answer is missed.
    val answer = async(start = CoroutineStart.UNDISPATCHED) { tuning.events.first { it.answers(command) } }
    tuning.run(command)
    val event = withTimeoutOrNull(LONGEST_MS) { answer.await() }
    answer.cancel()
    fun failed(text: Int) = ButtonNote(action, context.getString(text), false)
    when {
      event is TuningEvent.Refused -> when (event.reason) {
        TuningEvent.Reason.NO_SHELL -> failed(R.string.widget_connect)
        TuningEvent.Reason.BUSY -> failed(R.string.widget_busy)
        else -> failed(R.string.needs_root)
      }
      // The button of a mode shows by itself that it is on.
      event is TuningEvent.Applied -> null
      event is TuningEvent.CommandDone && event.result.ok -> {
        if (action != WidgetAction.CACHE) source.once()
        val freed = freeMemory() - before
        ButtonNote(action, if (action == WidgetAction.CACHE || freed < WORTH_SAYING) context.getString(R.string.widget_done) else context.getString(R.string.widget_freed, Formatter.formatShortFileSize(context, freed)), true)
      }
      else -> failed(R.string.widget_failed)
    }
  }

  private fun TuningEvent.answers(command: EngineCommand): Boolean = when (this) {
    is TuningEvent.Applied -> command == EngineCommand.Apply(profile)
    is TuningEvent.ApplyFailed -> command == EngineCommand.Apply(profile)
    is TuningEvent.CommandDone -> this.command == command
    is TuningEvent.Refused -> true
    TuningEvent.FeaturesFailed -> false
  }

  private fun freeMemory(): Long = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }.availMem

  private companion object {
    const val LONGEST_MS = 120_000L
    const val WORTH_SAYING = 20_000_000L
  }
}
