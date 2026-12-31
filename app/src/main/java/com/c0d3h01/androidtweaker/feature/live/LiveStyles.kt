package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.ui.components.Section
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.rowOut
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** Finished looks, each drawn as the widget that it makes. */
@Composable
internal fun Presets(look: LiveLook, samples: List<LiveSample>, change: (LiveLook) -> Unit) {
  val boards = rememberBoards()
  // One moment is enough: so many pictures don't have to be drawn again every second.
  val shown = remember(samples.isEmpty()) { samples.takeLast(1) }
  var all by rememberSaveable { mutableStateOf(false) }
  Section(
    stringResource(R.string.live_presets), foot = stringResource(R.string.live_presets_foot),
    action = if (all) stringResource(R.string.live_presets_fewer) else stringResource(R.string.live_presets_all, LivePreset.entries.size), onAction = { all = !all },
  ) { PresetGrid(if (all) LivePreset.entries else LivePreset.entries.take(FIRST_PRESETS), look, boards, shown, change) }
}

private const val FIRST_PRESETS = 12

@Composable
private fun PresetGrid(presets: List<LivePreset>, look: LiveLook, boards: Boards, shown: List<LiveSample>, change: (LiveLook) -> Unit) {
  Column(Modifier.rowOut().padding(top = 6.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    presets.chunked(2).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { preset ->
          Tile(stringResource(preset.label), preset.look == look, Modifier.weight(1f), { change(preset.look) }) {
            // Something to see through, as the wallpaper is.
            val behind = if (preset.look.background == LiveBackground.NONE || preset.look.opacity < 100) Color(0xFF5E7C8C) else Color.Transparent
            Canvas(Modifier.fillMaxWidth().height(96.dp).clip(petal(26.dp, 26.dp)).background(behind).border(1.dp, LocalPaint.current.off, petal(26.dp, 26.dp)).clearAndSetSemantics {}) {
              with(boards) { show(preset.look, if (preset.look.style == LiveStyle.CHART) WAVE else shown, fill = true) }
            }
          }
        }
      }
    }
  }
}

/** Each style as a small picture of itself. */
@Composable
internal fun Styles(look: LiveLook, samples: List<LiveSample>, change: (LiveLook) -> Unit) = Section(stringResource(R.string.live_style)) {
  val boards = rememberBoards()
  Column(Modifier.rowOut().padding(top = 6.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LiveStyle.entries.chunked(3).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { style -> StyleTile(style, look, boards, Modifier.weight(1f)) { change(look.copy(style = style)) } }
        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun StyleTile(style: LiveStyle, look: LiveLook, boards: Boards, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  // Few readings, so that the picture can be read. The page is behind it, so the text takes its colors.
  val small = look.copy(
    style = style, background = if (paint.dark) LiveBackground.DARK else LiveBackground.LIGHT, opacity = 0, names = true,
    readings = when (style) {
      LiveStyle.LINE, LiveStyle.TILES -> listOf(Reading.FPS, Reading.CPU)
      LiveStyle.RINGS -> listOf(Reading.CPU, Reading.GPU)
      LiveStyle.CHART, LiveStyle.BIG, LiveStyle.BLOOM -> listOf(Reading.FPS)
      else -> listOf(Reading.FPS, Reading.CPU, Reading.GPU)
    },
  )
  Tile(stringResource(style.label), style == look.style, modifier, onClick) {
    Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {}) { with(boards) { show(small, WAVE, fill = true) } }
  }
}

/** One of several pictures to choose from. */
@Composable
private fun Tile(name: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  Column(
    modifier.pressScale(interaction, 0.94f).clip(petal(28.dp, 8.dp)).background(if (chosen) paint.tint else Color.Transparent)
      .selectable(chosen, interaction, indication = null, role = Role.RadioButton) {
        haptic(HapticFeedbackType.SegmentTick)
        onClick()
      }.padding(top = 8.dp, bottom = 10.dp, start = 4.dp, end = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    picture()
    Text(name, style = Type.label.copy(fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (chosen) paint.mode.text else paint.ink2)
  }
}
