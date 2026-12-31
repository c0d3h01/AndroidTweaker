package com.c0d3h01.androidtweaker.core.shell

import java.io.BufferedReader
import java.io.Closeable
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Serializes commands through one shell for the lifetime of a root grant. */
class RootProcess(
  private val command: List<String> = listOf("su"),
  private val timeoutMillis: Long = 30_000,
  /** The first command also waits for the root manager's grant prompt. */
  private val grantTimeoutMillis: Long = 90_000,
) : CommandRunner, Closeable {
  private val executor = Executors.newSingleThreadExecutor { work ->
    Thread(work, "AndroidTweaker-su").apply { isDaemon = true }
  }
  @Volatile private var process: Process? = null
  private var reader: BufferedReader? = null
  private var closed = false
  private val lock = ReentrantLock()

  val isActive: Boolean
    get() = process?.isAlive == true

  override fun run(cmd: String): String = run(cmd, timeoutMillis)

  override fun separate(): CommandRunner = RootProcess(command, timeoutMillis, grantTimeoutMillis)

  override fun runIfFree(cmd: String): String? {
    if (!lock.tryLock()) return null
    return try {
      run(cmd)
    } finally {
      lock.unlock()
    }
  }

  override fun run(cmd: String, timeoutMillis: Long): String = run(cmd, timeoutMillis) {}

  override fun run(cmd: String, timeoutMillis: Long, onLine: (String) -> Unit): String = lock.withLock {
    check(!closed) { "Root session closed" }
    val first = process == null
    val started = process ?: try {
      ProcessBuilder(command).redirectErrorStream(true).start().also {
        process = it
        reader = it.inputStream.bufferedReader()
      }
    } catch (e: IOException) {
      close()
      throw IllegalStateException("su not available", e)
    }
    val out = checkNotNull(reader)
    val response = executor.submit<String> { exchange(started, out, cmd, onLine) }
    try {
      response.get(if (first) maxOf(timeoutMillis, grantTimeoutMillis) else timeoutMillis, TimeUnit.MILLISECONDS)
    } catch (e: TimeoutException) {
      throw fail("Root shell timed out", e)
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
      throw fail("Root shell interrupted", e)
    } catch (e: ExecutionException) {
      throw fail("Root shell disconnected", e.cause ?: e)
    }
  }

  private fun exchange(process: Process, out: BufferedReader, cmd: String, onLine: (String) -> Unit): String {
    val end = "__AT_${UUID.randomUUID()}__"
    val script = "'" + cmd.replace("'", "'\\''") + "'"
    process.outputStream.write("(eval $script </dev/null); printf '%s\\n' '$end'\n".toByteArray())
    process.outputStream.flush()
    return buildString {
      while (true) {
        val line = out.readLine() ?: throw IOException("su exited before returning output")
        if (line.endsWith(end)) {
          val last = line.removeSuffix(end)
          append(last)
          if (last.isNotEmpty()) onLine(last)
          return@buildString
        }
        appendLine(line)
        onLine(line)
      }
    }
  }

  private fun fail(message: String, cause: Throwable): IllegalStateException {
    close()
    return IllegalStateException(message, cause)
  }

  override fun close() = lock.withLock {
    closed = true
    val running = process
    process = null
    reader = null
    executor.shutdownNow()
    running?.destroyForcibly()
    Unit
  }
}
