package com.c0d3h01.androidtweaker.domain.logs

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class LogSource { TWEAKS, KERNEL, SYSTEM }

enum class LogLevel { ERROR, WARN, OK, INFO }

@Serializable
data class LogLine(val text: String, val level: LogLevel)

@Serializable
sealed interface LogResult {
  val source: LogSource

  @Serializable @SerialName("lines")
  data class Lines(override val source: LogSource, val lines: List<LogLine>) : LogResult
  @Serializable @SerialName("missing")
  data class Missing(override val source: LogSource) : LogResult
  @Serializable @SerialName("failed")
  data class Failed(override val source: LogSource, val reason: String) : LogResult
}

@Serializable
private data class Ask(val source: LogSource, val path: String, val maxLines: Int)

@Serializable
private data class Read(val source: LogSource, val raw: String, val maxLines: Int)

/** The work is done in Rust, in `measure/src/logs.rs`. */
object LogQuery {
  fun command(source: LogSource, tweaksPath: String, maxLines: Int = 400): String = Ask(source, tweaksPath, maxLines).asked("logCommand")

  fun parse(source: LogSource, raw: String, maxLines: Int = 400): LogResult = Read(source, raw, maxLines).asked("logLines")

  /** How serious each of these [lines] of the engine or a script is. */
  fun rate(lines: List<String>): List<LogLine> = lines.asked("rateLines")
}
