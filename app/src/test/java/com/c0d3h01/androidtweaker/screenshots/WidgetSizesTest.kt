package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.live.ButtonState
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.live.ButtonBoard
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test

class WidgetSizesTest : UiTest() {
  private val sample = LiveSample(
    fps = 60f, cpu = 42f, cpuKHz = 2_400_000, cpuTemp = 47f, gpu = 61f, gpuHz = 680_000_000, gpuTemp = 58f,
    ramTotalKb = 8_000_000, ramFreeKb = 3_300_000, powerW = 3.4f, batteryTemp = 36f, battery = 76, network = 240_000,
  )

  /** The finished designs in the same places. */
  @Test fun everyDesignFitsEveryPlace() = shoot("28-presets", LivePreset.entries.map { it.look })

  /** Every style in the places that home screens have: 1×1, 2×1, 4×1, 2×2 and 4×2. */
  @Test fun everyStyleFitsEveryPlace() = shoot(
    "29-widget-sizes",
    LiveStyle.entries.map { LiveLook(it, background = LiveBackground.DARK, opacity = 100, readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY, Reading.BATTERY_TEMP)) },
  )

  private fun shoot(name: String, looks: List<LiveLook>) {
    val sizes = listOf(80 to 95, 180 to 95, 390 to 95, 180 to 205, 390 to 205)
    show {
      val measurer = rememberTextMeasurer(512)
      val context = LocalContext.current
      CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * 0.3f, 1f)) {
        Column(Modifier.background(Color(0xFF6B7F8A)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          looks.forEach { look ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              sizes.forEach { (width, height) ->
                Canvas(Modifier.size(width.dp, height.dp)) {
                  if (look.actions.isNotEmpty()) with(ButtonBoard(measurer, BloomTrait.of(BloomTrait.DEFAULT_SEED), context.resources)) {
                    draw(look, look.paint(Profile.BALANCED, true), ButtonState(Profile.BALANCED), 0.58f)
                  } else LiveBoard(measurer, this) { context.getString(it.short) }
                    .fit(size, look.cells(sample), look, look.paint(Profile.BALANCED, true), List(24) { i -> (i * 7 % 24) / 24f }).draw(this)
                }
              }
            }
          }
        }
      }
    }
    compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
  }
}
