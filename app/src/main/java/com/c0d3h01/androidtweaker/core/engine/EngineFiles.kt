package com.c0d3h01.androidtweaker.core.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Extracted engine tree under app-private storage, versioned by [TweakEngine.ENGINE_VERSION]. */
@Singleton
class EngineFiles @Inject constructor(@param:ApplicationContext private val context: Context) {
  val directory: File get() = File(context.filesDir, ASSET_ROOT)
  val log: File get() = File(directory, "tweaks.log")
  val chargeRestore: File get() = File(directory, "custom/charge.restore")

  /** The monitor owns a charging hold only while this marker exists. */
  fun ownsChargeHold(): Boolean = chargeRestore.isFile

  @Synchronized
  fun ensure(): File {
    val dir = directory
    val marker = File(dir, ".engine-${TweakEngine.ENGINE_VERSION}")
    if (!marker.isFile || !File(dir, "dispatcher.sh").isFile) {
      dir.mkdirs()
      copyAssets(ASSET_ROOT, dir)
      marker.writeText(TweakEngine.ENGINE_VERSION)
    }
    if (!log.exists()) runCatching {
      log.parentFile?.mkdirs()
      log.createNewFile()
      log.setReadable(true, false)
      log.setWritable(true, false)
    }
    return dir
  }

  fun writeCustom(name: String, content: String): Boolean = runCatching {
    val file = File(directory, "custom/$name")
    file.parentFile?.mkdirs()
    file.writeText(content)
    file.setReadable(true, false)
  }.isSuccess

  fun record(line: String) {
    runCatching {
      log.parentFile?.mkdirs()
      log.appendText("${stamp()} $line\n")
    }
  }

  fun stamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

  /** Every bundled asset as (relative path, content); directories first. */
  fun assetTree(dir: String = ""): List<Pair<String, String?>> =
    context.assets.list("$ASSET_ROOT$dir").orEmpty().flatMap { name ->
      val child = "$dir/$name"
      val path = "$ASSET_ROOT$child"
      if (context.assets.list(path).orEmpty().isNotEmpty()) {
        listOf(child to null) + assetTree(child)
      } else {
        listOf(child to context.assets.open(path).bufferedReader().use { it.readText() })
      }
    }

  private fun copyAssets(assetPath: String, target: File) {
    for (name in context.assets.list(assetPath).orEmpty()) {
      val child = "$assetPath/$name"
      if (context.assets.list(child).orEmpty().isNotEmpty()) {
        copyAssets(child, File(target, name))
      } else {
        val out = File(target, name)
        out.parentFile?.mkdirs()
        context.assets.open(child).use { input -> out.outputStream().use(input::copyTo) }
        out.setReadable(true, false)
        out.setExecutable(true, false)
      }
    }
  }

  companion object {
    const val ASSET_ROOT = "tweaker"
  }
}
