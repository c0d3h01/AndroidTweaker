package com.c0d3h01.androidtweaker.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.ui.components.controls.OFF
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** What a tweak needs before Android lets the app change it. */
enum class Need(@param:StringRes val label: Int) {
  /** Shizuku or root. */
  SHELL(R.string.needs_access),
  ROOT(R.string.needs_root),
  ;

  /** This need while the phone doesn't give it, or null. */
  fun unmet(mode: AccessMode): Need? = takeUnless { if (this == ROOT) mode.isRoot else mode.hasShell }
}

/** Opens the sheet that connects the phone, from any screen. It says what the [Need] is, if there is one. */
val LocalShowAccess = staticCompositionLocalOf<(Need?) -> Unit> { {} }

/** Whether the controls here wait for access: they are then gray, and none of them looks on. */
val LocalLocked = compositionLocalOf { false }

/** How strong a control is drawn. One that waits for access is gray instead of faint, so that it can be read. */
@Composable
@ReadOnlyComposable
internal fun faded(enabled: Boolean): Float = if (enabled || LocalLocked.current) 1f else OFF

/** A quiet word in the bar of a page on which something waits for access. Nothing without a [need]. */
@Composable
fun NeedTag(need: Need?) {
  if (need == null) return
  val show = LocalShowAccess.current
  val paint = LocalPaint.current
  val label = stringResource(need.label)
  Row(
    Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).press(petal(18.dp, 6.dp), shrink = 0.94f) { show(need) }.padding(horizontal = 8.dp).semantics { contentDescription = label },
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
  ) {
    Icon(Icons.Lock, null, Modifier.size(14.dp), tint = paint.mode.text)
    // The title of the page needs the room when the text is large.
    if (LocalDensity.current.fontScale <= 1.3f) Text(label, style = Type.second.copy(fontSize = 13.5.sp, fontWeight = Type.action.fontWeight), color = paint.mode.text, maxLines = 1)
  }
}

/** Controls that wait for [need]. A tap anywhere on them says what is missing, and can connect it. */
@Composable
fun Locked(need: Need?, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier) {
  CompositionLocalProvider(LocalLocked provides (need != null)) { Column { content() } }
  if (need != null) {
    val show = LocalShowAccess.current
    val label = stringResource(need.label)
    Box(Modifier.matchParentSize().clickable(rememberInteraction(), indication = null, role = Role.Button) { show(need) }.semantics { contentDescription = label })
  }
}
