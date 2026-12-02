package com.c0d3h01.androidtweaker

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quick Settings tile: live level and estimate; tap to pause or resume the monitor. */
@AndroidEntryPoint
class BatteryTileService : TileService() {
  @Inject lateinit var launcher: MonitorLauncher
  @Inject lateinit var settings: BatterySettingsStore
  @Inject lateinit var reader: BatteryReader
  @Inject lateinit var history: BatteryHistoryRepository

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var job: Job? = null

  override fun onStartListening() {
    super.onStartListening()
    job?.cancel()
    job = scope.launch {
      combine(launcher.status, settings.data) { status, s -> status to s.monitorEnabled }.collect { (status, enabled) ->
        update(status, enabled)
      }
    }
  }

  override fun onStopListening() {
    job?.cancel()
    job = null
    super.onStopListening()
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  override fun onClick() {
    scope.launch {
      val status = launcher.status.value
      if (settings.current().monitorEnabled && (status == MonitorStatus.RUNNING || status == MonitorStatus.STARTING)) {
        launcher.disable()
      } else {
        launcher.enable()
      }
    }
  }

  private suspend fun update(status: MonitorStatus, enabled: Boolean) {
    val tile = qsTile ?: return
    val reading = withContext(Dispatchers.IO) { runCatching { reader.read() }.getOrNull() }
    val subtitle = withContext(Dispatchers.IO) { subtitle(reading) }
    val level = reading?.level
    val monitoring = enabled && status == MonitorStatus.RUNNING
    val levelText = level?.let { getString(R.string.level_percent_spoken, it) } ?: getString(R.string.level_unknown)
    tile.label = getString(R.string.tile_battery_label)
    tile.state = if (monitoring) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.contentDescription = getString(
      when {
        monitoring -> R.string.tile_desc_monitoring
        !enabled -> R.string.tile_desc_paused
        status == MonitorStatus.STARTING -> R.string.tile_desc_starting
        else -> R.string.tile_desc_stopped
      },
      levelText,
    )
    if (Build.VERSION.SDK_INT >= 29) {
      tile.subtitle = when {
        !enabled -> getString(R.string.tile_monitor_paused)
        status == MonitorStatus.STARTING -> getString(R.string.monitor_chip_starting)
        monitoring -> subtitle
        else -> getString(R.string.tile_monitor_unavailable)
      }
    }
    if (level != null) tile.icon = levelIcon(level)
    tile.updateTile()
  }

  private suspend fun subtitle(reading: BatteryReading?): String {
    if (reading == null) return getString(R.string.status_reading)
    val time = when {
      reading.isCharging -> estimateToFull(reading)?.let { getString(R.string.time_to_full, formatDuration(it)) }
      reading.isPlugged -> null
      else -> estimateRemaining(history.samplesNow(), reading, System.currentTimeMillis())?.let(::formatDuration)
    }
    return listOfNotNull(getString(reading.statusLabel), time).joinToString(" · ")
  }

  private fun levelIcon(level: Int): Icon {
    val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 9f
      strokeCap = Paint.Cap.ROUND
    }
    paint.alpha = 80
    canvas.drawCircle(48f, 48f, 41f, paint)
    paint.alpha = 255
    canvas.drawArc(RectF(7f, 7f, 89f, 89f), -90f, 3.6f * level, false, paint)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = if (level >= 100) 34f else 42f
    paint.isFakeBoldText = true
    canvas.drawText(level.toString(), 48f, 48f - (paint.ascent() + paint.descent()) / 2f, paint)
    return Icon.createWithBitmap(bitmap)
  }
}
