package com.c0d3h01.androidtweaker.core.platform

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class UsageReaderTest {
  private val app: Application = ApplicationProvider.getApplicationContext()
  private val ops = app.getSystemService(AppOpsManager::class.java)
  private val usage = UsageReader(app).also { mode(AppOpsManager.MODE_DEFAULT) }
  private fun mode(mode: Int) = shadowOf(ops).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, mode)

  @Test fun aShellGrantsAccessToThisAppOnly() {
    val commands = mutableListOf<String>()
    assertTrue(usage.grant(CommandRunner { commands += it; mode(AppOpsManager.MODE_ALLOWED); "" }))
    assertEquals(listOf("cmd appops set --user ${Process.myUid() / 100_000} ${app.packageName} GET_USAGE_STATS allow"), commands)
  }

  /** Some phones don't let the ADB shell change permissions: the user then does it in Settings. */
  @Test fun aRefusalIsNotTakenForAccess() {
    assertFalse(usage.grant(CommandRunner { "Error: SecurityException" }))
    assertFalse(usage.grant(CommandRunner { throw IOException("closed") }))
  }

  /** Android writes an event down a moment after it happened, and by then this may have looked. */
  @Test fun anAppSwitchThatWasWrittenDownLateCounts() {
    val events = shadowOf(app.getSystemService(UsageStatsManager::class.java))
    val now = System.currentTimeMillis()
    events.addEvent("game", now - 60_000, UsageEvents.Event.MOVE_TO_FOREGROUND)
    assertEquals("game", usage.foreground())
    events.addEvent("game", now - 20, UsageEvents.Event.MOVE_TO_BACKGROUND)
    events.addEvent("reader", now - 10, UsageEvents.Event.MOVE_TO_FOREGROUND)
    assertEquals("reader", usage.foreground())
  }
}
