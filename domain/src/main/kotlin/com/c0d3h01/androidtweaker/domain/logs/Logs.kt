package com.c0d3h01.androidtweaker.domain.logs

import com.c0d3h01.androidtweaker.domain.engine.EngineScript

enum class LogSource { TWEAKS, KERNEL, SYSTEM }

enum class LogLevel { ERROR, WARN, OK, INFO }

data class LogLine(val text: String, val level: LogLevel)

sealed interface LogResult {
  val source: LogSource

  data class Lines(override val source: LogSource, val lines: List<LogLine>) : LogResult
  data class Missing(override val source: LogSource) : LogResult
  data class Failed(override val source: LogSource, val reason: String) : LogResult
}

object LogQuery {
  private const val MISSING = "@MISSING@"

  fun command(source: LogSource, tweaksPath: String, maxLines: Int = 400): String = when (source) {
    LogSource.TWEAKS -> {
      val path = EngineScript.quote(tweaksPath)
      "if [ -f $path ]; then tail -n $maxLines $path; else echo $MISSING; fi"
    }
    LogSource.KERNEL -> "dmesg 2>&1 | tail -n $maxLines"
    LogSource.SYSTEM -> "logcat -d -v threadtime -t $maxLines 2>&1"
  }

  fun parse(source: LogSource, raw: String, maxLines: Int = 400): LogResult {
    if (raw.contains(MISSING)) return LogResult.Missing(source)
    val lines = raw.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList().takeLast(maxLines)
    val denied = lines.firstOrNull {
      it.contains("Operation not permitted", true) || it.contains("Permission denied", true) ||
        (it.contains("not found", true) && it.contains("dmesg", true))
    }
    if (denied != null && lines.size <= 2) return LogResult.Failed(source, denied)
    return LogResult.Lines(source, lines.map { LogLine(it, if (source == LogSource.SYSTEM) logcatLevel(it) else classifyLogLine(it)) })
  }
}

private val errorWords = listOf("error", "fail", "denied", "panic", "oops", "fatal", "exception", "segfault")
private val warnWords = listOf("warn", "throttl", "timeout", "retry", "deprecated", "slow")
private val okWords = listOf("success", "granted", "mounted", "started", "enabled", " applied", " ok")

private val logcatPriority = Regex("""^\S+\s+\S+\s+\d+\s+\d+\s+([VDIWEFA])\s""")

/** Android already rates its own lines; words in them say little. */
fun logcatLevel(line: String): LogLevel = when (logcatPriority.find(line)?.groupValues?.get(1)) {
  "E", "F", "A" -> LogLevel.ERROR
  "W" -> LogLevel.WARN
  else -> LogLevel.INFO
}

fun classifyLogLine(line: String): LogLevel {
  // The summary of a run without failures is good news.
  val s = line.lowercase().replace("failed=0", "")
  return when {
    errorWords.any { s.contains(it) } -> LogLevel.ERROR
    warnWords.any { s.contains(it) } -> LogLevel.WARN
    okWords.any { s.contains(it) } -> LogLevel.OK
    else -> LogLevel.INFO
  }
}
