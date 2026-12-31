package com.c0d3h01.androidtweaker.domain.scripts

import com.c0d3h01.androidtweaker.domain.measure.asked
import java.security.MessageDigest
import java.text.Normalizer
import kotlinx.serialization.Serializable

@Serializable
private data class Field(val field: String, val text: String)

@Serializable
private data class NewName(val name: String, val taken: Set<String>)

@Serializable
private data class Template(val name: String, val about: String)

/** What the app reads from and writes into the text of a tweak script. The work is done in Rust, in `measure/src/scripts.rs`. */
object ScriptText {
  /** Larger files are no scripts that somebody wants to edit on a phone. */
  const val MAX_BYTES = 256 * 1024

  /** The title from a `# name:` line, else a readable form of the [id]. */
  fun name(id: String, text: String): String = field("name", text)?.take(60) ?: id.replace('-', ' ').replaceFirstChar(Char::uppercase)

  /** What the script says about itself in its `# about:` line. */
  fun about(text: String): String? = field("about", text)?.take(300)

  private fun field(field: String, text: String): String? = Field(field, text).asked("scriptField")

  /** A plain file name for a script called [name] that none of the [taken] ones has. The engine accepts no other. */
  fun idFor(name: String, taken: Set<String>): String = NewName(Normalizer.normalize(name, Normalizer.Form.NFD), taken).asked("scriptId")

  /** A program keeps its name, because scripts call it by that. Null for one that no shell could call. */
  fun toolName(file: String): String? = file.asked("toolName")

  /** Line ends of Windows would become part of every last word. */
  fun clean(text: String): String = text.asked("cleanScript")

  fun hash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }

  /** The start of a new script: how to change a value so that it can be undone. */
  fun template(name: String, about: String): String = Template(name, about).asked("scriptTemplate")

  /** A script that only starts the program [tool]. */
  fun toolTemplate(tool: String, about: String): String = Template(tool, about).asked("toolTemplate")
}
