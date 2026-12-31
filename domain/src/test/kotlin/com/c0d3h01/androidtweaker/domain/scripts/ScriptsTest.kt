package com.c0d3h01.androidtweaker.domain.scripts

import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptsTest {
  @Test fun theHeaderNamesAScript() {
    val text = "#!/system/bin/sh\n# name: More memory\n#about:  Frees it. \n\nwrite x 1\n# name: not this\n"
    assertEquals("More memory", ScriptText.name("mem", text))
    assertEquals("Frees it.", ScriptText.about(text))
    assertEquals("My tweak", ScriptText.name("my-tweak", "echo 1\n# name: too late\n"))
    assertNull(ScriptText.about("echo 1"))
  }

  @Test fun idsArePlainAndFree() {
    assertEquals("mas-memoria", ScriptText.idFor("Más memoria!", emptySet()))
    assertEquals("cpu-3", ScriptText.idFor("CPU", setOf("cpu", "cpu-2")))
    assertEquals("script", ScriptText.idFor("../../", emptySet()))
    assertTrue(ScriptText.idFor("a".repeat(200), emptySet()).length <= 40)
  }

  @Test fun toolsKeepNamesThatAShellCanCall() {
    assertEquals("busybox-arm64", ScriptText.toolName("busybox-arm64"))
    listOf("", "-rf", ".hidden", "a/b", "a b", "a;b").forEach { assertNull(it, ScriptText.toolName(it)) }
  }

  @Test fun textFromWindowsBecomesPlain() {
    assertEquals("a\nb\n", ScriptText.clean("\uFEFFa\r\nb"))
    assertEquals("", ScriptText.clean(""))
  }

  @Test fun aNewScriptReadsItsOwnHeader() {
    val text = ScriptText.template("Two\nlines", "What it does")
    assertEquals("Two lines", ScriptText.name("x", text))
    assertEquals("What it does", ScriptText.about(text))
    assertTrue(text, "\nlog \"Mode: \$MODE\"\n" in text)
  }

  @Test fun readsWhatTheEngineFound() {
    val review = ScriptReview.parse("kind: shell\nmistake: line 3: syntax error: unexpected end\nrisk: deletes 5\nrisk: new-kind 7\nfile: /proc/sys/vm/swappiness\n")!!
    assertEquals(FileKind.SHELL, review.kind)
    assertEquals("line 3: syntax error: unexpected end", review.mistake)
    assertEquals(listOf(ScriptRisk.DELETES to 5), review.risks)
    assertEquals(listOf("/proc/sys/vm/swappiness"), review.files)
    val program = ScriptReview.parse("kind: program\nmachine: arm\nfits: false\n")!!
    assertEquals("arm", program.machine)
    assertFalse(program.fits)
    assertNull(ScriptReview.parse("kind: missing\n"))
  }

  @Test fun theEngineGetsAListForEachMoment() {
    val settings = ScriptSettings().with("b", ScriptMoment.GAMING, true).with("a", ScriptMoment.GAMING, true).with("a", ScriptMoment.START, true)
      .with("b", ScriptMoment.GAMING, true).with("x; reboot", ScriptMoment.START, true)
    assertEquals(listOf("a", "b"), settings.at(ScriptMoment.of(Profile.GAMING)))
    assertEquals("SCRIPTS_BOOT=\"a\"\nSCRIPTS_BATTERY=\"\"\nSCRIPTS_BALANCED=\"\"\nSCRIPTS_PERFORMANCE=\"\"\nSCRIPTS_GAMING=\"a b\"\n", settings.conf())
    assertEquals(emptyList<String>(), settings.forget("a").with("b", ScriptMoment.GAMING, false).at(ScriptMoment.GAMING))
  }

  @Test fun commandsNameTheScript() {
    assertEquals("run mine t1 gaming", EngineCommand.RunScript("mine", "t1", Profile.GAMING).args)
    assertEquals("run mine t1", EngineCommand.RunScript("mine", "t1").args)
    assertEquals("boot-scripts", EngineCommand.StartScripts().args)
    assertFalse(EngineCommand.RunScript("mine", "t1").requiresRoot)
    assertTrue(EngineCommand.UndoScript("mine").requiresRoot)
  }
}
