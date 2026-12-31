package com.c0d3h01.androidtweaker.feature.live

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.live.ButtonState
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.live.ButtonBoard
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.LocalTrait
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.sin

@Composable
internal fun screenHz() = LocalView.current.display?.refreshRate ?: 60f

/** Shows a look before the phone was read, and in the small pictures of the styles. */
private val EXAMPLE = LiveSample(60f, 42f, 2_400_000, 48f, 61f, 680_000_000, 47f, 8_000_000, 3_300_000, 3.4f, 34f, 76, 240_000)

internal class Boards(val names: Map<Reading, String>, val measurer: TextMeasurer, val profile: Profile?, val trait: BloomTrait, val night: Boolean, val hz: Float, val resources: Resources) {
  /** [fill]: as in a widget, which fills its place. */
  fun DrawScope.show(look: LiveLook, samples: List<LiveSample>, fill: Boolean) {
    if (look.actions.isNotEmpty()) return with(ButtonBoard(measurer, trait, resources)) {
      draw(look, look.paint(profile, night), ButtonState(profile), Reading.RAM.of(samples.lastOrNull() ?: EXAMPLE)?.share)
    }
    val cells = look.cells(samples.lastOrNull() ?: EXAMPLE, hz).ifEmpty { look.cells(EXAMPLE, hz) }
    val shares = samples.map { sample -> look.cells(sample, hz).firstOrNull()?.value?.share }
    val history = List((LiveHistory.LENGTH - shares.size).coerceAtLeast(0)) { null } + shares
    val board = LiveBoard(measurer, this, profile, trait, names::getValue)
    val paint = look.paint(profile, night)
    if (fill) return board.fit(size, cells, look, paint, history).draw(this)
    val natural = board.natural(cells, look, paint, history)
    val fits = minOf(1f, size.width / natural.size.width, size.height / natural.size.height)
    translate((size.width - natural.size.width * fits) / 2, (size.height - natural.size.height * fits) / 2) {
      scale(fits, Offset.Zero) { natural.draw(this) }
    }
  }

  /** A widget of [width] by [height] dp as it stands on a home screen, as large as fits. */
  fun DrawScope.showWidget(look: LiveLook, samples: List<LiveSample>, width: Int, height: Int, edge: Color? = null) {
    val real = Size(width.dp.toPx(), height.dp.toPx())
    val fits = minOf(1f, size.width / real.width, size.height / real.height)
    translate((size.width - real.width * fits) / 2, (size.height - real.height * fits) / 2) {
      scale(fits, Offset.Zero) {
        // Something to see through, as the wallpaper is.
        if (edge != null && (look.background == LiveBackground.NONE || look.opacity < 100)) drawRoundRect(WALLPAPER, size = real, cornerRadius = CornerRadius(look.corners.dp.toPx()))
        inset(0f, 0f, size.width - real.width, size.height - real.height) { show(look, samples, fill = true) }
        if (edge != null) drawRoundRect(edge, size = real, cornerRadius = CornerRadius(look.corners.dp.toPx()), style = Stroke(2.dp.toPx()))
      }
    }
  }
}

private val WALLPAPER = Color(0xFF5E7C8C)

@Composable
internal fun rememberBoards(): Boards {
  val names = Reading.entries.associateWith { stringResource(it.short) }
  val measurer = rememberTextMeasurer(64)
  val profile = LocalProfile.current
  val trait = LocalTrait.current
  val night = isSystemInDarkTheme()
  val hz = screenHz()
  val resources = LocalResources.current
  return remember(names, measurer, profile, trait, night, hz, resources) { Boards(names, measurer, profile, trait, night, hz, resources) }
}

/** The widget in its place, above the color of a wallpaper. */
@Composable
internal fun WidgetPreview(look: LiveLook, samples: List<LiveSample>, width: Int, height: Int) {
  val boards = rememberBoards()
  Canvas(Modifier.padding(bottom = 14.dp).fillMaxWidth().height(230.dp).clip(petal(34.dp, 9.dp)).background(WALLPAPER).padding(14.dp).clearAndSetSemantics {}) {
    with(boards) { showWidget(look, samples, width, height) }
  }
}

/** The real thing, above the flower of the mode so that its background can be judged. */
@Composable
internal fun Preview(look: LiveLook, samples: List<LiveSample>) {
  val boards = rememberBoards()
  val shape = LocalProfile.current ?: Profile.BALANCED
  Box(
    Modifier.padding(bottom = 22.dp).fillMaxWidth().height(200.dp).clip(petal(34.dp, 9.dp)).background(LocalPaint.current.tint).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
  ) {
    Bloom(shape.bloom, LocalPaint.current.mode.fill, Modifier.size(180.dp), count = 100)
    Canvas(Modifier.fillMaxSize().padding(12.dp)) { with(boards) { show(look, samples, fill = false) } }
  }
}

internal val WAVE = List(LiveHistory.LENGTH) { i -> EXAMPLE.copy(fps = 44 + 16 * sin(i * 0.55f), cpu = 48 + 34 * sin(i * 0.55f) * sin(i * 0.21f)) } + EXAMPLE
