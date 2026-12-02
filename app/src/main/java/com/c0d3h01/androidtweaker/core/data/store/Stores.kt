package com.c0d3h01.androidtweaker.core.data.store

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import javax.inject.Inject
import javax.inject.Singleton
import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.c0d3h01.androidtweaker.domain.battery.monitor.ReportMarkers

/** Small typed wrapper: a stream plus atomic read-modify-write. */
open class Store<T>(private val store: DataStore<T>) {
  val data: Flow<T> = store.data.distinctUntilChanged()

  suspend fun current(): T = store.data.first()

  suspend fun update(change: (T) -> T): T = store.updateData(change)
}

@Singleton
class AppSettingsStore @Inject constructor(store: DataStore<AppSettings>) : Store<AppSettings>(store)

@Singleton
class TuningStore @Inject constructor(store: DataStore<TuningSettings>) : Store<TuningSettings>(store)

@Singleton
class ProfileSelectionStore @Inject constructor(store: DataStore<ProfileSelection>) : Store<ProfileSelection>(store) {
  suspend fun confirm(selection: (ProfileSelection) -> ProfileSelection) = update(selection)

  val reapplyAllowed: Flow<Boolean> = data.map { it.accessMode == AccessMode.ROOT }
}

@Singleton
class ProfileOverridesStore @Inject constructor(store: DataStore<ProfileOverrides>) : Store<ProfileOverrides>(store)

@Singleton
class BatterySettingsStore @Inject constructor(store: DataStore<BatterySettings>) : Store<BatterySettings>(store)

@Singleton
class ReportMarkersStore @Inject constructor(store: DataStore<ReportMarkers>) : Store<ReportMarkers>(store)
