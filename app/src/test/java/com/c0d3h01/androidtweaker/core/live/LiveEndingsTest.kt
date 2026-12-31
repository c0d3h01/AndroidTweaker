package com.c0d3h01.androidtweaker.core.live

import android.app.Application
import android.os.Looper
import com.c0d3h01.androidtweaker.LiveService
import com.c0d3h01.androidtweaker.LiveWidgetProvider
import com.c0d3h01.androidtweaker.Saved
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.RootShell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.core.shell.ShizukuShell
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The live values must stop when nothing shows them, and go on when the shell behind them ends. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class LiveEndingsTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val settings = LiveSettingsStore(Saved(LiveSettings()))
  private val selection = ProfileSelectionStore(Saved(ProfileSelection()))
  private var root: CommandRunner? = null

  private fun access(io: CoroutineDispatcher) = ShellAccess(
    object : RootShell() { override fun current() = root },
    ShizukuShell(context), AppSettingsStore(Saved(AppSettings())), io, CoroutineScope(io),
  )

  private fun source(access: ShellAccess, io: CoroutineDispatcher) = LiveSource(access, EngineFiles(context), BatteryReader(context), io)

  /** The user turned the overlay off while the start for turning it on was still on its way. */
  @Test
  fun aStartThatComesTooLateEndsToo() {
    val io = Dispatchers.Unconfined
    val access = access(io)
    val service = Robolectric.buildService(LiveService::class.java).get().also {
      it.store = settings
      it.selection = selection
      it.source = source(access, io)
      it.controller = LiveController(context, settings, access, io)
      it.widgets = WidgetPainter(context, settings, selection, AppSettingsStore(Saved(AppSettings())))
    }
    for (start in 1..2) {
      service.onStartCommand(null, 0, start)
      shadowOf(Looper.getMainLooper()).idle()
      assertEquals(start, shadowOf(service).stopSelfId)
    }
  }

  @Test
  fun theLastLiveWidgetEndsTheConstantReading() = runBlocking<Unit> {
    settings.update { it.copy(widgetSeconds = 5) }
    LiveWidgetProvider().also {
      it.settings = settings
      it.scope = CoroutineScope(Dispatchers.Unconfined)
      it.painter = WidgetPainter(context, settings, selection, AppSettingsStore(Saved(AppSettings())))
    }.onDisabled(context)
    assertEquals(0, settings.current().widgetSeconds)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun aShellThatEndedIsNoticed() = runTest {
    val io = StandardTestDispatcher(testScheduler)
    val access = access(io)
    root = CommandRunner {
      root = null
      error("Root shell disconnected")
    }
    val reading = launch { source(access, io).samples(1000).collect {} }
    advanceTimeBy(100)
    assertEquals(null, root)
    advanceTimeBy(5_000)
    assertEquals(AccessMode.NONE, access.mode.value)
    reading.cancel()
  }
}
