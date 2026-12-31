package com.c0d3h01.androidtweaker

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.live.LiveSource
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A widget on the home screen. Both kinds can show anything; they differ in what they look like at first. */
abstract class HomeWidget : AppWidgetProvider() {
  @Inject lateinit var settings: LiveSettingsStore
  @Inject @ApplicationScope lateinit var scope: CoroutineScope
  @Inject lateinit var painter: WidgetPainter
  @Inject lateinit var source: LiveSource

  /** The look of a new widget. Null: the one that was designed last in the app. */
  private val first: LiveLook? get() = WidgetPainter.PROVIDERS[javaClass]?.look

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing(scope) {
    settings.update { it.adopt(ids.asList(), first ?: it.widgetLook) }
    read()
  }

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = finishing(scope) {
    // Resizing sends many of these, and the values are still good.
    source.latest.value?.let { painter.live(listOf(it), fresh = false) } ?: read()
  }

  override fun onDeleted(context: Context, ids: IntArray) = finishing(scope) { settings.update { it.copy(widgets = it.widgets - ids.toSet()) } }

  override fun onRestored(context: Context, before: IntArray, after: IntArray) = finishing(scope) { settings.update { it.renumbered(before.zip(after).toMap()) } }

  /** When the last one is gone, nothing has to read the phone all the time for them any more. */
  override fun onDisabled(context: Context) = finishing(scope) { if (painter.placed().isEmpty()) settings.update { it.copy(widgetSeconds = 0) } }

  /** Reads what the widgets show, and a few moments more when one of them has a chart to fill. */
  protected suspend fun read() {
    val now = settings.current().sanitized()
    val looks = painter.placed().keys.map(now::lookOf)
    painter.live(source.once(if (looks.any { it.style == LiveStyle.CHART }) CHART_MOMENTS else 1, engine = looks.any { !it.batteryOnly }))
  }

  private companion object {
    const val CHART_MOMENTS = 10
  }
}

/** Starts as the battery flower. Class name is kept so placed 2.x widgets keep working. */
@AndroidEntryPoint
class BatteryWidgetProvider : HomeWidget()

/** Starts with a button for each mode. */
@AndroidEntryPoint
class ModesWidgetProvider : HomeWidget()

/** Starts with the button that frees memory. */
@AndroidEntryPoint
class BoostWidgetProvider : HomeWidget()

/** Starts with live values. A tap on any widget may ask it to read the phone again. */
@AndroidEntryPoint
class LiveWidgetProvider : HomeWidget() {
  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_REFRESH) finishing(scope) { read() }
  }

  companion object {
    const val ACTION_REFRESH = "com.c0d3h01.androidtweaker.WIDGET_REFRESH"
  }
}

/** Android gives a receiver ten seconds for work in the background. */
private fun BroadcastReceiver.finishing(scope: CoroutineScope, work: suspend () -> Unit) {
  val pending = goAsync()
  scope.launch {
    try {
      withTimeoutOrNull(8_000) { work() }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (failure: Exception) {
      // Such as a full disk. A widget that stays as it was is no reason to close the app.
      Log.w("Widgets", "Unable to update a widget", failure)
    } finally {
      // Null when Android didn't deliver this itself, as in tests.
      pending?.finish()
    }
  }
}
