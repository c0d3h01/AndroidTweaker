package com.c0d3h01.androidtweaker.core.data.store

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal val StoreJson = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
  coerceInputValues = true
}

/** kotlinx.serialization-backed DataStore serializer; unknown fields are ignored for forward compatibility. */
internal class JsonSerializer<T>(
  private val serializer: KSerializer<T>,
  override val defaultValue: T,
) : Serializer<T> {
  override suspend fun readFrom(input: InputStream): T = try {
    StoreJson.decodeFromString(serializer, input.readBytes().decodeToString())
  } catch (e: SerializationException) {
    throw CorruptionException("Unreadable ${serializer.descriptor.serialName}", e)
  } catch (e: IllegalArgumentException) {
    throw CorruptionException("Invalid ${serializer.descriptor.serialName}", e)
  }

  override suspend fun writeTo(t: T, output: OutputStream) {
    output.write(StoreJson.encodeToString(serializer, t).encodeToByteArray())
  }
}

internal fun <T> jsonStore(
  context: Context,
  name: String,
  serializer: KSerializer<T>,
  default: T,
  scope: CoroutineScope,
  migrations: List<DataMigration<T>> = emptyList(),
): DataStore<T> = DataStoreFactory.create(
  serializer = JsonSerializer(serializer, default),
  corruptionHandler = ReplaceFileCorruptionHandler { default },
  migrations = migrations,
  scope = scope,
  produceFile = { File(context.filesDir, "datastore/$name.json") },
)

/**
 * One-shot import from a 2.x SharedPreferences file. Only [keys] are read and
 * then removed, so stores that share a legacy file migrate independently.
 */
internal class LegacyPrefsMigration<T>(
  private val context: Context,
  private val file: String,
  private val keys: Set<String>? = null,
  private val keyPredicate: (String) -> Boolean = { keys == null || it in keys },
  private val transform: (current: T, legacy: Map<String, Any?>) -> T,
) : DataMigration<T> {
  private val prefs get() = context.getSharedPreferences(file, Context.MODE_PRIVATE)

  private fun legacy(): Map<String, Any?> = prefs.all.filterKeys(keyPredicate)

  override suspend fun shouldMigrate(currentData: T): Boolean = legacy().isNotEmpty()

  override suspend fun migrate(currentData: T): T = transform(currentData, legacy())

  override suspend fun cleanUp() {
    val editor = prefs.edit()
    legacy().keys.forEach(editor::remove)
    editor.commit()
  }
}
