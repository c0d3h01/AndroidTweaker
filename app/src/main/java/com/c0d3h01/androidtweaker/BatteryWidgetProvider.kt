package com.c0d3h01.androidtweaker

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.live.LiveSource
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Home-screen battery widget. Class name is kept so placed 2.x widgets keep working. */
@AndroidEntryPoint
class BatteryWidgetProvider : AppWidgetProvider() {
  @Inject lateinit var painter: WidgetPainter
  @Inject lateinit var reader: BatteryReader
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw()

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw()

  private fun draw() = finishing(scope) { painter.battery(withContext(Dispatchers.IO) { runCatching { reader.read() }.getOrNull() }) }
}

/** Home-screen widget with live values. A tap reads the phone again. */
@AndroidEntryPoint
class LiveWidgetProvider : AppWidgetProvider() {
  @Inject lateinit var painter: WidgetPainter
  @Inject lateinit var source: LiveSource
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_REFRESH) read()
  }

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = read()

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
    // Resizing sends many of these, and the values are still good.
    if (source.latest.value == null) read() else finishing(scope) { painter.live(source.latest.value, fresh = false) }
  }

  private fun read() = finishing(scope) { painter.live(source.once() ?: source.latest.value) }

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
    } finally {
      // Null when Android didn't deliver this itself, as in tests.
      pending?.finish()
    }
  }
}
