package com.c0d3h01.androidtweaker.core.engine

import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import com.c0d3h01.androidtweaker.domain.engine.DeviceChanges
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * The saved list of changes the app still has to undo. Write to it before the
 * change itself, so that the undo survives the end of the process.
 */
@Singleton
class DeviceLedger @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val store: DataStore<DeviceChanges>,
) {
  /** Changes with every restart of the phone. */
  val boot: Int get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

  suspend fun current(): DeviceChanges = store.data.first().inBoot(boot)

  suspend fun update(change: (DeviceChanges) -> DeviceChanges): DeviceChanges = store.updateData { change(it.inBoot(boot)) }
}
