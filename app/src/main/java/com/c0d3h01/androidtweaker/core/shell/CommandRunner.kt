package com.c0d3h01.androidtweaker.core.shell

import com.c0d3h01.androidtweaker.domain.access.AccessMode

/** One privileged shell session. Implementations block; call from an IO dispatcher. */
fun interface CommandRunner {
  fun run(cmd: String): String
}

/** Validate the backend UID before accepting a privileged session. */
fun CommandRunner.isRoot(): Boolean = run("id -u").trim() == "0"

/** A runner bound to the backend it was obtained from. */
data class Shell(val mode: AccessMode, val runner: CommandRunner)
