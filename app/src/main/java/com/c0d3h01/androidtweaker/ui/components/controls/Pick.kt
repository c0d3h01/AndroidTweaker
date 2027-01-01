package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalLocked
import com.c0d3h01.androidtweaker.ui.components.sheets.Anchor
import com.c0d3h01.androidtweaker.ui.components.sheets.Menu
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** The menu of one word. */
internal class Picker<T> {
  var open by mutableStateOf(false)
  /** The option under a finger that opened the menu and has not left the screen. */
  var hover by mutableStateOf<T?>(null)
  var word: LayoutCoordinates? = null
  val places = mutableMapOf<T, Anchor>()
  /** Called with the option under the finger when it leaves. */
  var released: ((T?) -> Unit)? = null

  fun show() {
    places.clear()
    hover = null
    open = true
  }

  fun optionAt(x: Float, y: Float): T? = places.entries.firstOrNull { (_, at) -> x in at.left..at.right && y in at.top..at.bottom }?.key
}

/** Remembers a menu with [options]. A [selected] value that the options lack is offered too, so that opening it never loses one. */
@Composable
internal fun <T> rememberPicker(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit): Picker<T> {
  val picker = remember { Picker<T>() }
  val haptic = rememberHaptic()
  val select by rememberUpdatedState(onSelect)
  picker.released = { option ->
    if (option != null) {
      picker.open = false
      select(option)
    }
  }
  if (picker.open) {
    val at = remember { picker.word?.takeIf { it.isAttached }?.boundsInRoot()?.let { Anchor(it.left, it.top, it.right, it.bottom) } ?: Anchor(0f, 0f, 0f, 0f) }
    val all = remember(options, selected) { if (selected == null || selected in options) options else options + selected }
    Menu(at, all, selected, label, picker.hover, { option, place -> picker.places[option] = place }, onPick = {
      haptic(HapticFeedbackType.SegmentTick)
      if (it != selected) select(it)
    }, onDismiss = { picker.open = false })
  }
  return picker
}

/** Ties the menu to a word. Holding the word opens it as well; then the finger slides to an option and lets go. */
@Composable
internal fun <T> Picker<T>.anchor(enabled: Boolean): Modifier {
  val haptic = rememberHaptic()
  return Modifier.onGloballyPositioned { word = it }.pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      try {
        withTimeout(260) { waitForUpOrCancellation() }
        return@awaitEachGesture
      } catch (_: PointerEventTimeoutCancellationException) {
        show()
        haptic(HapticFeedbackType.LongPress)
      }
      while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
        val at = word?.takeIf { it.isAttached }?.localToRoot(change.position) ?: Offset.Zero
        val next = optionAt(at.x, at.y)
        if (next != hover) {
          hover = next
          if (next != null) haptic(HapticFeedbackType.SegmentTick)
        }
        change.consume()
        if (!change.pressed) {
          released?.invoke(hover)
          break
        }
      }
    }
  }
}

/** One option. [chosen] is null in a menu of actions, which has no check. */
@Composable
internal fun MenuItem(text: String, chosen: Boolean?, hovered: Boolean, onPlaced: (Anchor) -> Unit, onClick: () -> Unit) {
  val paint = LocalPaint.current
  val interaction = rememberInteraction()
  val shape = petal(17.dp, 5.dp)
  Row(
    Modifier.fillMaxWidth().onGloballyPositioned { val at = it.boundsInRoot(); onPlaced(Anchor(at.left, at.top, at.right, at.bottom)) }
      .wash(interaction, shape).then(if (hovered) Modifier.background(paint.tint, shape) else Modifier)
      .clickable(interaction, indication = null, role = if (chosen == null) Role.Button else Role.RadioButton, onClick = onClick)
      .semantics { if (chosen != null) selected = chosen }
      .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (chosen != null) Icon(Icons.Check, null, Modifier.padding(end = 10.dp).size(18.dp).alpha(if (chosen) 1f else 0f), tint = paint.mode.text)
    Text(text, style = if (chosen == true) Type.row.copy(fontWeight = FontWeight.ExtraBold) else Type.row, color = if (chosen == true) paint.mode.text else paint.ink)
  }
}

/** A word on the tint of the profile. */
@Composable
internal fun PetalWord(text: String, modifier: Modifier, style: TextStyle, height: Dp, side: Dp, shape: Shape, busy: Boolean = false, done: Boolean = false) {
  val paint = LocalPaint.current
  val locked = LocalLocked.current
  Row(
    modifier.clip(shape).background(if (locked) paint.soft else paint.tint).heightIn(min = height).padding(horizontal = side, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (busy) Spinner(size = 16.dp) else if (done) DrawnCheck(size = 16.dp)
    Box { Text(text, style = style.copy(fontWeight = FontWeight.Bold), color = if (locked) paint.ink2 else paint.mode.text) }
  }
}
