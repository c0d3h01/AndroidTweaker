package com.c0d3h01.androidtweaker.domain.live

import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile

/** A button on a widget, and the [command] it runs. The overlay needs none. */
enum class WidgetAction(val command: EngineCommand?) {
  BATTERY(EngineCommand.Apply(Profile.BATTERY)),
  BALANCED(EngineCommand.Apply(Profile.BALANCED)),
  PERFORMANCE(EngineCommand.Apply(Profile.PERFORMANCE)),
  GAMING(EngineCommand.Apply(Profile.GAMING)),
  MEMORY(EngineCommand.Clean(CleanTarget.RAM)),
  /** The part of [MEMORY] that works without root. */
  APPS(EngineCommand.BackgroundKill),
  CACHE(EngineCommand.Clean(CleanTarget.CACHE)),
  OVERLAY(null),
  ;

  val profile: Profile? get() = (command as? EngineCommand.Apply)?.profile

  companion object {
    val MODES = entries.filter { it.profile != null }
  }
}

/** What the buttons show besides their names. */
data class ButtonState(
  /** The mode that is on the phone now. */
  val profile: Profile? = null,
  val running: WidgetAction? = null,
  val overlay: Boolean = false,
  val note: ButtonNote? = null,
)

/** How the last tap ended. It stands on the button for a moment. */
data class ButtonNote(val action: WidgetAction, val text: String, val good: Boolean)
