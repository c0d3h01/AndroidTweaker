package com.c0d3h01.androidtweaker.core.monitor

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Writes down the battery level four times an hour, so the last 24 hours fill in without the background monitor. */
class BatterySampleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  @EntryPoint
  @InstallIn(SingletonComponent::class)
  interface Deps {
    fun reader(): BatteryReader
    fun history(): BatteryHistoryRepository
    fun batterySettings(): BatterySettingsStore
  }

  override suspend fun doWork(): Result {
    val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
    // The monitor writes more, and more often.
    if (deps.batterySettings().current().monitorEnabled) return Result.success()
    // Nobody watched the screen in between, and only a gap with the screen on is left out of the drain.
    deps.reader().read().toSample()?.let { deps.history().addSample(it.copy(screenOn = true)) }
    return Result.success()
  }

  companion object {
    private const val NAME = "battery-sample"

    fun schedule(context: Context) {
      val request = PeriodicWorkRequestBuilder<BatterySampleWorker>(15, TimeUnit.MINUTES).build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
  }
}
