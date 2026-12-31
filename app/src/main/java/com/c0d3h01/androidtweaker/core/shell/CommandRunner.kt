package com.c0d3h01.androidtweaker.core.shell

import com.c0d3h01.androidtweaker.domain.access.AccessMode

/** One privileged shell session. Implementations block; call from an IO dispatcher. */
fun interface CommandRunner {
  fun run(cmd: String): String

  /** Same as [run] with a longer deadline for slow work (ART recompiles, full profiles). */
  fun run(cmd: String, timeoutMillis: Long): String = run(cmd)

  /** Passes each line on as soon as it comes, too. A runner that can't do that only returns them all at the end. */
  fun run(cmd: String, timeoutMillis: Long, onLine: (String) -> Unit): String = run(cmd, timeoutMillis)

  /** For readings that can be skipped: null instead of waiting behind another command. */
  fun runIfFree(cmd: String): String? = run(cmd)

  /** A runner whose slow work doesn't hold up this one. The caller closes it if it is a new session. */
  fun separate(): CommandRunner = this
}

/** Validate the backend UID before accepting a privileged session. */
fun CommandRunner.isRoot(): Boolean = run("id -u").trim() == "0"

/** A runner bound to the backend it was obtained from. */
data class Shell(val mode: AccessMode, val runner: CommandRunner)
