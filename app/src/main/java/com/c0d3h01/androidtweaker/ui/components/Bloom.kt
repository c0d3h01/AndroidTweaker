package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.FIT
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.pattern.layOut
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.LocalTrait
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/** A small, still pattern. Gray without a [color]. Screen readers skip it. */
@Composable
fun Bloom(shape: BloomShape, color: Color?, modifier: Modifier = Modifier, count: Int = 55, lit: Float = 100f, trait: BloomTrait = LocalTrait.current) {
  val paint = LocalPaint.current
  val petals by animateColorAsState(color ?: paint.resting, Motion.fade(500), label = "bloomPetals")
  val heart by animateColorAsState(if (color != null) paint.heart else paint.resting, Motion.fade(500), label = "bloomHeart")
  val path = remember { Path() }
  Canvas(modifier.aspectRatio(1f).clearAndSetSemantics {}) {
    drawBloom(BloomFrame(shape, trait, lit, count), path, paint.off) { _, part -> if (part == SeedPart.HEART) heart else petals }
  }
}

/** The same trait on every phone, so that a page keeps the pattern that people know it by. */
private val glyphTrait = BloomTrait.of(3)

/** The pattern of one page, in the color of the profile that runs while the page changes something. */
@Composable
fun Glyph(shape: BloomShape, on: Boolean, size: Dp, modifier: Modifier = Modifier) =
  Bloom(shape, LocalPaint.current.mode.fill.takeIf { on }, modifier.size(size), 34, trait = glyphTrait)

/** How long the seeds move after the flower opens or is touched. Without an end they would drain the battery they show. */
private const val AWAKE_SECONDS = 14f
private const val FRAME_SECONDS = 0.03f

/** The time in the flower: a slow breath, and the seeds that charging pushes out of the center. */
private class Life {
  var time by mutableFloatStateOf(0f)
  var breath by mutableFloatStateOf(0f)
  var growth by mutableFloatStateOf(0f)
  var turn by mutableFloatStateOf(0f)
}

/**
 * The battery as a flower: 100 seeds, one for each percent. The [profile] decides the pattern, and a
 * swipe to the side goes to the next one, which [onSelect] gets. Seeds lean away from a finger, and
 * new ones come out of the center while [charging]. With [onLimit] the marker of the charge limit
 * can be pulled in and out; 0 is no limit. [colors] paints seeds by their number instead.
 * The caller says all of it in words too, so screen readers skip it.
 */
@Composable
fun BatteryFlower(
  level: Int?, profile: Profile?, modifier: Modifier = Modifier, charging: Boolean = false, chargeLimit: Int = 0,
  onSelect: ((Profile) -> Unit)? = null, onLimit: ((Int) -> Unit)? = null, colors: ((Int) -> Color)? = null,
) {
  val seeds = LocalPaint.current
  val trait = LocalTrait.current
  val still = LocalReduceMotion.current
  val haptic = rememberHaptic()
  val scope = rememberCoroutineScope()
  val select by rememberUpdatedState(onSelect)
  val settle: FiniteAnimationSpec<Float> = motionOrSnap(spring(dampingRatio = 1f, stiffness = 40f, visibilityThreshold = 0.001f))

  val target by rememberUpdatedState((profile ?: Profile.BALANCED).ordinal.toFloat())
  // Between two profiles the pattern is between them too, so a finger or a spring can stop anywhere.
  val place = remember { Animatable(target) }
  LaunchedEffect(target) { place.animateTo(target, settle) }
  var opened by remember { mutableStateOf(still) }
  LaunchedEffect(Unit) { opened = true }
  val lit by animateFloatAsState(if (opened) (level ?: 0).toFloat() else 0f, settle, label = "flowerLit")
  val open by animateFloatAsState(if (opened) 1f else 0.5f, settle, label = "flowerOpen")
  val color by animateFloatAsState(if (profile == null) 0f else 1f, motionOrSnap(Motion.fade(500)), label = "flowerColor")

  val life = remember { Life() }
  var touches by remember { mutableIntStateOf(0) }
  var touching by remember { mutableStateOf(false) }
  var finger by remember { mutableStateOf(Offset.Zero) }
  val touch by animateFloatAsState(if (touching) 1f else 0f, motionOrSnap(spring(dampingRatio = if (touching) 0.8f else 0.6f, stiffness = if (touching) 200f else 60f)), label = "flowerTouch")
  LaunchedEffect(charging, touches, still) {
    if (still) return@LaunchedEffect
    var last = 0L
    var left = AWAKE_SECONDS
    while (charging || left > 0f || life.breath > 0f || life.growth > 0f) {
      withInfiniteAnimationFrameNanos { now ->
        if (last == 0L) last = now
        val step = ((now - last) / 1e9f).coerceAtMost(0.05f)
        if (step >= FRAME_SECONDS) {
          last = now
          left -= step
          life.time += step
          life.breath = (life.breath + (if (charging || left > 0f) step else -step) * 0.6f).coerceIn(0f, 1f)
          if (charging || life.growth > 0f) {
            val grown = life.growth + step * 0.9f
            if (grown >= 1f) life.turn = (life.turn + shapeAt(place.value).angle * (PI.toFloat() / 180f)) % (2 * PI.toFloat())
            life.growth = if (grown < 1f) grown else if (charging) grown - 1f else 0f
          }
        }
      }
    }
  }

  var pulled by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(chargeLimit) { pulled = null }
  val wanted = pulled ?: if (chargeLimit == 0) 100f else chargeLimit.toFloat()
  val ringed = onLimit != null || (charging && chargeLimit in 1..99)
  val limit by animateFloatAsState(wanted, if (pulled == null) settle else snap(), label = "flowerLimit")
  val limited by rememberUpdatedState(onLimit)
  val path = remember { Path() }
  BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
    val side = maxWidth
    val sidePx = with(LocalDensity.current) { side.toPx() }
    Canvas(
      Modifier.matchParentSize()
        .pointerInput(Unit) {
          awaitEachGesture {
            finger = awaitFirstDown(requireUnconsumed = false).position
            touching = true
            touches++
            do {
              val change = awaitPointerEvent().changes.first()
              finger = change.position
            } while (change.pressed)
            touching = false
          }
        }
        .then(if (onSelect == null) Modifier else Modifier.draggable(
          rememberDraggableState { delta ->
            val before = place.value.roundToInt()
            val next = (place.value - delta / sidePx * 1.4f).coerceIn(0f, Profile.entries.lastIndex.toFloat())
            if (next.roundToInt() != before) haptic(HapticFeedbackType.SegmentTick)
            scope.launch { place.snapTo(next) }
          },
          Orientation.Horizontal,
          onDragStopped = {
            // A third of the way is enough. The phone may refuse the profile, so the flower returns to the one that runs.
            val moved = place.value - target
            val steps = (abs(moved) + 0.17f).roundToInt()
            val chosen = Profile.entries[target.roundToInt() + if (moved < 0f) -steps else steps]
            if (steps > 0) select?.invoke(chosen)
            scope.launch { place.animateTo(target, settle) }
          },
        )),
    ) {
      val shape = shapeAt(place.value).let { it.copy(size = it.size * open) }
      val at = place.value.toInt().coerceIn(0, Profile.entries.lastIndex - 1)
      val fill = lerp(seeds.of(Profile.entries[at]).fill, seeds.of(Profile.entries[at + 1]).fill, place.value - at)
      val petals = lerp(seeds.resting, fill, color)
      val heart = lerp(seeds.resting, seeds.heart, color)
      drawBloom(
        BloomFrame(
          shape, trait, lit, limit = if (ringed) limit else 100f, time = life.time, breath = life.breath, growth = life.growth, turn = life.turn,
          touchX = finger.x - size.width / 2, touchY = finger.y - size.height / 2, touch = touch,
        ),
        path, seeds.off,
      ) { index, part -> colors?.invoke(index) ?: if (part == SeedPart.HEART) heart else petals }
      if (ringed) {
        val ring = size.minDimension / 2 * FIT * sqrt(limit / 100f) + 3.dp.toPx()
        val dots = (2 * PI * ring / 7.dp.toPx()).toInt()
        repeat(dots) { i ->
          val angle = i * 2 * PI.toFloat() / dots
          drawCircle(seeds.ink, 1.3.dp.toPx(), center + Offset(ring * cos(angle), ring * sin(angle)))
        }
      }
    }
    if (ringed) {
      val held by animateFloatAsState(if (pulled != null) 1.18f else 1f, motionOrSnap(Motion.pop()), label = "marker")
      Box(
        Modifier.offset { (side / 2 * FIT * sqrt(limit / 100f) + 3.dp).roundToPx().let { IntOffset((it * cos(MARKER)).roundToInt(), (it * sin(MARKER)).roundToInt()) } }
          .graphicsLayer { scaleX = held; scaleY = held }.size(54.dp).clip(petal(27.dp, 8.dp)).background(seeds.ink)
          .then(if (onLimit == null) Modifier else Modifier.pointerInput(sidePx) {
            var start = 0f
            detectDragGestures(
              onDragStart = { start = limit; pulled = limit },
              onDragEnd = { pulled?.let { limited?.invoke(if (it.roundToInt() >= 100) 0 else it.roundToInt()) } },
              onDragCancel = { pulled = null },
            ) { change, by ->
              change.consume()
              // Out from the center along the line of the marker. The area says the percent, so its root is the distance.
              val radius = sidePx / 2 * FIT
              start = ((sqrt(start / 100f) * radius + by.x * cos(MARKER) + by.y * sin(MARKER)) / radius).coerceIn(0.68f, 1f).let { it * it * 100 }
              val next = ((start / 5).roundToInt() * 5f).coerceIn(50f, 100f)
              if (next != pulled) haptic(HapticFeedbackType.SegmentTick)
              pulled = next
            }
          }),
        contentAlignment = Alignment.Center,
      ) { Text("${wanted.roundToInt()}", style = Type.strong.copy(fontWeight = FontWeight.ExtraBold), color = seeds.page) }
    }
  }
}

/** The direction from the center to the marker of the limit, in radians. */
private const val MARKER = -0.85f

private fun shapeAt(place: Float) = place.toInt().coerceIn(0, Profile.entries.lastIndex - 1).let { at ->
  Profile.entries[at].bloom.toward(Profile.entries[at + 1].bloom, place - at)
}

/** Draws [frame] with one path per seed: small convex shapes are what the GPU draws fastest. */
internal fun DrawScope.drawBloom(frame: BloomFrame, path: Path, off: Color, paint: (index: Int, part: SeedPart) -> Color) {
  translate(size.width / 2, size.height / 2) {
    frame.layOut(size.minDimension) { index, x, y, angle, halfLength, halfWidth, opening, part ->
      val color = if (part == SeedPart.OFF) off else paint(index, part)
      if (opening < 0.01f) drawCircle(color, max(halfLength, halfWidth), Offset(x, y)) else {
        path.petal(x, y, angle, halfLength, halfWidth, opening)
        drawPath(path, color)
      }
    }
  }
}

/** A dot when [opening] is 0, and a petal with a pointed base as it grows. */
private fun Path.petal(x: Float, y: Float, angle: Float, length: Float, width: Float, opening: Float) {
  val c = cos(angle)
  val s = sin(angle)
  fun mix(from: Float, to: Float) = from + (to - from) * opening
  fun curve(ax: Float, ay: Float, bx: Float, by: Float, tx: Float, ty: Float) =
    cubicTo(x + ax * c - ay * s, y + ax * s + ay * c, x + bx * c - by * s, y + bx * s + by * c, x + tx * c - ty * s, y + tx * s + ty * c)
  val middle = 0.2f * length * opening
  val shoulder = length * mix(-0.552f, -0.28f)
  val baseX = length * mix(-1f, -0.52f)
  val baseY = width * mix(0.552f, 0.26f)
  val tip = middle + 0.552f * (length - middle)
  rewind()
  moveTo(x - length * c, y - length * s)
  curve(baseX, -baseY, shoulder, -width, middle, -width)
  curve(tip, -width, length, -0.552f * width, length, 0f)
  curve(length, 0.552f * width, tip, width, middle, width)
  curve(shoulder, width, baseX, baseY, -length, 0f)
  close()
}
