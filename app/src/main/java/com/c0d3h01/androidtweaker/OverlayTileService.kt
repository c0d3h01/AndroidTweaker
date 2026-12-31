package com.c0d3h01.androidtweaker

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.live.LiveController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick Settings tile that shows and hides the overlay, also in the middle of a game. */
@AndroidEntryPoint
class OverlayTileService : TileService() {
  @Inject lateinit var settings: LiveSettingsStore
  @Inject lateinit var controller: LiveController

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var job: Job? = null

  override fun onStartListening() {
    super.onStartListening()
    job?.cancel()
    job = scope.launch {
      settings.data.collect { now ->
        val tile = qsTile ?: return@collect
        tile.label = getString(R.string.live_tile)
        tile.state = if (now.overlay && controller.mayDraw()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
      }
    }
  }

  override fun onStopListening() {
    job?.cancel()
    super.onStopListening()
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  override fun onClick() {
    if (controller.mayDraw()) scope.launch { controller.update { it.copy(overlay = !it.overlay) } } else openApp()
  }

  /** The app explains and asks for the permission. */
  @SuppressLint("StartActivityAndCollapseDeprecated")
  private fun openApp() {
    val intent = DeepLink.LIVE.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34) {
      startActivityAndCollapse(PendingIntent.getActivity(this, DeepLink.LIVE.ordinal, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }
}
