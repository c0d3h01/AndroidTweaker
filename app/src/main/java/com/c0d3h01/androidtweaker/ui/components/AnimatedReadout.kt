package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * Text that rolls each changed character like an odometer: up when the value
 * grows, down when it shrinks. Unchanged characters stay still. Screen readers get
 * the whole text, not its characters.
 */
@Composable
fun RollingText(
  text: String,
  style: TextStyle,
  modifier: Modifier = Modifier,
  color: Color = LocalContentColor.current,
) {
  Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
    text.forEachIndexed { index, char ->
      AnimatedContent(
        targetState = char,
        transitionSpec = {
          val up = targetState > initialState
          (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { h -> if (up) h else -h } + fadeIn(Motion.effects()))
            .togetherWith(slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { h -> if (up) -h else h } + fadeOut(Motion.effects()))
        },
        label = "digit$index",
      ) { c ->
        Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
      }
    }
  }
}
