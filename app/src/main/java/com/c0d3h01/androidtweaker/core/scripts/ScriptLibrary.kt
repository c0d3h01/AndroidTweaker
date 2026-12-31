package com.c0d3h01.androidtweaker.core.scripts

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.domain.scripts.FileKind
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.domain.scripts.ScriptText
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** [MODE] tweaks run with a mode whose group is on, [CLEAN] ones on demand, and [OWN] ones came from the user. */
enum class ScriptOrigin { MODE, CLEAN, OWN }

/** [edited]: the user's text replaces the one of the app. */
data class TweakScript(val id: String, val name: String, val about: String?, val origin: ScriptOrigin, val edited: Boolean, val hash: String) {
  /** Not the text that came with the app. */
  val foreign: Boolean get() = origin == ScriptOrigin.OWN || edited
}

/** A program that scripts can call by its name. */
data class Tool(val name: String, val bytes: Long)

data class ScriptShelf(val scripts: List<TweakScript> = emptyList(), val tools: List<Tool> = emptyList()) {
  operator fun get(id: String): TweakScript? = scripts.firstOrNull { it.id == id }
  val foreign: Int get() = scripts.count { it.foreign }
}

sealed interface Imported {
  data class Script(val id: String) : Imported
  data class Program(val name: String, val fits: Boolean) : Imported
  data class Refused(val reason: Reason) : Imported

  enum class Reason { UNREADABLE, NOT_A_SCRIPT, TOO_LARGE, BAD_NAME, NAME_TAKEN }
}

/** The scripts of the app and those of the user, as plain files in app-private storage. */
@Singleton
class ScriptLibrary @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val files: EngineFiles,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  private val mutableShelf = MutableStateFlow<ScriptShelf?>(null)

  /** Null until the first [refresh]. */
  val shelf: StateFlow<ScriptShelf?> = mutableShelf.asStateFlow()

  private val builtIn: List<String> by lazy { context.assets.list(ASSETS).orEmpty().filter { it.endsWith(".sh") }.map { it.removeSuffix(".sh") }.sorted() }

  suspend fun refresh(): ScriptShelf = withContext(io) {
    val own = files.scripts.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".sh") }.map { it.name.removeSuffix(".sh") }
    val scripts = (own + builtIn).distinct().mapNotNull { id ->
      val text = read(id) ?: return@mapNotNull null
      val origin = if (id !in builtIn) ScriptOrigin.OWN else if (id.startsWith("clean-")) ScriptOrigin.CLEAN else ScriptOrigin.MODE
      TweakScript(id, ScriptText.name(id, text), ScriptText.about(text), origin, edited = id in own && id in builtIn, ScriptText.hash(text))
    }.sortedBy { it.name.lowercase() }
    val tools = files.tools.listFiles().orEmpty().filter { it.isFile }.map { Tool(it.name, it.length()) }.sortedBy { it.name.lowercase() }
    ScriptShelf(scripts, tools).also { mutableShelf.value = it }
  }

  suspend fun text(id: String): String? = withContext(io) { read(id) }

  private fun read(id: String): String? = runCatching {
    val own = files.script(id)
    if (own.isFile) own.readText() else context.assets.open("$ASSETS/$id.sh").use { it.readBytes().decodeToString() }
  }.getOrNull()

  /** Saves [text] as the script [id]. For a script of the app this is a copy that replaces it. */
  suspend fun save(id: String, text: String) = change { write(files.script(id), text.encodeToByteArray()) }

  /** Creates a script called [name] and returns its id. */
  suspend fun create(name: String, text: String): String {
    val id = ScriptText.idFor(name, taken())
    save(id, text)
    return id
  }

  /** Removes the user's text. A script of the app is then the original again. */
  suspend fun delete(id: String) = change { files.script(id).delete() }

  suspend fun deleteTool(name: String) = change { File(files.tools, name).delete() }

  /** What a script would do, as far as the engine can tell without running it. */
  suspend fun review(text: String): ScriptReview? = withContext(io) { inspect { it.writeText(text) } }

  /** Whether something is left that this script changed and the engine can put back. */
  suspend fun undoable(id: String): Boolean = withContext(io) { files.undoRecord(id).isFile }

  /** Adds a script or a program out of a file that the user picked. Nothing of it runs. */
  suspend fun import(uri: Uri): Imported = withContext(io) {
    val picked = File.createTempFile("import", null, context.cacheDir)
    try {
      val whole = context.contentResolver.openInputStream(uri)?.use { from -> picked.outputStream().use { copy(from, it, MAX_TOOL_BYTES) } }
        ?: return@withContext Imported.Refused(Imported.Reason.UNREADABLE)
      if (!whole) return@withContext Imported.Refused(Imported.Reason.TOO_LARGE)
      add(nameOf(uri), picked)
    } catch (_: IOException) {
      Imported.Refused(Imported.Reason.UNREADABLE)
    } catch (_: SecurityException) {
      Imported.Refused(Imported.Reason.UNREADABLE)
    } finally {
      picked.delete()
    }
  }

  /** False when there is more than [most]. */
  private fun copy(from: InputStream, to: OutputStream, most: Long): Boolean {
    val buffer = ByteArray(64 * 1024)
    var left = most
    while (true) {
      val count = from.read(buffer)
      if (count < 0) return true
      left -= count
      if (left < 0) return false
      to.write(buffer, 0, count)
    }
  }

  private suspend fun add(name: String, file: File): Imported {
    val review = inspect(file) ?: return Imported.Refused(Imported.Reason.UNREADABLE)
    return when (review.kind) {
      FileKind.DATA -> Imported.Refused(Imported.Reason.NOT_A_SCRIPT)
      FileKind.PROGRAM -> {
        val tool = ScriptText.toolName(name) ?: return Imported.Refused(Imported.Reason.BAD_NAME)
        // Scripts call it by its name, so another one must not take its place unseen.
        if (File(files.tools, tool).exists()) return Imported.Refused(Imported.Reason.NAME_TAKEN)
        change { write(File(files.tools, tool), file.readBytes(), program = true) }
        Imported.Program(tool, review.fits)
      }
      FileKind.SHELL, FileKind.SCRIPT -> {
        if (file.length() > ScriptText.MAX_BYTES) return Imported.Refused(Imported.Reason.TOO_LARGE)
        val text = ScriptText.clean(file.readText())
        if (text.isBlank()) return Imported.Refused(Imported.Reason.NOT_A_SCRIPT)
        Imported.Script(create(name.substringBeforeLast('.'), text))
      }
    }
  }

  private suspend fun taken(): Set<String> = (mutableShelf.value ?: refresh()).scripts.map { it.id }.toSet()

  private suspend fun change(change: () -> Unit) {
    withContext(io) { change() }
    refresh()
  }

  /** Never leaves half a script behind that a mode would run. */
  private fun write(file: File, content: ByteArray, program: Boolean = false) {
    file.parentFile?.mkdirs()
    val next = File(file.parentFile, ".${file.name}.new")
    next.writeBytes(content)
    next.setReadable(true, false)
    if (program) next.setExecutable(true, false)
    if (!next.renameTo(file)) {
      next.delete()
      throw IOException("Could not write ${file.name}")
    }
  }

  private fun nameOf(uri: Uri): String {
    val shown = runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
    return shown ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
  }

  private fun inspect(fill: (File) -> Unit): ScriptReview? {
    val file = File.createTempFile("review", ".sh", context.cacheDir)
    return try {
      fill(file)
      inspect(file)
    } catch (_: IOException) {
      null
    } finally {
      file.delete()
    }
  }

  /** The engine only reads the file here, so it runs as the app itself and needs no root. */
  private fun inspect(file: File): ScriptReview? {
    val answer = File(file.path + ".answer")
    return try {
      val process = ProcessBuilder(files.program.path, "check", file.path).redirectErrorStream(true).redirectOutput(answer)
        .apply { environment()["MODDIR"] = files.directory.path }.start()
      if (process.waitFor(10, TimeUnit.SECONDS)) ScriptReview.parse(answer.readText())
      else null.also { process.destroyForcibly() }
    } catch (_: IOException) {
      null
    } finally {
      answer.delete()
    }
  }

  private companion object {
    const val ASSETS = "tweaks"
    const val MAX_TOOL_BYTES = 64L * 1024 * 1024
  }
}
