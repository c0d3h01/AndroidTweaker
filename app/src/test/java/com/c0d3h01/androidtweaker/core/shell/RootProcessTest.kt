package com.c0d3h01.androidtweaker.core.shell

import com.c0d3h01.androidtweaker.domain.device.KernelFiles
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RootProcessTest {
  @Test
  fun framesOutputWithTrickyLines() {
    RootProcess(listOf("sh")).use { runner ->
      assertEquals("a\n__AT_X__\nb", runner.run("printf 'a\\n__AT_X__\\nb'").trimEnd())
      assertEquals("multiline\nok", runner.run("echo 'multiline'\necho ok").trimEnd())
    }
  }

  @Test
  fun passesEachLineOnBeforeTheCommandEnds() {
    RootProcess(listOf("sh")).use { runner ->
      val seen = mutableListOf<Pair<String, Long>>()
      val start = System.nanoTime()
      val all = runner.run("echo one; sleep 1; printf two", 10_000) { seen += it to (System.nanoTime() - start) / 1_000_000 }
      assertEquals(listOf("one", "two"), seen.map { it.first })
      assertTrue(seen[1].second - seen[0].second > 700)
      assertEquals("one\ntwo", all.trimEnd())
    }
  }

  @Test
  fun timesOutAndLeavesTheSessionClosed() {
    RootProcess(listOf("sh"), timeoutMillis = 100, grantTimeoutMillis = 100).use { runner ->
      assertThrows(IllegalStateException::class.java) { runner.run("sleep 2") }
      assertFalse(runner.isActive)
      assertThrows(IllegalStateException::class.java) { runner.run("echo unexpected") }
    }
  }

  @Test
  fun aRefusedSeparateSessionLeavesTheFirstOneOpen() {
    val once = Files.createTempDirectory("once").toFile()
    try {
      RootProcess(listOf("sh", "-c", "mkdir '$once/used' || exit 1; exec sh")).use { first ->
        assertEquals("ok", first.run("echo ok").trim())
        (first.separate() as RootProcess).use { second ->
          assertThrows(IllegalStateException::class.java) { second.run("echo no") }
        }
        assertEquals("ok", first.run("echo ok").trim())
      }
    } finally {
      once.deleteRecursively()
    }
  }

  @Test
  fun interruptedCommandIsNeverReplayed() {
    val journal = Files.createTempFile("shell-replay", ".log").toFile()
    try {
      val shell = "read -r _; echo ran >> '${journal.absolutePath}'; exit 1"
      RootProcess(listOf("sh", "-c", shell)).use { runner ->
        assertThrows(IllegalStateException::class.java) { runner.run("echo command") }
        assertFalse(runner.isActive)
        assertEquals(listOf("ran"), journal.readLines())
      }
    } finally {
      assertTrue(journal.delete())
    }
  }

  @Test
  fun readingsDoNotWaitBehindACommand() {
    RootProcess(listOf("sh")).use { runner ->
      runner.run("true")
      val slow = thread { runner.run("sleep 1") }
      while (runner.runIfFree("true") != null) Thread.sleep(5)
      slow.join()
      assertEquals("ok", runner.runIfFree("echo ok")?.trim())
    }
  }

  @Test
  fun readsManyFilesInOneCommand() {
    val dir = Files.createTempDirectory("kernel").toFile()
    try {
      File(dir, "zone0").mkdir()
      File(dir, "zone1").mkdir()
      File(dir, "zone0/type").writeText("cpu=big\n")
      File(dir, "zone0/temp").writeText("41000")
      File(dir, "zone1/temp").writeText("\n")
      RootProcess(listOf("sh")).use { runner ->
        val script = KernelFiles.script(listOf("$dir/zone*/type", "$dir/zone*/temp", "$dir/missing*/temp"))
        assertEquals(mapOf("$dir/zone0/type" to "cpu=big", "$dir/zone0/temp" to "41000"), KernelFiles.parse(runner.run(script)))
      }
    } finally {
      assertTrue(dir.deleteRecursively())
    }
  }

  @Test
  fun rootCheckRequiresTheActualUid() {
    assertTrue(CommandRunner { "0\n" }.isRoot())
    assertFalse(CommandRunner { "uid=0 is required\n2000\n" }.isRoot())
  }
}
