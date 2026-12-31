package com.c0d3h01.androidtweaker.domain.engine

/** Pure shell-text builders for the bundled engine. */
object EngineScript {
  const val EXIT_MARKER = "__AT_EXIT:"

  data class Parsed(val exitCode: Int, val output: String)

  fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

  /** Logs a [header], runs the engine at [program] on the files in [dir] and prints an exit marker. */
  fun invoke(program: String, dir: String, args: String, stamp: String, header: Boolean = true): String {
    val arguments = args.split(' ').filter(String::isNotEmpty).joinToString(" ", transform = ::quote)
    val title = if (header) "printf '\\n=== %s %s ===\\n' ${quote(stamp)} ${quote(args)} >> ${quote("$dir/tweaks.log")} 2>/dev/null; " else ""
    return title +
      "MODDIR=${quote(dir)} ${quote(program)} $arguments 2>&1; __at=\$?; echo \"$EXIT_MARKER\$__at\""
  }

  /** Refuses inside the shell when the session is not uid 0. */
  fun requireRoot(command: String): String =
    "if [ \"\$(id -u)\" != 0 ]; then printf 'Root access required\\n${EXIT_MARKER}126\\n'; exit 126; fi\n$command"

  fun parse(raw: String): Parsed {
    val at = raw.lastIndexOf(EXIT_MARKER)
    if (at < 0) return Parsed(-1, raw.trimEnd())
    val code = raw.substring(at + EXIT_MARKER.length).trim().lineSequence().firstOrNull()?.toIntOrNull() ?: -1
    return Parsed(code, raw.substring(0, at).trimEnd())
  }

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
