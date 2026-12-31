package com.c0d3h01.androidtweaker.domain.scripts

/** What in a script deserves a look before it runs. [key] is the word that the engine uses. */
enum class ScriptRisk(val key: String) {
  PARTITIONS("partitions"), SYSTEM("system"), DELETES("deletes"), SECURITY("security"), HEAT("heat"),
  RESTARTS("restarts"), NETWORK("network"), APPS("apps"), HIDDEN("hidden"),
  ;

  companion object {
    fun fromKey(key: String): ScriptRisk? = entries.firstOrNull { it.key == key }
  }
}

/** [SHELL] gets the helpers, [SCRIPT] is for another interpreter, [PROGRAM] is a binary, [DATA] is none of them. */
enum class FileKind { SHELL, SCRIPT, PROGRAM, DATA }

/**
 * What `check` of the engine found in a file, without running it. It reads words, so a script can
 * hide what it does: no risk found is no proof that there is none.
 */
data class ScriptReview(
  val kind: FileKind,
  /** The interpreter of a [FileKind.SCRIPT]. */
  val program: String? = null,
  /** The CPU that a [FileKind.PROGRAM] was made for, and whether that is this phone's. */
  val machine: String? = null,
  val fits: Boolean = true,
  /** Why the shell can't read it. Such a script never starts. */
  val mistake: String? = null,
  /** Each risk with the number of its first line. */
  val risks: List<Pair<ScriptRisk, Int>> = emptyList(),
  /** The kernel files that it names. */
  val files: List<String> = emptyList(),
) {
  companion object {
    /** Null when the engine couldn't read the file. */
    fun parse(output: String): ScriptReview? {
      val fields = output.lineSequence().mapNotNull { line ->
        line.split(": ", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1].trim() }
      }.toList()
      fun one(name: String) = fields.firstOrNull { it.first == name }?.second
      val kind = FileKind.entries.firstOrNull { it.name.lowercase() == one("kind") } ?: return null
      return ScriptReview(
        kind, one("program"), one("machine"), one("fits") != "false", one("mistake"),
        fields.filter { it.first == "risk" }.mapNotNull { (_, value) ->
          val (key, line) = value.split(' ').takeIf { it.size == 2 } ?: return@mapNotNull null
          ScriptRisk.fromKey(key)?.let { risk -> line.toIntOrNull()?.let { risk to it } }
        },
        fields.filter { it.first == "file" }.map { it.second },
      )
    }
  }
}
