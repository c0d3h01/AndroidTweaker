package com.c0d3h01.androidtweaker.core.automation

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.DetectionStore
import com.c0d3h01.androidtweaker.core.live.LiveSource
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.tuning.AppKind
import com.c0d3h01.androidtweaker.domain.tuning.FoundApp
import com.c0d3h01.androidtweaker.domain.tuning.Measurement
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Measures the app on screen for Smart switching, until it is known what the app needs.
 * Nothing is measured for a known app, so this costs next to nothing after the first days.
 */
@Singleton
class AppMeter internal constructor(
  private val context: Context,
  private val store: DetectionStore,
  private val scope: CoroutineScope,
  private val samples: () -> Flow<LiveSample>,
) {
  @Inject constructor(
    @ApplicationContext context: Context, store: DetectionStore, live: LiveSource, @ApplicationScope scope: CoroutineScope,
  ) : this(context, store, scope, { live.samples(SAMPLE_MS) })

  private val progress = ConcurrentHashMap<String, Measurement>()
  private var job: Job? = null
  private var measured: String? = null

  /** Null for an app that isn't known yet. */
  suspend fun found(packageName: String): FoundApp? = store.current().of(packageName, System.currentTimeMillis())

  /** Measures this app from now on and no other one. Null stops. */
  fun follow(packageName: String?) {
    val wanted = packageName?.takeIf { it != context.packageName }
    if (wanted == measured && (wanted == null || job?.isActive == true)) return
    job?.cancel()
    measured = wanted
    job = wanted?.let { app -> scope.launch { measure(app) } }
  }

  private suspend fun measure(app: String) = try {
    val declared = declaredKind(app)
    // An app that starts is always busy.
    samples().drop(1).firstOrNull { sample ->
      val step = store.current().measure(progress[app] ?: Measurement(), declared, sample)
      if (step.found == null) progress[app] = step.progress
      else {
        progress -= app
        store.update { it.with(app, step, System.currentTimeMillis()) }
      }
      step.found != null
    }
  } catch (cancelled: CancellationException) {
    throw cancelled
  } catch (failure: Exception) {
    Log.w("AppMeter", "Unable to measure an app", failure)
  }

  /** What the app told Android about itself. Many apps tell nothing. */
  private fun declaredKind(app: String): AppKind? {
    val info = runCatching { context.packageManager.getApplicationInfo(app, 0) }.getOrNull() ?: return null
    @Suppress("DEPRECATION")
    if (info.flags and ApplicationInfo.FLAG_IS_GAME != 0) return AppKind.GAME
    return when (info.category) {
      ApplicationInfo.CATEGORY_UNDEFINED -> null
      ApplicationInfo.CATEGORY_GAME -> AppKind.GAME
      ApplicationInfo.CATEGORY_VIDEO -> AppKind.VIDEO
      else -> AppKind.EVERYDAY
    }
  }

  private companion object {
    /** `measure/src/detect.rs` counts twelve of these as a minute. */
    const val SAMPLE_MS = 5_000L
  }
}
