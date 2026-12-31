package com.c0d3h01.androidtweaker.ui.components.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.onSheet
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlinx.coroutines.launch

class SheetScope internal constructor(private val hide: (() -> Unit) -> Unit) {
  /** Slides the sheet away, then calls [then]. */
  fun close(then: () -> Unit = {}) = hide(then)
}

/**
 * A sheet that rises from the bottom. A drag down, a tap beside it, the cross and Back close it.
 * [foot] stays in place below [content], which scrolls unless [scrolls] is false.
 */
@Composable
fun Sheet(
  title: String,
  onDismiss: () -> Unit,
  foot: (@Composable SheetScope.() -> Unit)? = null,
  scrolls: Boolean = true,
  content: @Composable SheetScope.(ColumnScope) -> Unit,
) = OnStage {
  val scope = rememberCoroutineScope()
  val dismiss by rememberUpdatedState(onDismiss)
  // 1 is below the screen, 0 is in place.
  val away = remember { Animatable(1f) }
  var height by remember { mutableFloatStateOf(1f) }
  val glide = motionOrSnap<Float>(Motion.settle(330f))
  LaunchedEffect(Unit) { away.animateTo(0f, glide) }
  val sheet = remember {
    SheetScope { then ->
      scope.launch {
        away.animateTo(1f, glide)
        dismiss()
        then()
      }
    }
  }
  fun drag(by: Float) = scope.launch { away.snapTo((away.value + by / height).coerceAtLeast(0f)) }
  fun release(speed: Float) {
    if (away.value + speed * 0.18f / height > 0.4f) sheet.close() else scope.launch { away.animateTo(0f, glide, initialVelocity = speed / height) }
  }
  val pull = remember {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y >= 0f || away.value <= 0f) return Offset.Zero
        drag(available.y)
        return available
      }

      override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0f || source != NestedScrollSource.Drag) return Offset.Zero
        drag(available.y)
        return available
      }

      override suspend fun onPreFling(available: Velocity): Velocity {
        if (away.value <= 0f) return Velocity.Zero
        release(available.y)
        return available
      }
    }
  }
  BackHandler { sheet.close() }
  Scrim({ 1 - away.value }) { sheet.close() }
  CompositionLocalProvider(LocalPaint provides LocalPaint.current.onSheet()) {
    val paint = LocalPaint.current
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp), contentAlignment = Alignment.BottomCenter) {
      Column(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxHeight)
          .onSizeChanged { height = it.height.toFloat() }
          .graphicsLayer { translationY = away.value * size.height }
          .clip(petal(48.dp, 12.dp).copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize))
          .background(paint.page)
          .semantics { paneTitle = title }
          .nestedScroll(pull)
          .draggable(rememberDraggableState { drag(it) }, Orientation.Vertical, onDragStopped = { release(it) }),
      ) {
        Canvas(Modifier.padding(start = 28.dp, top = 10.dp).size(48.dp, 8.dp)) {
          repeat(4) { drawCircle(paint.off, 4.dp.toPx(), Offset((6 + it * 12).dp.toPx(), size.height / 2)) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.sheetTitle)
          RoundButton(Icons.Close, stringResource(R.string.action_close)) { sheet.close() }
        }
        Column(
          Modifier.weight(1f, fill = false).then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 18.dp),
        ) { sheet.content(this) }
        if (foot != null) {
          Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) { sheet.foot() }
        }
        val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Spacer(Modifier.imePadding().height(if (foot == null) bar else maxOf(24.dp, bar + 8.dp)))
      }
    }
  }
}

/** The text that opens a sheet. */
@Composable
fun Lead(text: String, small: Boolean = false, color: Color = LocalPaint.current.ink2, bottom: Dp = 18.dp) {
  val size = if (small) 16.sp else Type.body.fontSize
  Text(text, Modifier.padding(bottom = bottom), style = Type.body.copy(fontSize = size, lineHeight = size * 1.45f), color = color)
}

/** A question or a notice that needs an answer. The first of the [buttons] is the main one. */
@Composable
fun Ask(title: String, text: String, onDismiss: () -> Unit, buttons: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) = OnStage {
  val scope = rememberCoroutineScope()
  val dismiss by rememberUpdatedState(onDismiss)
  val shown = remember { Animatable(0f) }
  val open = motionOrSnap<Float>(Motion.pop(380))
  val shut = motionOrSnap<Float>(Motion.fade(160))
  LaunchedEffect(Unit) { shown.animateTo(1f, open) }
  val close: (() -> Unit) -> Unit = { then ->
    scope.launch {
      shown.animateTo(0f, shut)
      dismiss()
      then()
    }
  }
  BackHandler { close {} }
  Scrim({ shown.value }) { close {} }
  val paint = LocalPaint.current
  Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Column(
      Modifier.widthIn(max = 324.dp)
        .graphicsLayer {
          alpha = shown.value.coerceIn(0f, 1f)
          scaleX = 0.86f + 0.14f * shown.value
          scaleY = scaleX
        }
        .shadow(if (paint.dark) 0.dp else 24.dp, petal(44.dp, 12.dp), ambientColor = paint.ink.copy(alpha = 0.4f), spotColor = paint.ink.copy(alpha = 0.4f))
        .clip(petal(44.dp, 12.dp)).background(paint.pop).semantics { paneTitle = title }
        .verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 22.dp),
    ) {
      Text(title, Modifier.semantics { heading() }, style = Type.figure.copy(lineHeight = Type.figure.fontSize * 1.2f))
      Text(text, Modifier.padding(top = 8.dp, bottom = 20.dp), style = Type.value.copy(lineHeight = Type.value.fontSize * 1.42f), color = paint.ink2)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons(close) }
    }
  }
}
