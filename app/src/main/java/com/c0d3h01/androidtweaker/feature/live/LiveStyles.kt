package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** Pictures to choose from, [across] in a row. */
@Composable
internal fun <T> TileRows(items: List<T>, across: Int, tile: @Composable (T, Modifier) -> Unit) =
  Column(Modifier.fillMaxWidth().clip(petal(22.dp, 7.dp)).background(LocalPaint.current.soft).padding(horizontal = 4.dp, vertical = 5.dp), Arrangement.spacedBy(6.dp)) {
    items.chunked(across).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { tile(it, Modifier.weight(1f)) }
        repeat(across - row.size) { Box(Modifier.weight(1f)) }
      }
    }
  }

/** A widget as it looks in a place of [width] by [height] dp, drawn smaller. */
@Composable
internal fun WidgetTile(name: String, look: LiveLook, width: Int, height: Int, boards: Boards, samples: List<LiveSample>, modifier: Modifier, onClick: () -> Unit) =
  Tile(name, null, modifier.padding(vertical = 4.dp), onClick) {
    Canvas(Modifier.fillMaxWidth().height(if (width > 200) 82.dp else 97.dp).clearAndSetSemantics {}) { with(boards) { showWidget(look, if (look.style == LiveStyle.CHART) WAVE else samples, width, height) } }
  }

/** Each style as a small picture of itself. */
@Composable
internal fun Styles(styles: List<LiveStyle>, look: LiveLook, samples: List<LiveSample>, change: (LiveLook) -> Unit) = Section(stringResource(R.string.live_style)) {
  val boards = rememberBoards()
  // One line of pictures, which scrolls to the side.
  Row(Modifier.rowOut(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
    styles.forEach { style -> StyleTile(style, look, boards, Modifier.width(93.dp)) { change(look.copy(style = style)) } }
  }
}

@Composable
private fun StyleTile(style: LiveStyle, look: LiveLook, boards: Boards, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  // Few readings, so that the picture can be read. The page is behind it, so the text takes its colors.
  val small = look.copy(
    style = style, background = if (paint.dark) LiveBackground.DARK else LiveBackground.LIGHT, opacity = 0, names = true,
    readings = when (style) {
      LiveStyle.LINE -> listOf(Reading.RAM, Reading.BATTERY)
      LiveStyle.CHART, LiveStyle.BIG, LiveStyle.BLOOM -> listOf(Reading.BATTERY, Reading.RAM)
      else -> listOf(Reading.BATTERY, Reading.RAM, Reading.BATTERY_TEMP)
    },
  )
  Tile(stringResource(style.label), style == look.style, modifier, onClick) {
    Canvas(Modifier.fillMaxWidth().height(77.5.dp).clearAndSetSemantics {}) { with(boards) { showWidget(small, WAVE, 180, 165) } }
  }
}

/** A picture with its name: one to choose, or with [chosen] null one to open. */
@Composable
private fun Tile(name: String, chosen: Boolean?, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  Column(
    modifier.pressScale(interaction, 0.95f).then(
      if (chosen == null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
      else Modifier.clip(petal(18.dp, 6.dp)).background(if (chosen) paint.tint else paint.soft).selectable(chosen, interaction, indication = null, role = Role.RadioButton) {
        haptic(HapticFeedbackType.SegmentTick)
        onClick()
      }.padding(top = 2.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
    ),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    picture()
    Text(name, style = Type.label.copy(fontWeight = if (chosen == true) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (chosen == true) paint.mode.text else paint.ink2)
  }
}
