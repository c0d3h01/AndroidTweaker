package com.c0d3h01.androidtweaker.core.shell

import javax.inject.Inject
import javax.inject.Singleton

/** One long-lived `su` session, opened only by an explicit request. */
@Singleton
open class RootShell @Inject constructor() {
  @Volatile private var process: RootProcess? = null

  @Volatile var lastError: String? = null
    private set

  /** The open session, without contacting a root manager. */
  open fun current(): CommandRunner? = process?.takeIf { it.isActive }

  /** Opens a session; may show the root manager's prompt. Blocking. */
  @Synchronized
  fun request(): CommandRunner {
    current()?.let { return it }
    process?.close()
    val started = RootProcess()
    return try {
      check(started.isRoot()) { "Root access denied" }
      process = started
      lastError = null
      started
    } catch (e: Exception) {
      started.close()
      lastError = e.message
      throw e
    }
  }
}
