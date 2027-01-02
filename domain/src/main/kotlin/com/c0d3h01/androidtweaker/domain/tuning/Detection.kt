package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

// Measuring, the model and its learning are in Rust, in `measure/src/detect.rs`.

enum class AppKind { GAME, VIDEO, EVERYDAY }

/** Average work in percent of what the phone can do, and frames per second. What the phone hides is null. */
@Serializable
data class AppWork(val gpu: Float? = null, val cpu: Float? = null, val fps: Float? = null, val swing: Float? = null)

/** What was found out about an app while it was on screen. */
@Serializable
data class FoundApp(
  val kind: AppKind,
  /** It makes the phone work hard, also if it is no game. */
  val hard: Boolean,
  /** The app itself told Android its kind. Otherwise the model guessed it. */
  val declared: Boolean,
  val work: AppWork,
)

/** What the learned apps of one kind had in common for one value. */
@Serializable
data class WorkStat(val count: Float, val mean: Float, val squares: Float)

/** A measurement that goes on. It may be spread over several visits to the app. */
@Serializable
data class Measurement(val samples: List<AppWork> = emptyList(), val minutes: List<AppWork> = emptyList())

private const val KEEP_MS = 30 * 24 * 3_600_000L

@Serializable
data class DetectedApp(val found: FoundApp, val at: Long)

/** What detection keeps on the phone: the apps it measured and what the model learned from them. */
@Serializable
data class Detection(
  val apps: Map<String, DetectedApp> = emptyMap(),
  val model: Map<AppKind, List<WorkStat>> = emptyMap(),
) {
  /** Null for an app to measure. What was found long ago counts no more, because apps change. */
  fun of(packageName: String, now: Long): FoundApp? = apps[packageName]?.takeIf { it.isFresh(now) }?.found

  /** All apps that [of] knows. */
  fun found(now: Long): Map<String, FoundApp> = apps.filterValues { it.isFresh(now) }.mapValues { it.value.found }

  fun with(packageName: String, step: DetectionStep, now: Long): Detection {
    val found = step.found ?: return this
    return Detection(apps.filterValues { it.isFresh(now) } + (packageName to DetectedApp(found, now)), step.model)
  }

  /** Adds a [sample] of an app that told Android that it is of the [declared] kind, or told nothing. */
  fun measure(progress: Measurement, declared: AppKind?, sample: LiveSample): DetectionStep =
    Detect(model, progress, declared, sample).asked("detect")

  private fun DetectedApp.isFresh(now: Long) = now - at in 0..KEEP_MS
}

@Serializable
private data class Detect(
  val model: Map<AppKind, List<WorkStat>>, val progress: Measurement, val declared: AppKind?, val sample: LiveSample,
)

@Serializable
data class DetectionStep(
  val progress: Measurement,
  val model: Map<AppKind, List<WorkStat>>,
  /** There when the measurement is complete. */
  val found: FoundApp?,
)
