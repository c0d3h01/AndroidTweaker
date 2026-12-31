package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.controls.PetalWord
import com.c0d3h01.androidtweaker.ui.components.controls.SwitchSeed
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** A setting or a state that reads as a sentence. Its petal words can be pressed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Sentence(modifier: Modifier = Modifier, small: Boolean = false, gap: Dp = if (small) 0.dp else 26.dp, content: @Composable SentenceScope.() -> Unit) {
  val scope = if (small) SmallWords else LargeWords
  FlowRow(modifier.padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 6.dp)) { scope.content() }
}

private val SmallWords = SentenceScope(Type.smallSentence, 44.dp)
private val LargeWords = SentenceScope(Type.sentence, 48.dp)
private val WordShape = petal(19.dp, 6.dp)

class SentenceScope internal constructor(private val style: TextStyle, private val line: Dp) {
  /** Each word wraps on its own; a screen reader still gets the [text] in one piece. */
  @Composable
  fun words(text: String) {
    if (text.isBlank()) return
    text.trim().split(' ').forEachIndexed { i, word ->
      Box(Modifier.heightIn(min = line), contentAlignment = Alignment.CenterStart) {
        Text(word, Modifier.clearAndSetSemantics { if (i == 0) contentDescription = text }, style = style)
      }
    }
  }

  /** A word that opens or runs something. [after] is the mark that follows it. */
  @Composable
  fun petal(text: String, after: String = "", busy: Boolean = false, done: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = Word(after, enabled) {
    val haptic = rememberHaptic()
    val interaction = rememberInteraction()
    PetalWord(
      text,
      Modifier.pressScale(interaction, 0.92f).clip(WordShape).clickable(interaction, indication = null, enabled = enabled && !busy, role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      },
      style, 38.dp, 14.dp, WordShape, busy, done,
    )
  }

  /** A word that stands for one of several values. */
  @Composable
  fun <T> pick(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, after: String = "", enabled: Boolean = true) = Word(after, enabled) {
    val picker = rememberPicker(options, selected, label, onSelect)
    val interaction = rememberInteraction()
    PetalWord(
      label(selected),
      Modifier.pressScale(interaction, 0.92f).then(picker.anchor(enabled)).clip(WordShape)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.DropdownList) { picker.show() },
      style, 38.dp, 14.dp, WordShape,
    )
  }

  /** Words that are true or not. Their seed flowers when they are. */
  @Composable
  fun switch(text: String, on: Boolean, after: String = "", enabled: Boolean = true, onChange: (Boolean) -> Unit) = Word(after, enabled) {
    val paint = LocalPaint.current
    val haptic = rememberHaptic()
    val interaction = rememberInteraction()
    val fill by animateColorAsState(if (on) paint.solid else paint.solid.copy(alpha = 0f), Motion.fade(), label = "wordFill")
    val ink by animateColorAsState(if (on) Color.White else paint.ink2, Motion.fade(), label = "wordInk")
    val edge by animateColorAsState(if (on) paint.off.copy(alpha = 0f) else paint.off, Motion.fade(), label = "wordEdge")
    Row(
      Modifier.pressScale(interaction, 0.92f).clip(WordShape).background(fill).border(1.5.dp, edge, WordShape)
        .toggleable(on, interaction, indication = null, enabled = enabled, role = Role.Switch) {
          haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
          onChange(it)
        }
        .heightIn(min = 38.dp).padding(horizontal = 14.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SwitchSeed(on)
      Text(text, style = style.copy(fontWeight = FontWeight.Bold), color = ink)
    }
  }

  @Composable
  private fun Word(after: String, enabled: Boolean, content: @Composable () -> Unit) =
    Row(Modifier.padding(horizontal = 2.dp).heightIn(min = line).alpha(if (enabled) 1f else 0.45f), verticalAlignment = Alignment.CenterVertically) {
      content()
      if (after.isNotEmpty()) Text(after, Modifier.padding(start = 1.dp).clearAndSetSemantics {}, style = style)
    }
}
