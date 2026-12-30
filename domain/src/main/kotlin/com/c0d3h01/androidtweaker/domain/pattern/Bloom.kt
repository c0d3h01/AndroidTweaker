package com.c0d3h01.androidtweaker.domain.pattern

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The app's one pattern. Each seed turns by the same [angle] (degrees) and steps out by the square
 * root of its number, as in a sunflower. A small change of the angle makes a whole new pattern.
 * [length] stretches the seeds into petals, [size] is their width and [twist] turns them (radians).
 */
data class BloomShape(val angle: Float, val length: Float, val size: Float, val twist: Float) {
  /** The pattern on the way from this one ([share] 0) to [other] ([share] 1). */
  fun toward(other: BloomShape, share: Float) = BloomShape(
    angle + (other.angle - angle) * share, length + (other.length - length) * share,
    size + (other.size - size) * share, twist + (other.twist - twist) * share,
  )
}

val Profile.bloom: BloomShape
  get() = when (this) {
    // The golden angle: the tightest, calmest packing.
    Profile.BATTERY -> BloomShape(137.508f, 0f, 0.74f, 0f)
    // The same angle, and the seeds open into petals.
    Profile.BALANCED -> BloomShape(137.508f, 0.75f, 0.6f, 0f)
    // A little under: eight sweeping arms.
    Profile.PERFORMANCE -> BloomShape(135.9f, 1.5f, 0.46f, 1f)
    // A little over: five long arms, like a galaxy.
    Profile.GAMING -> BloomShape(142f, 2f, 0.42f, 0.9f)
  }

/** What makes one phone's pattern its own. The same seed number always gives the same trait. */
data class BloomTrait(
  val direction: Int,
  val rotation: Float,
  /** Seeds in the heart: a Fibonacci number, as in real flowers. */
  val heart: Int,
  val fatness: Float,
  val wobble: Float,
  val wobbleRate: Int,
  val length: Float,
) {
  companion object {
    const val DEFAULT_SEED = 2026
    private val HEARTS = intArrayOf(5, 8, 13, 21)

    fun of(seed: Int): BloomTrait {
      val random = Mulberry32(seed * 7919)
      return BloomTrait(
        direction = if (random.next() < 0.5) -1 else 1,
        rotation = (random.next() * PI * 2).toFloat(),
        heart = HEARTS[(random.next() * 4).toInt()],
        fatness = (0.9 + random.next() * 0.2).toFloat(),
        wobble = (random.next() * 0.2).toFloat(),
        wobbleRate = 2 + (random.next() * 5).toInt(),
        length = (random.next() * 0.45).toFloat(),
      )
    }
  }
}

/** A tiny random generator that gives the same numbers on every phone and in the design prototype. */
internal class Mulberry32(private var state: Int) {
  fun next(): Double {
    state += 0x6D2B79F5
    var t = (state xor (state ushr 15)) * (1 or state)
    t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
    return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
  }
}

/** Everything that decides how a bloom looks at one moment. */
data class BloomFrame(
  val shape: BloomShape,
  val trait: BloomTrait,
  /** 0 to 100: the share of the seeds that is lit. */
  val lit: Float,
  val count: Int = 100,
  /** Seeds past this share of 100 stay small. */
  val limit: Float = 100f,
  /** Seconds, for a slow wave through the seeds; [breath] is how strong it is, from 0 to 1. */
  val time: Float = 0f,
  val breath: Float = 0f,
  /** 0 to 1: how far a new seed has pushed the others out from the center. */
  val growth: Float = 0f,
  val turn: Float = 0f,
  /** A finger, measured from the center in the unit of the side. Seeds near it lean away; [touch] is how strongly. */
  val touchX: Float = 0f,
  val touchY: Float = 0f,
  val touch: Float = 0f,
)

enum class SeedPart { HEART, PETAL, OFF }

/** Seed [index] around the center: [halfLength] along [angle] and [halfWidth] across it. [opening] goes from 0, a dot, to 1, a petal. */
fun interface SeedSink {
  fun seed(index: Int, x: Float, y: Float, angle: Float, halfLength: Float, halfWidth: Float, opening: Float, part: SeedPart)
}

/** Places every seed in a square of [side], from the outermost to the first, so that the heart is on top. */
fun BloomFrame.layOut(side: Float, sink: SeedSink) {
  val radius = side / 2 * FIT
  val cell = radius / sqrt(count.toFloat())
  val turnBy = shape.angle * (PI.toFloat() / 180f)
  val heart = min(trait.heart.toFloat(), lit * 0.3f) * count / 100f
  for (i in count - 1 downTo 0) {
    val on = (lit * count / 100f - i).coerceIn(0f, 1f)
    val at = i + growth
    val r = cell * sqrt(at + 0.5f)
    val angle = trait.direction * (-i * turnBy + turn) + trait.rotation
    var x = r * cos(angle)
    var y = r * sin(angle)
    var size = cell * shape.size * trait.fatness * (0.74f + 0.4f * sqrt(at / count)) * (1 + trait.wobble * sin(i * trait.wobbleRate * 0.618f))
    if (i == 0 && growth > 0f) size *= growth
    size *= 0.4f + 0.6f * on
    if (limit < 100f && i >= limit * count / 100f) size *= 0.55f
    if (breath > 0f) size *= 1 + 0.06f * breath * sin(time * 1.4f - r / radius * 4.5f)
    if (touch > 0.01f) {
      val dx = x - touchX
      val dy = y - touchY
      val distance = hypot(dx, dy).coerceAtLeast(0.01f)
      val push = touch * exp(-distance * distance / (side * side * 0.028f))
      x += dx / distance * push * side * 0.045f
      y += dy / distance * push * side * 0.045f
      size *= 1 + 0.35f * push
    }
    val stretch = (if (shape.length > 0f) shape.length + trait.length else trait.length * 0.25f) * on
    sink.seed(
      i, x, y, angle + trait.direction * shape.twist, size * (1 + stretch), size * (1 - 0.06f * min(2f, stretch)), min(1f, stretch),
      if (on <= 0.02f) SeedPart.OFF else if (i < heart) SeedPart.HEART else SeedPart.PETAL,
    )
  }
}

/** The share of the square that the seeds fill; the rest leaves room for their tips. */
const val FIT = 0.9f
