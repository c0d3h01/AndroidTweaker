package com.c0d3h01.androidtweaker.core.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The engine program and its folder in app-private storage: configuration, log and records. */
@Singleton
class EngineFiles @Inject constructor(@param:ApplicationContext private val context: Context) {
  val directory: File get() = File(context.filesDir, "tweaker")

  /** Android unpacks it from the APK to a folder where root and the ADB shell can run it. */
  val program: File get() = File(context.applicationInfo.nativeLibraryDir.orEmpty(), "libtweaker.so")
  val log: File get() = File(directory, "tweaks.log")
  val chargeRestore: File get() = File(directory, "custom/charge.restore")

  /** The user's scripts and programs. A script named like a tweak of the app replaces it. */
  val scripts: File get() = File(directory, "custom/scripts")
  val tools: File get() = File(directory, "custom/bin")

  fun script(id: String): File = File(scripts, "$id.sh")

  /** The engine keeps this list for as long as a script changed something that it can put back. */
  fun undoRecord(id: String): File = File(directory, "custom/undo/$id")

  /** The monitor owns a charging hold only while this marker exists. */
  fun ownsChargeHold(): Boolean = chargeRestore.isFile

  @Synchronized
  fun ensure(): File {
    val dir = directory
    dir.mkdirs()
    removeShellEngine(dir)
    trimLog()
    if (!log.exists()) runCatching {
      log.parentFile?.mkdirs()
      log.createNewFile()
      log.setReadable(true, false)
      log.setWritable(true, false)
    }
    return dir
  }

  /** Keeps the newest half once the log is large. Root writes to it as well, so it stays the same file. */
  private fun trimLog() {
    if (log.length() <= MAX_LOG_BYTES) return
    runCatching {
      val newest = log.readText().takeLast((MAX_LOG_BYTES / 2).toInt()).substringAfter('\n')
      log.writeText(newest)
    }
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

  /** Versions up to 3.5.2 unpacked an engine of shell scripts here. */
  private fun removeShellEngine(dir: File) {
    if (!File(dir, "dispatcher.sh").exists()) return
    listOf("core", "actions", "profiles").forEach { File(dir, it).deleteRecursively() }
    dir.listFiles { file -> file.name.startsWith(".engine-") }?.forEach(File::delete)
    File(dir, "dispatcher.sh").delete()
  }

  private companion object {
    const val MAX_LOG_BYTES = 512 * 1024L
  }
}
