package com.c0d3h01.androidtweaker.feature.live

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.BatteryWidgetProvider
import com.c0d3h01.androidtweaker.LiveWidgetProvider
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.live.LiveController
import com.c0d3h01.androidtweaker.core.live.LiveSource
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LiveUiState(
  val settings: LiveSettings = LiveSettings(),
  val mode: AccessMode = AccessMode.NONE,
  /** The last moments, oldest first. */
  val samples: List<LiveSample> = emptyList(),
  /** Whether Android lets the app show things above others. */
  val mayDraw: Boolean = true,
  /** Whether the launcher takes widgets from an app. */
  val canPin: Boolean = true,
  /** The widgets on the home screen, with whether they show live values. */
  val placed: Map<Int, Boolean> = emptyMap(),
  /** The one of them that is being changed. Null: the next one. */
  val editing: Int? = null,
) {
  val widgetLook: LiveLook get() = settings.lookOf(editing)
}

enum class LiveWidget { LIVE, BATTERY }

interface LiveActions {
  fun update(change: (LiveSettings) -> LiveSettings)
  fun show(on: Boolean)
  fun allow()
  fun pin(widget: LiveWidget)
  fun edit(widget: Int?)
}

@HiltViewModel
class LiveViewModel @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val controller: LiveController,
  private val painter: WidgetPainter,
  private val battery: BatteryReader,
  private val source: LiveSource,
  store: LiveSettingsStore,
  access: ShellAccess,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel(), LiveActions {
  private val placed = MutableStateFlow(painter.placed())
  private val mayDraw = MutableStateFlow(controller.mayDraw())
  private val canPin = AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true
  private val samples = source.samples(1000).runningFold(emptyList<LiveSample>()) { before, sample -> (before + sample).takeLast(LiveHistory.LENGTH) }

  val state: StateFlow<LiveUiState> = combine(store.data, access.mode, samples.onStart { emit(emptyList()) }, mayDraw) { settings, mode, samples, draw ->
    LiveUiState(settings.sanitized(), mode, samples, draw, canPin)
  }.combine(combine(placed, controller.editing, ::Pair)) { state, (placed, editing) ->
    state.copy(placed = placed, editing = editing?.takeIf { it in placed })
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), LiveUiState(mode = access.mode.value, mayDraw = mayDraw.value, canPin = canPin))

  /** The user may come back from Android's page or the home screen. */
  fun refresh() {
    placed.value = painter.placed()
    // Before the look of the next one changes, those that are there take theirs.
    viewModelScope.launch { controller.update { it.adopt(placed.value.keys) } }
    val now = controller.mayDraw()
    if (now && !mayDraw.value) viewModelScope.launch { controller.startIfActive() }
    mayDraw.value = now
  }

  override fun update(change: (LiveSettings) -> LiveSettings) {
    viewModelScope.launch {
      val before = state.value.settings
      controller.update(change)
      if (change(before).widgets != before.widgets) {
        painter.live(source.latest.value, fresh = false)
        painter.battery(readBattery())
      }
    }
  }

  private suspend fun readBattery() = withContext(io) { runCatching { battery.read() }.getOrNull() }

  override fun show(on: Boolean) {
    viewModelScope.launch {
      // It is remembered, so that it comes up as soon as Android allows it.
      controller.update { it.copy(overlay = on) }
      if (on && !controller.mayDraw()) allowNow()
    }
  }

  override fun allow() {
    viewModelScope.launch { allowNow() }
  }

  private suspend fun allowNow() {
    if (controller.allowDrawing()) refresh()
  }

  override fun edit(widget: Int?) {
    controller.editing.value = widget
  }

  override fun pin(widget: LiveWidget) {
    val provider: Class<out AppWidgetProvider> = when (widget) {
      LiveWidget.LIVE -> LiveWidgetProvider::class.java
      LiveWidget.BATTERY -> BatteryWidgetProvider::class.java
    }
    viewModelScope.launch {
      val preview = when (widget) {
        LiveWidget.LIVE -> painter.livePreview(source.latest.value ?: source.once())
        LiveWidget.BATTERY -> painter.batteryPreview(readBattery())
      }
      val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
      runCatching { AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, provider), extras, null) }
    }
  }
}
