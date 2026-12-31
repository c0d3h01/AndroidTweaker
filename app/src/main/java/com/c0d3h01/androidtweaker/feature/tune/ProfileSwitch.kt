package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.Motion

private val INSET = 4.dp
private val NAME_PADDING = 8.dp

/** All profiles by name, in as few rows as keep every name whole. [pending] is being applied right now. */
@Composable
fun ProfileSwitch(selected: Profile?, onSelect: (Profile) -> Unit, modifier: Modifier = Modifier, pending: Profile? = null) {
  val measurer = rememberTextMeasurer()
  val haptic = rememberHaptic()
  val style = MaterialTheme.typography.labelLargeEmphasized
  val names = Profile.entries.associateWith { stringResource(it.label) }
  val widths = with(LocalDensity.current) { names.mapValues { (_, name) -> measurer.measure(name, style, softWrap = false).size.width.toDp() + NAME_PADDING * 2 + 1.dp } }
  BoxWithConstraints(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).padding(INSET)) {
    // Four names share a row in proportion to their length, two get half each.
    val perRow = when {
      widths.values.fold(0.dp) { sum, width -> sum + width } <= maxWidth -> 4
      widths.values.all { it <= maxWidth / 2 } -> 2
      else -> 1
    }
    Column(Modifier.selectableGroup()) {
      Profile.entries.chunked(perRow).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
          row.forEach { profile ->
            val active = profile == selected
            val container by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer, Motion.effects(), label = "segment")
            val content = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
              Modifier.weight(if (perRow == 4) widths.getValue(profile).value else 1f)
                .clip(MaterialTheme.shapes.small).background(container)
                .selectable(active, role = Role.RadioButton) {
                  haptic(HapticFeedbackType.SegmentTick)
                  onSelect(profile)
                }
                .heightIn(min = 44.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(names.getValue(profile), Modifier.alpha(if (profile == pending) 0f else 1f), color = content, style = style, maxLines = 1)
              if (profile == pending) BusyIndicator(color = content)
            }
          }
        }
      }
    }
  }
}
