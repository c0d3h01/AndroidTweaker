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
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Remembers the look of each widget for as long as it is on the home screen. */
abstract class LookKeeper : AppWidgetProvider() {
  @Inject lateinit var settings: LiveSettingsStore
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onDeleted(context: Context, ids: IntArray) = finishing(scope) { settings.update { it.copy(widgets = it.widgets - ids.toSet()) } }

  override fun onRestored(context: Context, before: IntArray, after: IntArray) = finishing(scope) { settings.update { it.renumbered(before.zip(after).toMap()) } }
}

/** Home-screen battery widget. Class name is kept so placed 2.x widgets keep working. */
@AndroidEntryPoint
class BatteryWidgetProvider : LookKeeper() {
  @Inject lateinit var painter: WidgetPainter
  @Inject lateinit var reader: BatteryReader

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw { settings.update { it.adopt(ids.asList()) } }

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw {}

  private fun draw(first: suspend () -> Unit) = finishing(scope) {
    first()
    painter.battery(withContext(Dispatchers.IO) { runCatching { reader.read() }.getOrNull() })
  }
}

/** Home-screen widget with live values. A tap reads the phone again. */
@AndroidEntryPoint
class LiveWidgetProvider : LookKeeper() {
  @Inject lateinit var painter: WidgetPainter
  @Inject lateinit var source: LiveSource

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_REFRESH) read()
  }

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing(scope) {
    settings.update { it.adopt(ids.asList()) }
    painter.live(source.once())
  }

  /** The last one is gone. Nothing has to read the phone all the time for it any more. */
  override fun onDisabled(context: Context) = finishing(scope) { settings.update { it.copy(widgetSeconds = 0) } }

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
    // Resizing sends many of these, and the values are still good.
    if (source.latest.value == null) read() else finishing(scope) { painter.live(source.latest.value, fresh = false) }
  }

  private fun read() = finishing(scope) { painter.live(source.once()) }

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
