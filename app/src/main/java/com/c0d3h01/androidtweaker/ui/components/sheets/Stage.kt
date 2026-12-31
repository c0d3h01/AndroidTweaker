package com.c0d3h01.androidtweaker.ui.components.sheets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.DrawnCheck
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A short message. With an [action] it stays longer. */
class Message(val text: String, val good: Boolean, val action: String? = null, val onAction: () -> Unit = {})

/** Holds what stands above the pages: sheets, menus, questions and messages. */
class StageState {
  internal class Layer(val content: @Composable () -> Unit)

  internal val layers = mutableStateListOf<Layer>()
  internal var message by mutableStateOf<Message?>(null)

  fun say(message: Message) {
    this.message = message
  }
}

val LocalStage = staticCompositionLocalOf { StageState() }

@Composable
internal fun Stage(content: @Composable () -> Unit) {
  val stage = remember { StageState() }
  CompositionLocalProvider(LocalStage provides stage) {
    Box(Modifier.fillMaxSize()) {
      // A screen reader must not wander behind a sheet.
      Box(if (stage.layers.isEmpty()) Modifier else Modifier.clearAndSetSemantics {}) { content() }
      stage.layers.forEach { layer -> key(layer) { layer.content() } }
      Toast(stage)
    }
  }
}

/** Shows [content] above every page for as long as the caller is on the screen. */
@Composable
internal fun OnStage(content: @Composable () -> Unit) {
  val stage = LocalStage.current
  val latest by rememberUpdatedState(content)
  DisposableEffect(stage) {
    val layer = StageState.Layer { latest() }
    stage.layers += layer
    onDispose { stage.layers -= layer }
  }
}

/** Darkens the page and closes on a tap. */
@Composable
internal fun Scrim(strength: () -> Float, onTap: () -> Unit) {
  val paint = LocalPaint.current
  val color = if (paint.dark) Color.Black.copy(alpha = 0.6f) else paint.ink.copy(alpha = 0.35f)
  Box(
    Modifier.fillMaxSize().graphicsLayer { alpha = strength().coerceIn(0f, 1f) }.background(color)
      .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap).clearAndSetSemantics {},
  )
}

@Composable
private fun Toast(stage: StageState) {
  val message = stage.message ?: return
  val paint = LocalPaint.current
  val scope = rememberCoroutineScope()
  var up by remember(message) { mutableStateOf(false) }
  var pulled by remember(message) { mutableFloatStateOf(0f) }
  LaunchedEffect(message) {
    up = true
    delay(if (message.action == null) 2_600 else 6_000)
    up = false
    delay(400)
    if (stage.message === message) stage.message = null
  }
  val shown by animateFloatAsState(if (up) 1f else 0f, motionOrSnap(if (up) Motion.pop() else Motion.fade()), label = "toast")
  Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.TopCenter) {
    Row(
      Modifier.widthIn(max = 480.dp)
        .graphicsLayer { translationY = pulled - (1 - shown) * (size.height + 80.dp.toPx()) }
        .clip(petal(24.dp, 7.dp)).background(paint.ink)
        .draggable(
          rememberDraggableState { pulled = (pulled + it).coerceAtMost(0f) }, Orientation.Vertical,
          onDragStopped = { if (pulled < -20f) up = false else pulled = 0f },
        )
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        .padding(start = 18.dp, end = if (message.action == null) 20.dp else 8.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 40.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val mark = paint.heart.takeIf { !paint.dark } ?: paint.page
      if (message.good) key(message) { DrawnCheck(color = mark, size = 20.dp) } else Icon(Icons.Warn, null, Modifier.size(20.dp), tint = mark)
      Text(message.text, Modifier.weight(1f, fill = false), style = Type.action, color = paint.page)
      if (message.action != null) {
        Text(
          message.action,
          Modifier.clip(petal(18.dp, 6.dp)).background(paint.page.copy(alpha = 0.16f)).clickable {
            scope.launch { up = false }
            message.onAction()
          }.padding(horizontal = 14.dp, vertical = 9.dp),
          style = Type.action, color = paint.page, textAlign = TextAlign.Center,
        )
      }
    }
  }
}
