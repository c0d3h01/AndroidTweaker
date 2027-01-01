package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalLocked
import com.c0d3h01.androidtweaker.ui.components.faded
import com.c0d3h01.androidtweaker.ui.components.flower.seed
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** How visible a control stays that can't be used now. Its words must still be readable. */
internal const val OFF = 0.55f

enum class Weight { MAIN, QUIET, DANGER, SOLID_DANGER }

/** A wide petal. Under a finger its soft and tight corners change places. [busy] waits, and [turning] shows that what it can stop still runs. */
@Composable
fun PetalButton(
  text: String, modifier: Modifier = Modifier, weight: Weight = Weight.MAIN, enabled: Boolean = true, busy: Boolean = false, turning: Boolean = false,
  height: Dp = 46.dp, wide: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit,
) {
  val paint = LocalPaint.current
  val locked = LocalLocked.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  val down by interaction.collectIsPressedAsState()
  val soft = height / 2
  val corners by animateDpAsState(if (down) 8.dp else soft, Motion.fade(220), label = "petal")
  val color = if (locked) paint.soft else when (weight) {
    Weight.MAIN -> paint.mode.text
    Weight.QUIET -> paint.tint
    Weight.DANGER -> paint.bad.copy(alpha = 0.11f).compositeOver(paint.page)
    Weight.SOLID_DANGER -> paint.bad
  }
  val on = if (locked) paint.ink2 else when (weight) {
    Weight.MAIN, Weight.SOLID_DANGER -> paint.onInk
    Weight.QUIET -> paint.mode.text
    Weight.DANGER -> paint.bad
  }
  Row(
    modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier).pressScale(interaction).alpha(faded(enabled || busy))
      .clip(petal(corners, soft + 8.dp - corners)).background(color)
      .clickable(interaction, indication = null, enabled = enabled && !busy, role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      }
      .heightIn(min = height).padding(horizontal = if (wide) 16.dp else 14.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
  ) {
    if (busy || turning) Spinner(color = on) else if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = on)
    Text(text, style = if (height < 46.dp) Type.action else Type.button, color = on, textAlign = TextAlign.Center)
  }
}

/** An action of the bar, as an icon alone. */
@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
  Box(
    modifier.size(44.dp).alpha(if (enabled) 1f else OFF).press(petal(22.dp, 6.dp), enabled, shrink = 0.9f, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Icon(icon, label, Modifier.size(22.dp), tint = LocalPaint.current.ink) }
}

/** A word to press beside a heading. */
@Composable
fun WordButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
  val paint = LocalPaint.current
  Box(
    modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).press(petal(18.dp, 6.dp), enabled, shrink = 0.94f, onClick = onClick).padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, Modifier.alpha(if (enabled) 1f else OFF), style = Type.action, color = paint.mode.text, maxLines = 1) }
}

/** Something that needs the user, or a state worth knowing: a tinted petal with one thing to do at most. */
@Composable
fun Note(title: String, text: String?, modifier: Modifier = Modifier, icon: ImageVector = Icons.Warn, action: String? = null, onAction: () -> Unit = {}) {
  val paint = LocalPaint.current
  Row(
    modifier.fillMaxWidth().padding(bottom = 12.dp).clip(petal(20.dp, 6.dp)).background(paint.tint).padding(start = 12.dp, end = if (action == null) 12.dp else 4.dp).heightIn(min = 44.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(icon, null, Modifier.size(19.dp), tint = paint.mode.text)
    Text(
      buildAnnotatedString {
        withStyle(Type.action.toSpanStyle().copy(color = paint.ink)) { append(if (text == null || title.last() in ".!?") title else "$title.") }
        if (text != null) append(" $text")
      },
      Modifier.weight(1f).padding(vertical = 9.dp), style = Type.value.copy(fontSize = 13.5.sp, lineHeight = 18.2.sp), color = paint.ink2,
    )
    if (action != null) WordButton(action, onClick = onAction)
  }
}

/** A state in two words, behind a flower in its [color]. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
  val path = remember { Path() }
  val shown by animateColorAsState(color, Motion.fade(), label = "pill")
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Canvas(Modifier.size(12.dp)) { seed(path, center, size.minDimension / 2, 1f, 0f, shown) }
    Text(text, style = Type.value.copy(fontWeight = Type.row.fontWeight), color = LocalPaint.current.ink2)
  }
}
