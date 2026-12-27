package com.c0d3h01.androidtweaker

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A store that lives in memory. */
internal class Saved<T>(initial: T) : DataStore<T> {
  private val value = MutableStateFlow(initial)
  override val data: Flow<T> = value
  override suspend fun updateData(transform: suspend (t: T) -> T): T = transform(value.value).also { value.value = it }
}
