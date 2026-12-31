package com.c0d3h01.androidtweaker.domain.scripts

import java.security.MessageDigest
import java.text.Normalizer

/** What the app reads from and writes into the text of a tweak script. */
object ScriptText {
  /** Larger files are no scripts that somebody wants to edit on a phone. */
  const val MAX_BYTES = 256 * 1024
  private const val MAX_ID = 40
  private const val HEADER_LINES = 30

  /** The title from a `# name:` line, else a readable form of the [id]. */
  fun name(id: String, text: String): String = field("name", text)?.take(60) ?: id.replace('-', ' ').replaceFirstChar(Char::uppercase)

  /** What the script says about itself in its `# about:` line. */
  fun about(text: String): String? = field("about", text)?.take(300)

  private fun field(field: String, text: String): String? = text.lineSequence().take(HEADER_LINES)
    .takeWhile { it.isBlank() || it.startsWith("#") }
    .firstNotNullOfOrNull { line -> Regex("#\\s*$field:\\s*(.+)", RegexOption.IGNORE_CASE).matchEntire(line.trim())?.groupValues?.get(1)?.trim() }

  /** A plain file name for a script called [name] that none of the [taken] ones has. The engine accepts no other. */
  fun idFor(name: String, taken: Set<String>): String {
    val plain = Normalizer.normalize(name, Normalizer.Form.NFD).lowercase().replace(Regex("\\p{M}+"), "")
      .replace(Regex("[^a-z0-9]+"), "-").trim('-').take(MAX_ID).trim('-').ifEmpty { "script" }
    return generateSequence(1) { it + 1 }.map { if (it == 1) plain else "$plain-$it" }.first { it !in taken }
  }

  /** A program keeps its name, because scripts call it by that. Null for one that no shell could call. */
  fun toolName(file: String): String? = file.trim().takeIf { Regex("[A-Za-z0-9_][A-Za-z0-9._+-]{0,63}").matches(it) }

  /** Line ends of Windows would become part of every last word. */
  fun clean(text: String): String = text.removePrefix("\uFEFF").replace("\r\n", "\n").let { if (it.isEmpty() || it.endsWith('\n')) it else it + "\n" }

  fun hash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }

  /** The start of a new script: how to change a value so that it can be undone. */
  fun template(name: String, about: String): String = """
    #!/system/bin/sh
    # name: ${oneLine(name)}
    # about: ${oneLine(about)}

    # write FILE VALUE            changes a kernel setting and remembers the old value
    # tune FILE a b c             one value each for battery, balanced and performance
    # setting put global KEY 1    changes a setting of Android
    # log "text"                  shows up in the output

    log "Mode: ${'$'}MODE"
  """.trimIndent() + "\n"

  /** A script that only starts the program [tool]. */
  fun toolTemplate(tool: String, about: String): String =
    "#!/system/bin/sh\n# name: ${oneLine(tool)}\n# about: ${oneLine(about)}\n\n$tool\n"

  private fun oneLine(text: String) = text.replace(Regex("\\s+"), " ").trim()
}
