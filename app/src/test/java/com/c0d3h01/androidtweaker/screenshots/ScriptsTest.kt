package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.c0d3h01.androidtweaker.app.AppNavigation
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.ScriptRun
import com.c0d3h01.androidtweaker.core.scripts.ScriptShelf
import com.c0d3h01.androidtweaker.core.scripts.Tool
import com.c0d3h01.androidtweaker.core.scripts.TweakScript
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.ApplyReport
import com.c0d3h01.androidtweaker.domain.scripts.FileKind
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.domain.scripts.ScriptRisk
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings
import com.c0d3h01.androidtweaker.feature.scripts.ScriptActions
import com.c0d3h01.androidtweaker.feature.scripts.ScriptContent
import com.c0d3h01.androidtweaker.feature.scripts.ScriptPage
import com.c0d3h01.androidtweaker.feature.scripts.ScriptQuestion
import com.c0d3h01.androidtweaker.feature.scripts.ScriptWish
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsActions
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsContent
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsUiState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptsTest : UiTest() {
  private val asked = mutableListOf<String>()
  private val list = object : ScriptsActions {
    override fun create(name: String, about: String) { asked += "create $name: $about" }
    override fun scriptFor(tool: String) { asked += "script for $tool" }
    override fun deleteTool(name: String) { asked += "remove $name" }
    override fun resumeStart() { asked += "resume" }
  }
  private val actions = object : ScriptActions {
    override fun run() { asked += "run" }
    override fun stop() { asked += "stop" }
    override fun undo() { asked += "undo" }
    override fun setMoment(moment: ScriptMoment, on: Boolean) { asked += "$moment $on" }
    override fun save(text: String) { asked += "save $text" }
    override fun answer(yes: Boolean) { asked += "answer $yes" }
    override fun delete() { asked += "delete" }
    override fun share() = Unit
  }

  private val mine = TweakScript("zram", "Bigger zram", "Gives compressed memory more room.", ScriptOrigin.OWN, false, "h1")
  private val cpu = TweakScript("cpu", "CPU", "Governor, boost and speed limits.", ScriptOrigin.MODE, true, "h2")
  private val gpu = TweakScript("gpu", "GPU", "How fast the graphics chip may run.", ScriptOrigin.MODE, false, "h3")
  private val clean = TweakScript("clean-ram", "Free memory", "Closes background apps and empties the file cache.", ScriptOrigin.CLEAN, false, "h4")
  private val state = ScriptsUiState(
    AccessMode.ROOT, ScriptShelf(listOf(mine, cpu, gpu, clean), listOf(Tool("busybox", 1_900_000))),
    ScriptSettings().with("zram", ScriptMoment.START, true).with("zram", ScriptMoment.GAMING, true),
  )
  private val text = "#!/system/bin/sh\n# name: Bigger zram\n# about: Gives compressed memory more room.\n\nswapoff /dev/block/zram0\n" +
    "write /sys/block/zram0/reset 1\nwrite /sys/block/zram0/disksize 6G\nmkswap /dev/block/zram0 && swapon /dev/block/zram0\n"
  private val page = ScriptPage(
    mine, text, ScriptReview(FileKind.SHELL, risks = listOf(ScriptRisk.PARTITIONS to 5), files = listOf("/sys/block/zram0/reset", "/sys/block/zram0/disksize")),
  )
  private val done = ScriptRun("zram", listOf("Mode: gaming", "set /sys/block/zram0/disksize 6G", "fail: /sys/block/zram0/reset refused 1"), exitCode = 0, report = ApplyReport(3, 1, 0, 0))

  private fun shoot(name: String) {
    compose.mainClock.advanceTimeBy(3_000)
    compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
  }

  @Test fun theListOpensAScript() {
    val opened = mutableListOf<Route>()
    show { AppNavigation(TopLevel.TUNE, {}) { ScriptsContent(state, list, { asked += "import" }, {}) { opened += it } } }
    shoot("20-scripts")
    compose.onNodeWithText("When the phone starts, With Gaming").assertIsDisplayed()
    compose.onNodeWithText("Edited").assertIsDisplayed()
    compose.onNodeWithText("Bigger zram").performClick()
    compose.onNodeWithContentDescription("Import a file").performClick()
    assertEquals(listOf<Route>(Route.Script("zram")), opened)
    assertEquals(listOf("import"), asked)
  }

  @Test fun aNewScriptNeedsAName() {
    show { ScriptsContent(state, list, {}, {}) {} }
    compose.onNodeWithContentDescription("New script").performClick()
    compose.onNodeWithText("Create").assertIsNotEnabled()
    compose.onNodeWithContentDescription("Name").performTextInput("Fast charge")
    shoot("20b-new-script")
    compose.onNodeWithText("Create").performClick()
    compose.waitForIdle()
    assertEquals(listOf("create Fast charge: "), asked)
  }

  @Test fun aProgramGetsAScript() {
    show { ScriptsContent(state, list, {}, {}) {} }
    compose.onNodeWithText("busybox").performClick()
    compose.onNodeWithText("Make a script for it").performClick()
    compose.waitForIdle()
    assertEquals(listOf("script for busybox"), asked)
  }

  @Test fun pausedStartScriptsAreTold() {
    show { ScriptsContent(state.copy(settings = state.settings.copy(startPending = true)), list, {}, {}) {} }
    compose.onNodeWithText("Turn on").performClick()
    assertEquals(listOf("resume"), asked)
  }

  @Test fun aScriptShowsWhatItTouchesAndItsOutput() {
    show { AppNavigation(TopLevel.TUNE, {}) { ScriptContent(page.copy(undoable = true), state.copy(run = done), actions, {}) } }
    shoot("21-script")
    compose.onNodeWithText("Finished. 3 changed, 1 already set").assertIsDisplayed()
    compose.onNodeWithText("Writes to storage partitions").assertExists()
    compose.onNodeWithText("Run again").performClick()
    compose.onNodeWithText("Undo its changes").performClick()
    compose.onNodeWithText("Balanced").performClick()
    compose.onNodeWithText("Gaming").performClick()
    assertEquals(listOf("run", "undo", "BALANCED true", "GAMING false"), asked)
  }

  @Test fun aRunningScriptCanBeStopped() {
    show { ScriptContent(page, state.copy(run = done.copy(exitCode = null)), actions, {}) }
    compose.onNodeWithText("Stop").performClick()
    assertEquals(listOf("stop"), asked)
  }

  @Test fun aQuestionComesWithWhatItTouches() {
    show { ScriptContent(page.copy(question = ScriptQuestion(ScriptWish.Run, page.review)), state, actions, {}) }
    shoot("22-script-question")
    compose.onAllNodesWithText("Run").onLast().performClick()
    compose.waitForIdle()
    assertEquals(listOf("answer true"), asked)
  }

  @Test fun aMistakeCanOnlyBeFixed() {
    val broken = ScriptReview(FileKind.SHELL, mistake = "line 9: syntax error: unexpected 'done'")
    show { ScriptContent(page.copy(review = broken), state, actions, {}) }
    compose.onNodeWithText("Run").assertIsNotEnabled()
    compose.onNodeWithText("line 9: syntax error: unexpected 'done'. None of it runs until this is fixed.", substring = true).assertIsDisplayed()
  }

  @Test fun theEditorSavesAndClosesWithTheNewText() {
    var shown by mutableStateOf(page)
    show { AppNavigation(TopLevel.TUNE, {}) { ScriptContent(shown, state, actions, {}, edit = true) } }
    shoot("23-script-editor")
    compose.onNodeWithText("Save").assertIsNotEnabled()
    compose.onNode(hasSetTextAction()).performTextReplacement("echo 1")
    compose.onNodeWithText("Save").performClick()
    assertEquals(listOf("save echo 1"), asked)
    shown = page.copy(script = mine.copy(hash = "new"), text = "echo 1\n")
    compose.onNodeWithText("Edit").assertExists()
  }

  @Test fun leavingTheEditorAsksFirst() {
    show { ScriptContent(page, state, actions, {}, edit = true) }
    compose.onNode(hasSetTextAction()).performTextReplacement("echo 1")
    compose.onNodeWithContentDescription("Back").performClick()
    compose.onNodeWithText("Keep editing").performClick()
    compose.onNodeWithContentDescription("Back").performClick()
    compose.onNodeWithText("Discard").performClick()
    compose.onNodeWithText("Edit").assertExists()
    assertEquals(emptyList<String>(), asked)
  }

  @Test fun anEditedTweakCanBeRestored() {
    show { ScriptContent(ScriptPage(cpu, "echo 1\n"), state, actions, {}) }
    compose.onNodeWithText("Run").assertDoesNotExist()
    compose.onNodeWithText("Restore the original").performClick()
    compose.onAllNodesWithText("Restore the original").onLast().performClick()
    compose.waitForIdle()
    assertEquals(listOf("delete"), asked)
  }
}
