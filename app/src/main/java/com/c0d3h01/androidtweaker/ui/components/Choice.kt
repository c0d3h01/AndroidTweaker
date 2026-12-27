package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * An option with several values. The row shows the current one and opens the list.
 * The first option is the default: any other one is shown in the primary color.
 */
@Composable
fun <T> ChoiceRow(
  title: String,
  options: List<T>,
  selected: T,
  label: (T) -> String,
  onSelect: (T) -> Unit,
  description: String? = null,
  sheetNote: String? = description,
  enabled: Boolean = true,
  leading: (@Composable (T) -> Unit)? = null,
) {
  var open by rememberSaveable { mutableStateOf(false) }
  NavRow(title, description = description, value = label(selected), accent = selected != options.first(), enabled = enabled) { open = true }
  if (!open) return
  val scope = rememberCoroutineScope()
  val sheet = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
  ModalBottomSheet(onDismissRequest = { open = false }, sheetState = sheet, shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)) {
    Text(title, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
    if (sheetNote != null) {
      Text(
        sheetNote, Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    ChoiceList(
      options, selected, label,
      onSelect = {
        onSelect(it)
        scope.launch { sheet.hide() }.invokeOnCompletion { open = false }
      },
      leading = leading,
    )
  }
}

/** Every value of an option, one per row. A [selected] value that [options] lacks is listed too. */
@Composable
fun <T> ChoiceList(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, leading: (@Composable (T) -> Unit)? = null) {
  val haptic = rememberHaptic()
  Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()) {
    (options + selected).distinct().forEach { option ->
      val active = option == selected
      Row(
        Modifier.fillMaxWidth()
          .selectable(active, role = Role.RadioButton) {
            haptic(HapticFeedbackType.SegmentTick)
            onSelect(option)
          }
          .heightIn(min = 50.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        leading?.invoke(option)
        val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        Text(label(option), Modifier.weight(1f), style = if (active) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium, color = color)
        if (active) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = color)
      }
    }
  }
}
