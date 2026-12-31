package com.c0d3h01.androidtweaker.core.shell

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

/** Shell sessions spawned by the Shizuku service, as uid 2000 (ADB) or 0 (root). */
@Singleton
class ShizukuShell @Inject constructor(@param:ApplicationContext private val context: Context) {
  /** Calls [onChange] whenever the Shizuku service connects or disconnects. */
  fun observe(onChange: () -> Unit) {
    runCatching {
      Shizuku.addBinderReceivedListenerSticky { onChange() }
      Shizuku.addBinderDeadListener { onChange() }
    }
  }

  fun running(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

  fun installed(): Boolean = runCatching { context.packageManager.getPackageInfo(MANAGER_PACKAGE, 0) }.isSuccess

  fun mode(): AccessMode = runCatching {
    if (!running() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) AccessMode.NONE
    else AccessMode.forShizukuUid(Shizuku.getUid())
  }.getOrDefault(AccessMode.NONE)

  private val runners = mapOf(
    AccessMode.SHIZUKU_ROOT to runnerExpecting(AccessMode.SHIZUKU_ROOT),
    AccessMode.SHIZUKU to runnerExpecting(AccessMode.SHIZUKU),
  )

  fun runnerFor(mode: AccessMode): CommandRunner? = runners[mode]

  fun current(): Shell? = mode().let { mode -> runnerFor(mode)?.let { Shell(mode, it) } }

  /** Asks the user for permission from the foreground; resolves on the main thread's answer. */
  suspend fun requestPermission(): Boolean {
    if (mode() != AccessMode.NONE) return true
    if (!running()) return false
    return withTimeoutOrNull(45_000) {
      suspendCancellableCoroutine { continuation ->
        val code = nextRequestCode++
        val handler = Handler(Looper.getMainLooper())
        lateinit var listener: Shizuku.OnRequestPermissionResultListener
        listener = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
          if (requestCode != code) return@OnRequestPermissionResultListener
          Shizuku.removeRequestPermissionResultListener(listener)
          if (continuation.isActive) continuation.resume(result == PackageManager.PERMISSION_GRANTED && mode() != AccessMode.NONE)
        }
        continuation.invokeOnCancellation { runCatching { Shizuku.removeRequestPermissionResultListener(listener) } }
        runCatching {
          Shizuku.addRequestPermissionResultListener(listener, handler)
          Shizuku.requestPermission(code)
        }.onFailure { if (continuation.isActive) continuation.resume(false) }
      }
    } ?: false
  }

  fun openManager() {
    val intent = context.packageManager.getLaunchIntentForPackage(MANAGER_PACKAGE)
      ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$MANAGER_PACKAGE"))
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
  }

  private fun runnerExpecting(expected: AccessMode) = object : CommandRunner {
    override fun run(cmd: String): String = run(cmd, 30_000)

    override fun run(cmd: String, timeoutMillis: Long): String = run(cmd, timeoutMillis) {}

    override fun run(cmd: String, timeoutMillis: Long, onLine: (String) -> Unit): String {
      check(mode() == expected) { "Shizuku connection changed" }
      return execute(cmd, timeoutMillis, onLine)
    }
  }

  // The pinned Shizuku API exposes the legacy process bridge privately; migrate to a
  // UserService before upgrading to API 14.
  private val newProcess: Method by lazy {
    Shizuku::class.java
      .getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
      .apply { isAccessible = true }
  }

  private fun execute(cmd: String, timeoutMillis: Long, onLine: (String) -> Unit): String {
    val process = try {
      newProcess.invoke(null, arrayOf("sh", "-c", cmd), null, null) as ShizukuRemoteProcess
    } catch (e: InvocationTargetException) {
      throw IllegalStateException("Shizuku could not start a shell", e.cause ?: e)
    }
    val stdout = FutureTask { process.inputStream.bufferedReader().use { read(it, onLine) } }
    val stderr = FutureTask { process.errorStream.bufferedReader().use { it.readText() } }
    Thread(stdout, "AndroidTweaker-Shizuku-out").apply { isDaemon = true }.start()
    Thread(stderr, "AndroidTweaker-Shizuku-err").apply { isDaemon = true }.start()
    try {
      val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
      // The wait happens in another process, which an interrupt here doesn't reach. So it goes in steps.
      while (!process.waitForTimeout(STEP_MS, TimeUnit.MILLISECONDS)) {
        if (Thread.interrupted()) throw InterruptedException()
        check(System.nanoTime() < end) { "Shizuku shell timed out" }
      }
      val out = stdout.get(1, TimeUnit.SECONDS)
      val err = stderr.get(1, TimeUnit.SECONDS)
      val code = process.exitValue()
      return buildString {
        append(out)
        if (err.isNotEmpty()) {
          if (isNotEmpty()) append('\n')
          append(err)
        }
        if (code != 0) append("\n[exit $code]")
      }
    } finally {
      stdout.cancel(true)
      stderr.cancel(true)
      runCatching { if (process.alive()) process.destroy() }
    }
  }

  /** Everything that comes, as it is. [onLine] gets the lines without their ends. */
  private fun read(from: BufferedReader, onLine: (String) -> Unit): String = buildString {
    while (true) {
      val line = from.readLine() ?: break
      appendLine(line)
      onLine(line)
    }
  }

  private companion object {
    const val MANAGER_PACKAGE = "moe.shizuku.privileged.api"
    const val STEP_MS = 500L
    var nextRequestCode = 0x5A1
  }
}
