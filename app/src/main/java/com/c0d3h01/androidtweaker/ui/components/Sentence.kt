package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Readout
import com.c0d3h01.androidtweaker.ui.theme.petal as petalShape

/** A setting or a state that reads as a sentence. Its [SentenceScope.petal] words can be pressed. */
@Composable
fun Sentence(modifier: Modifier = Modifier, content: @Composable SentenceScope.() -> Unit) {
  FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), itemVerticalAlignment = Alignment.CenterVertically) { SentenceScope.content() }
}

object SentenceScope {
  /** Each word wraps on its own; a screen reader still gets the [text] in one piece. */
  @Composable
  fun words(text: String) {
    text.split(' ').forEachIndexed { i, word ->
      Text(
        word, Modifier.clearAndSetSemantics { if (i == 0) contentDescription = text },
        style = Readout.sentence,
      )
    }
  }

  @Composable
  fun petal(text: String, busy: Boolean = false, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    val interaction = rememberInteraction()
    Row(
      Modifier.minimumInteractiveComponentSize().pressScale(interaction, 0.92f).clip(petalShape(19.dp, 6.dp)).background(MaterialTheme.colorScheme.primaryContainer)
        .clickable(interaction, LocalIndication.current, role = Role.Button) {
          haptic(HapticFeedbackType.ContextClick)
          onClick()
        }
        .heightIn(min = 38.dp).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (busy) BusyIndicator(size = 18.dp)
      Text(text, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
  }
}
