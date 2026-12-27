package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineScriptTest {
  @Test fun applyRunsTheEngineWithTheProfileName() {
    val cmd = EngineScript.invoke("/data/app/x/lib/arm64/libtweaker.so", "/data/user/0/app/files/tweaker", EngineCommand.Apply(Profile.PERFORMANCE).args, "2026-11-15 10:00:00")
    assertTrue(cmd.contains("MODDIR='/data/user/0/app/files/tweaker' '/data/app/x/lib/arm64/libtweaker.so' 'apply' 'performance' 2>&1"))
    assertTrue(cmd.contains("2026-11-15 10:00:00"))
  }

  @Test fun forwardsArgumentsAsLiteralShellWords() {
    val cmd = EngineScript.invoke("/lib/engine", "/tmp/engine", EngineCommand.Restore("app's;name").args, "stamp")
    assertTrue(cmd.contains("/lib/engine' 'restore' 'app'\\''s;name' 2>&1"))
  }

  @Test fun parseReadsExitCodeAndStripsMarker() {
    val parsed = EngineScript.parse("write: cpu0 100 -> 200\n__AT_EXIT:0")
    assertEquals(0, parsed.exitCode)
    assertEquals("write: cpu0 100 -> 200", parsed.output)
    assertEquals(1, EngineScript.parse("denied\n__AT_EXIT:1").exitCode)
    assertEquals(-1, EngineScript.parse("shell died").exitCode)
  }

  @Test fun quoteEscapesSingleQuotes() {
    assertEquals("'a'\\''b'", EngineScript.quote("a'b"))
  }

  @Test fun rootRequirementMatchesTheEngineContract() {
    assertTrue(EngineCommand.Apply(Profile.BATTERY).requiresRoot)
    assertTrue(EngineCommand.Charge.requiresRoot)
    assertTrue(EngineCommand.ChargeReset.requiresRoot)
    assertTrue(EngineCommand.Misc.requiresRoot)
    assertTrue(EngineCommand.Clean(CleanTarget.RAM).requiresRoot)
    assertTrue(EngineCommand.Clean(CleanTarget.CACHE).requiresRoot)
    assertTrue(EngineCommand.Clean(CleanTarget.TRIM).requiresRoot)
    assertTrue(EngineCommand.GpuUnlock.requiresRoot)
    assertFalse(EngineCommand.Clean(CleanTarget.LOGS).requiresRoot)
    assertFalse(EngineCommand.CompileArt(ArtMode.PROFILE_GUIDED, includeSystem = false).requiresRoot)
    assertEquals(7, ArtProgress(total = 10, completed = 2, failed = 1).pending)
    assertFalse(EngineCommand.Feature.requiresRoot)
    assertFalse(EngineCommand.DozeForce.requiresRoot)
    assertFalse(EngineCommand.Bloat.requiresRoot)
    assertTrue(EngineCommand.Bloat.requiresPrimaryUser)
    assertTrue(EngineCommand.Restore("a.b").requiresPrimaryUser)
  }

  @Test fun commandArgumentsAreStable() {
    assertEquals("doze force", EngineCommand.DozeForce.args)
    assertEquals("power-save on", EngineCommand.PowerSave(true).args)
    assertEquals("datasaver off", EngineCommand.DataSaver(false).args)
    assertEquals("bg-kill", EngineCommand.BackgroundKill.args)
    assertEquals("clean art", EngineCommand.Clean(CleanTarget.ART).args)
  }

  @Test fun requireRootGuardsInsideTheShell() {
    val guarded = EngineScript.requireRoot("echo hi")
    assertTrue(guarded.startsWith("if [ \"\$(id -u)\" != 0 ]"))
    assertTrue(guarded.endsWith("\necho hi"))
  }
}
