package com.c0d3h01.androidtweaker.domain.scripts

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** What in a script deserves a look before it runs. */
enum class ScriptRisk { PARTITIONS, SYSTEM, DELETES, SECURITY, HEAT, RESTARTS, NETWORK, APPS, HIDDEN }

/** [SHELL] gets the helpers, [SCRIPT] is for another interpreter, [PROGRAM] is a binary, [DATA] is none of them. */
enum class FileKind { SHELL, SCRIPT, PROGRAM, DATA }

/**
 * What `check` of the engine found in a file, without running it. It reads words, so a script can
 * hide what it does: no risk found is no proof that there is none.
 */
@Serializable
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
    fun parse(output: String): ScriptReview? = output.asked("scriptReview")
  }
}
