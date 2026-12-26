package com.c0d3h01.androidtweaker.core.update

import com.c0d3h01.androidtweaker.screenshots.Fixtures
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateStateTest {
  private val info = Fixtures.update
  private val file = File("update.apk")
  private val installing = UpdateState.Installing(info, file, session = 7)

  @Test
  fun anUnansweredInstallDialogLeavesTheUpdateReady() {
    val waiting = installing.awaitingUser(7)
    assertEquals(UpdateState.Ready(info, file, session = 7), waiting)
    assertEquals(UpdateState.Failed(UpdateError.INSTALL, "cancelled", info), waiting.installFinished(7, "cancelled"))
    assertEquals(UpdateState.Idle, waiting.installFinished(7, null))
  }

  @Test
  fun aReplacedSessionCannotEndTheNewOne() {
    assertEquals(installing, installing.awaitingUser(6))
    assertEquals(installing, installing.installFinished(6, "abandoned"))
    val starting = UpdateState.Installing(info, file)
    assertEquals(starting, starting.installFinished(6, "abandoned"))
  }
}
