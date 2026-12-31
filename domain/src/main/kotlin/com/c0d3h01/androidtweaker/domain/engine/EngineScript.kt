package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

@Serializable
private data class Invocation(val program: String, val dir: String, val args: String, val stamp: String?)

/** What the shell runs for the app, and what it answers. */
object EngineScript {
  const val EXIT_MARKER = "__AT_EXIT:"

  @Serializable
  data class Parsed(val exitCode: Int, val output: String)

  fun quote(value: String): String = value.asked("quote")

  /** Logs a [header], runs the engine at [program] on the files in [dir] and prints an exit marker. */
  fun invoke(program: String, dir: String, args: String, stamp: String, header: Boolean = true): String =
    Invocation(program, dir, args, stamp.takeIf { header }).asked("invoke")

  /** Refuses inside the shell when the session is not uid 0. */
  fun requireRoot(command: String): String =
    "if [ \"\$(id -u)\" != 0 ]; then printf 'Root access required\\n${EXIT_MARKER}126\\n'; exit 126; fi\n$command"

  /** Splits the output from its exit marker. Without one the shell died, and the exit code is -1. */
  fun parse(raw: String): Parsed = raw.asked("engineResult")

  /** `printf` a file into the staged temp dir used by Shizuku sessions. */
  fun writeStagedFile(name: String, content: String): String =
    "printf '%s' ${quote(content)} > \"\$MODDIR/\"${quote(name)} || exit 1"

  /** Prologue that makes a private temp directory for the engine's files, removed on exit. */
  val STAGE_PROLOGUE: String =
    """
    umask 077
    MODDIR=${'$'}(mktemp -d /data/local/tmp/.androidtweaker.XXXXXX) || exit 1
    trap 'rm -rf -- "${'$'}MODDIR"' EXIT
    trap 'exit 143' HUP INT TERM
    mkdir -p "${'$'}MODDIR/custom/scripts" || exit 1
    """.trimIndent()
}
