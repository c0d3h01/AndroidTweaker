package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.FIT
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.pattern.layOut
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.LocalSeeds
import com.c0d3h01.androidtweaker.ui.theme.Motion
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

private val trait = BloomTrait.of(BloomTrait.DEFAULT_SEED)

/** The small, still pattern of a [profile]. Gray unless it is [active]. Screen readers skip it. */
@Composable
fun Bloom(profile: Profile, active: Boolean, modifier: Modifier = Modifier, count: Int = 55) {
  val seeds = LocalSeeds.current
  val petals by animateColorAsState(if (active) seeds.of(profile).fill else seeds.resting, Motion.effectsSlow(), label = "bloomPetals")
  val heart by animateColorAsState(if (active) seeds.heart else seeds.resting, Motion.effectsSlow(), label = "bloomHeart")
  val path = remember { Path() }
  Canvas(modifier.aspectRatio(1f).clearAndSetSemantics {}) {
    drawBloom(BloomFrame(profile.bloom, trait, 100f, count), path, petals, heart, seeds.off)
  }
}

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
 * new ones come out of the center while [charging]. The caller says all of it in words too, so
 * screen readers skip it.
 */
@Composable
fun BatteryFlower(level: Int?, profile: Profile?, charging: Boolean, chargeLimit: Int, onSelect: (Profile) -> Unit, modifier: Modifier = Modifier) {
  val seeds = LocalSeeds.current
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
  val color by animateFloatAsState(if (profile == null) 0f else 1f, motionOrSnap(Motion.effectsSlow()), label = "flowerColor")

  val life = remember { Life() }
  var touches by remember { mutableIntStateOf(0) }
  var touching by remember { mutableStateOf(false) }
  var finger by remember { mutableStateOf(Offset.Zero) }
  val touch by animateFloatAsState(if (touching) 1f else 0f, motionOrSnap(spring(dampingRatio = 1f, stiffness = 220f)), label = "flowerTouch")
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

  val limit = if (charging && chargeLimit in 1..99) chargeLimit else 0
  val limitDot = MaterialTheme.colorScheme.onSurface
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
        .draggable(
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
            if (steps > 0) select(chosen)
            scope.launch { place.animateTo(target, settle) }
          },
        ),
    ) {
      val shape = shapeAt(place.value).let { it.copy(size = it.size * open) }
      val at = place.value.toInt().coerceIn(0, Profile.entries.lastIndex - 1)
      val fill = lerp(seeds.of(Profile.entries[at]).fill, seeds.of(Profile.entries[at + 1]).fill, place.value - at)
      drawBloom(
        BloomFrame(
          shape, trait, lit, limit = if (limit == 0) 100f else limit.toFloat(), time = life.time, breath = life.breath, growth = life.growth, turn = life.turn,
          touchX = finger.x - size.width / 2, touchY = finger.y - size.height / 2, touch = touch,
        ),
        path, lerp(seeds.resting, fill, color), lerp(seeds.resting, seeds.heart, color), seeds.off,
      )
      if (limit > 0) {
        val ring = size.minDimension / 2 * FIT * sqrt(limit / 100f) + 3.dp.toPx()
        val dots = (2 * PI * ring / 8.dp.toPx()).toInt()
        repeat(dots) { i ->
          val angle = i * 2 * PI.toFloat() / dots
          drawCircle(limitDot, 1.3.dp.toPx(), center + Offset(ring * cos(angle), ring * sin(angle)))
        }
      }
    }
    if (limit > 0) {
      val ring = side / 2 * FIT * sqrt(limit / 100f) + 3.dp
      Box(
        Modifier.offset(ring * cos(-0.85f), ring * sin(-0.85f)).size(50.dp).clip(petal(25.dp, 7.dp)).background(MaterialTheme.colorScheme.onSurface),
        contentAlignment = Alignment.Center,
      ) { Text("$limit", style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.surface) }
    }
  }
}

private fun shapeAt(place: Float) = place.toInt().coerceIn(0, Profile.entries.lastIndex - 1).let { at ->
  Profile.entries[at].bloom.toward(Profile.entries[at + 1].bloom, place - at)
}

/** Draws [frame] with one path per seed: small convex shapes are what the GPU draws fastest. */
private fun DrawScope.drawBloom(frame: BloomFrame, path: Path, petals: Color, heart: Color, off: Color) {
  translate(size.width / 2, size.height / 2) {
    frame.layOut(size.minDimension) { x, y, angle, halfLength, halfWidth, opening, part ->
      val color = when (part) {
        SeedPart.HEART -> heart
        SeedPart.PETAL -> petals
        SeedPart.OFF -> off
      }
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
