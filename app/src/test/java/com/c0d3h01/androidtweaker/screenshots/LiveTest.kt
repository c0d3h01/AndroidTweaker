package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.app.AppNavigation
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.live.LiveActions
import com.c0d3h01.androidtweaker.feature.live.LiveContent
import com.c0d3h01.androidtweaker.feature.live.LiveUiState
import com.c0d3h01.androidtweaker.feature.live.LiveWidget
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.drawBatteryFlower
import com.c0d3h01.androidtweaker.ui.live.paint
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTest : UiTest() {
  private val samples = List(24) { i ->
    LiveSample(
      fps = 60f - (i * 7) % 25, cpu = 30f + (i * 11) % 50, cpuKHz = 2_400_000, cpuTemp = 74f, gpu = 61f, gpuHz = 680_000_000, gpuTemp = 58f,
      ramTotalKb = 8_000_000, ramFreeKb = 3_300_000, powerW = 3.4f, batteryTemp = 36f, battery = 76, network = 240_000,
    )
  }
  private var state by mutableStateOf(LiveUiState(LiveSettings(overlay = true), AccessMode.ROOT, samples))
  private val asked = mutableListOf<String>()
  private val actions = object : LiveActions {
    override fun update(change: (LiveSettings) -> LiveSettings) { state = state.copy(settings = change(state.settings)) }
    override fun show(on: Boolean) { asked += "show $on" }
    override fun allow() { asked += "allow" }
    override fun pin(widget: LiveWidget) { asked += "pin $widget" }
    override fun edit(widget: Int?) { state = state.copy(editing = widget) }
  }

  private fun shoot(name: String) {
    compose.mainClock.advanceTimeBy(3_000)
    compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
  }

  private fun open() = show { AppNavigation(TopLevel.TUNE, {}) { LiveContent(state, actions, {}) } }

  @Test fun theOverlayIsSetUpOnOnePage() {
    open()
    shoot("24-overlay")
    compose.onNodeWithText("Rings").performClick()
    compose.onNodeWithText("Lock it in place").performClick()
    // Scrolling ends with the row behind the tabs, where a tap would get one of them.
    compose.onNodeWithText("Memory in use").performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(LiveStyle.RINGS, state.settings.overlayLook.style)
    assertTrue(state.settings.locked)
    assertTrue(Reading.RAM in state.settings.overlayLook.readings)
    compose.onNodeWithText("Show the overlay").performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(listOf("show false"), asked)
  }

  @Test fun widgetsHaveTheirOwnLook() {
    open()
    compose.onNodeWithText("Widgets").performClick()
    shoot("25-widgets")
    compose.onNodeWithText("Add live values").performClick()
    compose.onNodeWithText("Chart").performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(listOf("pin LIVE"), asked)
    assertEquals(LiveStyle.CHART, state.settings.widgetLook.style)
    assertEquals(LiveStyle.LINE, state.settings.overlayLook.style)
  }

  @Test fun withoutAShellThePageSaysWhatIsMissing() {
    state = state.copy(mode = AccessMode.NONE, mayDraw = false, samples = samples.map { LiveSample(cpuKHz = it.cpuKHz, ramTotalKb = it.ramTotalKb, ramFreeKb = it.ramFreeKb, battery = it.battery) })
    open()
    compose.onNodeWithText("Allow").performClick()
    assertEquals(listOf("allow"), asked)
    assertEquals(6, compose.onAllNodesWithText("Needs root or Shizuku", substring = true).fetchSemanticsNodes().size)
  }

  /** Every style in every surrounding, as the overlay and the widgets draw it. */
  @Test fun allStylesFitTheirPlace() {
    val profiles = Profile.entries
    show {
      val measurer = rememberTextMeasurer()
      Column(Modifier.background(Color(0xFF6B7F8A)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiveStyle.entries.forEachIndexed { i, style ->
          val look = LiveLook(
            style, LiveColor.MODE, LiveBackground.entries[i % LiveBackground.entries.size],
            readings = listOf(Reading.FPS, Reading.CPU, Reading.CPU_TEMP, Reading.GPU, Reading.NETWORK),
          )
          Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val cells = look.cells(samples.last())
            val board = LiveBoard(measurer, this) { it.key.take(4).uppercase() }
            val colors = look.paint(profiles[i % profiles.size], night = true)
            val history = samples.map { look.cells(it).first().value.share }
            board.natural(cells, look, colors, history).draw(this)
          }
        }
      }
    }
    shoot("26-overlay-styles")
  }

  @Test fun aWidgetIsChangedOnItsOwn() {
    state = state.copy(settings = state.settings.adopt(listOf(4, 9)), placed = mapOf(4 to true, 9 to false), editing = 4)
    open()
    compose.onNodeWithText("Poster").performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(LivePreset.POSTER.look, state.settings.lookOf(4))
    assertEquals(LivePreset.RINGS.look, state.settings.lookOf(9))
    assertEquals(LivePreset.RINGS.look, state.settings.widgetLook)
    state = state.copy(editing = 9)
    compose.waitForIdle()
    assertEquals(0, compose.onAllNodesWithText("Poster").fetchSemanticsNodes().size)
  }

  /** Every preset, in a wide and in a square place. */
  @Test fun presetsAreFinished() {
    show {
      val measurer = rememberTextMeasurer()
      Column(Modifier.background(Color(0xFF6B7F8A)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LivePreset.entries.chunked(2).forEach { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pair.forEach { preset ->
              listOf(120, 60).forEach { width ->
                Canvas(Modifier.weight(width.toFloat()).height(80.dp)) {
                  val cells = preset.look.cells(samples.last())
                  val history = samples.map { preset.look.cells(it).first().value.share }
                  LiveBoard(measurer, this) { it.key.take(4).uppercase() }.fit(size, cells, preset.look, preset.look.paint(Profile.BALANCED, true), history).draw(this)
                }
              }
            }
          }
        }
      }
    }
    shoot("28-presets")
  }

  @Test fun widgetsFillAnyPlace() {
    val sizes = listOf(80 to 60, 150 to 150, 320 to 70, 320 to 160)
    show {
      val measurer = rememberTextMeasurer()
      Column(Modifier.background(Color(0xFF6B7F8A)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val look = LiveLook(LiveStyle.RINGS, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP), opacity = 100)
        sizes.forEach { (width, height) ->
          Canvas(Modifier.size(width.dp, height.dp)) {
            LiveBoard(measurer, this) { "RAM" }.fit(size, look.cells(samples.last()), look, look.paint(Profile.GAMING, true), emptyList()).draw(this)
          }
        }
        sizes.forEach { (width, height) ->
          Canvas(Modifier.size(width.dp, height.dp)) {
            drawBatteryFlower(76, "Discharging", "31.4 °C   2.1 W", Profile.BALANCED, BloomTrait.of(3), look.paint(Profile.BALANCED, true), measurer)
          }
        }
      }
    }
    shoot("27-widgets")
  }

  @Test fun theSizeSettingScalesTheOverlayEvenly() {
    val sizes = mutableListOf<Size>()
    show {
      val measurer = rememberTextMeasurer()
      Canvas(Modifier.size(10.dp)) {
        sizes.clear()
        LiveStyle.entries.forEach { style ->
          listOf(100, 200).forEach { percent ->
            val look = LiveLook(style, size = percent)
            sizes += LiveBoard(measurer, Density(density)) { "CPU" }.natural(look.cells(samples.last()), look, look.paint(null, false), List(24) { 0.5f }).size
          }
        }
      }
    }
    compose.waitForIdle()
    sizes.chunked(2).forEach { (one, two) ->
      assertEquals(2f, two.width / one.width, 0.05f)
      assertEquals(2f, two.height / one.height, 0.05f)
    }
  }
}
