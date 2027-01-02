package com.c0d3h01.androidtweaker.core.di

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.room.Room
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryDao
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryDatabase
import com.c0d3h01.androidtweaker.core.data.store.LegacyPrefsMigration
import com.c0d3h01.androidtweaker.domain.battery.monitor.ReportMarkers
import com.c0d3h01.androidtweaker.core.data.store.jsonStore
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryCodec
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.engine.DeviceChanges
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Detection
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
  @Provides @IoDispatcher
  fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

  @Provides @Singleton @ApplicationScope
  fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private fun storeScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Provides @Singleton
  fun appSettings(@ApplicationContext context: Context): DataStore<AppSettings> = jsonStore(
    context, "app_settings", AppSettings.serializer(), AppSettings(), storeScope(),
    listOf(LegacyPrefsMigration(context, "settings", setOf("notify_activity")) { current, legacy ->
      current.copy(activityNotifications = legacy["notify_activity"] as? Boolean ?: true)
    }),
  )

  @Provides @Singleton
  fun tuning(@ApplicationContext context: Context): DataStore<TuningSettings> = jsonStore(
    context, "tuning", TuningSettings.serializer(), TuningSettings(), storeScope(),
    listOf(LegacyPrefsMigration(context, "feature_switches") { _, legacy -> TuningSettings.fromLegacy(legacy) }),
  )

  @Provides @Singleton
  fun profileSelection(@ApplicationContext context: Context): DataStore<ProfileSelection> = jsonStore(
    context, "profile_selection", ProfileSelection.serializer(), ProfileSelection(), storeScope(),
    listOf(LegacyPrefsMigration(context, "profile") { _, legacy ->
      ProfileSelection(
        code = Profile.fromCode((legacy["profile"] as? String)?.toIntOrNull())?.code ?: -1,
        access = AccessMode.fromName(legacy["profile_access"] as? String)?.name,
        reapplyOnBoot = legacy["reapply_on_boot"] as? Boolean ?: false,
      )
    }),
  )

  @Provides @Singleton
  fun profileOverrides(@ApplicationContext context: Context): DataStore<ProfileOverrides> = jsonStore(
    context, "profile_overrides", ProfileOverrides.serializer(), ProfileOverrides(), storeScope(),
    listOf(LegacyPrefsMigration(context, "tweak_groups") { _, legacy ->
      Profile.entries.fold(ProfileOverrides()) { acc, profile ->
        acc.with(profile, ProfileSettings.fromLegacy(legacy, profile))
      }
    }),
  )

  @Provides @Singleton
  fun batterySettings(@ApplicationContext context: Context): DataStore<BatterySettings> = jsonStore(
    context, "battery_settings", BatterySettings.serializer(), BatterySettings(), storeScope(),
    listOf(LegacyPrefsMigration(context, "battery", setOf("settings")) { _, legacy ->
      BatteryCodec.decodeSettings(legacy["settings"] as? String)
    }),
  )

  @Provides @Singleton
  fun reportMarkers(@ApplicationContext context: Context): DataStore<ReportMarkers> = jsonStore(
    context, "report_markers", ReportMarkers.serializer(), ReportMarkers(), storeScope(),
    listOf(LegacyPrefsMigration(context, "battery", setOf("overnight_day", "weekly_week")) { _, legacy ->
      ReportMarkers(
        overnightDay = (legacy["overnight_day"] as? Long)?.takeIf { it > 0 },
        weeklyWeek = legacy["weekly_week"] as? String,
      )
    }),
  )

  @Provides @Singleton
  fun autoProfiles(@ApplicationContext context: Context): DataStore<AutoProfileSettings> = jsonStore(
    context, "automation", AutoProfileSettings.serializer(), AutoProfileSettings(), storeScope(),
    listOf(object : DataMigration<AutoProfileSettings> {
      override suspend fun shouldMigrate(currentData: AutoProfileSettings) = currentData.hasLegacyApps
      override suspend fun migrate(currentData: AutoProfileSettings) = currentData.sanitized()
      override suspend fun cleanUp() = Unit
    }),
  )

  @Provides @Singleton
  fun detection(@ApplicationContext context: Context): DataStore<Detection> = jsonStore(
    context, "detection", Detection.serializer(), Detection(), storeScope(),
  )

  @Provides @Singleton
  fun sleeping(@ApplicationContext context: Context): DataStore<Sleeping> = jsonStore(
    context, "sleep", Sleeping.serializer(), Sleeping(), storeScope(),
  )

  @Provides @Singleton
  fun deviceChanges(@ApplicationContext context: Context): DataStore<DeviceChanges> = jsonStore(
    context, "device_changes", DeviceChanges.serializer(), DeviceChanges(), storeScope(),
  )

  @Provides @Singleton
  fun scriptSettings(@ApplicationContext context: Context): DataStore<ScriptSettings> = jsonStore(
    context, "scripts", ScriptSettings.serializer(), ScriptSettings(), storeScope(),
  )

  @Provides @Singleton
  fun liveSettings(@ApplicationContext context: Context): DataStore<LiveSettings> = jsonStore(
    context, "live", LiveSettings.serializer(), LiveSettings(), storeScope(),
  )

  @Provides @Singleton
  fun historyDatabase(@ApplicationContext context: Context): BatteryHistoryDatabase =
    Room.databaseBuilder(context, BatteryHistoryDatabase::class.java, "battery_history.db").build()

  @Provides
  fun historyDao(db: BatteryHistoryDatabase): BatteryHistoryDao = db.dao()
}
