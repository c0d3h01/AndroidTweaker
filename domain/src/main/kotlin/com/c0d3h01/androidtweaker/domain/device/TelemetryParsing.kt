package com.c0d3h01.androidtweaker.domain.device

import java.util.Locale

/**
 * Groups cores into clusters by walking the core list in order and starting a
 * new group whenever the frequency envelope changes.
 */
fun clusterCores(cores: List<CoreSample>): List<CpuCluster> {
  if (cores.isEmpty()) return emptyList()
  val groups = mutableListOf<MutableList<CoreSample>>()
  for (core in cores.sortedBy { it.index }) {
    val current = groups.lastOrNull()
    val envelope = "${core.minKHz}:${core.maxKHz}"
    val currentKey = current?.firstOrNull()?.let { "${it.minKHz}:${it.maxKHz}" }
    if (current != null && envelope == currentKey) current.add(core) else groups.add(mutableListOf(core))
  }
  val labels =
    when (groups.size) {
      1 -> {
        listOf("CLUSTER")
      }

      2 -> {
        listOf("LITTLE", "BIG")
      }

      3 -> {
        listOf("LITTLE", "MID", "PRIME")
      }

      else -> {
        List(groups.size) { i ->
          when (i) {
            0 -> "LITTLE"
            groups.lastIndex -> "PRIME"
            else -> "MID $i"
          }
        }
      }
    }
  return groups.mapIndexed { index, group ->
    CpuCluster(
      label = labels.getOrElse(index) { "CLUSTER ${index + 1}" },
      cores = group,
      governor = group.mapNotNull { it.governor }.firstOrNull(),
      curKHz = group.mapNotNull { it.curKHz }.maxOrNull(),
      minKHz = group.minOfOrNull { it.minKHz ?: Long.MAX_VALUE }?.takeUnless { it == Long.MAX_VALUE },
      maxKHz = group.mapNotNull { it.maxKHz }.maxOrNull(),
    )
  }
}

/** Turns "cpu-0-0-usr", "soc-thermal", "battery" into a short display name. */
fun friendlyThermalName(raw: String): String {
  val s = raw.lowercase().replace('_', '-')
  return when {
    s.contains("cpu") && s.contains("0") -> {
      "CPU 0"
    }

    s.contains("cpu") && s.contains("1") -> {
      "CPU 1"
    }

    s.contains("cpu") -> {
      "CPU"
    }

    s.contains("gpu") -> {
      "GPU"
    }

    s.contains("battery") -> {
      "Battery"
    }

    s.contains("skin") -> {
      "Skin"
    }

    s.contains("soc") || s.contains("socpm") -> {
      "SoC"
    }

    s.contains("pmic") -> {
      "PMIC"
    }

    s.contains("charger") || s.contains("chg") -> {
      "Charger"
    }

    s.contains("usb") || s.contains("xo") -> {
      "Board"
    }

    s.contains("modem") || s.contains("mdm") -> {
      "Modem"
    }

    s.contains("wifi") || s.contains("wlan") -> {
      "Wi-Fi"
    }

    s.contains("quiet") -> {
      "Quiet"
    }

    s.contains("nsp") -> {
      "NSP"
    }

    else -> {
      raw
        .replace('_', ' ')
        .replace('-', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
    }
  }
}

/** Parses /proc/meminfo values expressed in kB into bytes (total, available). */
fun parseMeminfo(text: String): Pair<Long, Long>? {
  fun kb(key: String): Long? =
    Regex("^$key:\\s+(\\d+)", RegexOption.MULTILINE)
      .find(text)
      ?.groupValues
      ?.getOrNull(1)
      ?.toLongOrNull()
  val total = kb("MemTotal") ?: return null
  val available = kb("MemAvailable") ?: kb("MemFree") ?: return null
  return total * 1024 to available * 1024
}

fun meminfoKb(text: String, key: String): Long? =
  Regex("^$key:\\s+(\\d+)", RegexOption.MULTILINE).find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()

/** Thermal zones by useful-first priority, hottest instance per name, at most [limit]. */
fun rankThermalZones(readings: List<Pair<String, Float>>, limit: Int = 8): List<ThermalZone> {
  val byName = linkedMapOf<String, Float>()
  for ((raw, temp) in readings) {
    val name = friendlyThermalName(raw)
    byName[name] = maxOf(byName[name] ?: Float.NEGATIVE_INFINITY, temp)
  }
  val priority = listOf("CPU 0", "CPU 1", "CPU", "SoC", "GPU", "Skin", "Battery", "Charger", "Board", "Modem", "Wi-Fi")
  return byName.entries
    .sortedWith(compareBy({ priority.indexOf(it.key).takeIf { i -> i >= 0 } ?: 99 }, { it.key }))
    .take(limit)
    .map { ThermalZone(it.key, it.value) }
}

/** CPU frequency nodes are normally kHz, but some kernels publish MHz or GHz. */
fun normalizeKHz(raw: Long?): Long? = when {
  raw == null || raw <= 0 -> null
  raw < 100 -> raw * 1_000_000
  raw < 100_000 -> raw * 1_000
  raw <= 10_000_000 -> raw
  else -> raw / 1_000
}

/** GPU clocks arrive as Hz, kHz, MHz or GHz. */
fun normalizeHz(raw: Long?): Long? = when {
  raw == null || raw <= 0 -> null
  raw > 10_000_000 -> raw
  raw > 10_000 -> raw * 1_000
  raw < 100 -> raw * 1_000_000_000
  else -> raw * 1_000_000
}

/** `gpubusy` holds "busy total"; everything else is a percentage already. */
fun gpuBusyPercent(raw: String): Int? {
  val parts = raw.trim().split(Regex("\\s+"))
  if (parts.size < 2) return null
  val busy = parts[0].toLongOrNull() ?: return null
  val total = parts[1].toLongOrNull() ?: return null
  if (total <= 0) return null
  return (busy * 100 / total).toInt().takeIf { it in 0..100 }
}

fun gpuRendererName(gles: String): String? {
  val text = gles.trim()
  if (text.isEmpty()) return null
  if (text.contains("SwiftShader", true)) return "SwiftShader (software)"
  val fields = mutableListOf(StringBuilder())
  var depth = 0
  for (ch in text) {
    when (ch) {
      '(' -> {
        depth++
        fields.last().append(ch)
      }

      ')' -> {
        depth = (depth - 1).coerceAtLeast(0)
        fields.last().append(ch)
      }

      ',' -> if (depth == 0) fields += StringBuilder() else fields.last().append(ch)

      else -> fields.last().append(ch)
    }
  }
  val renderer = (fields.getOrNull(1)?.toString() ?: text).trim()
  if (renderer.startsWith("Android Emulator", true)) {
    // "Android Emulator OpenGL ES Translator (Apple M5)" -> "Apple M5 (emulator)";
    // a wrapper such as ANGLE (…) names no hardware, so keep the generic label.
    val inner = renderer.substringAfter('(', "").substringBeforeLast(')').trim()
    val wrapper =
      inner.contains('(') ||
        inner.lowercase() in setOf("angle", "swiftshader", "llvmpipe", "mesa", "softpipe")
    return if (inner.isNotEmpty() && !wrapper) "$inner (emulator)" else "Android Emulator"
  }
  val cleaned = renderer.replace("(TM)", " ").replace(Regex("\\s+"), " ").trim()
  return cleaned
    .substringBefore('(')
    .trim()
    .ifBlank { text.substringBefore(',').trim() }
    .take(34)
    .ifBlank { null }
}
fun formatHz(hz: Long?): String =
  when {
    hz == null -> "—"
    hz >= 1_000_000_000 -> String.format(Locale.US, "%.2f\u00A0GHz", hz / 1_000_000_000.0)
    hz >= 1_000_000 -> String.format(Locale.US, "%.0f\u00A0MHz", hz / 1_000_000.0)
    hz >= 1_000 -> String.format(Locale.US, "%.0f\u00A0kHz", hz / 1_000.0)
    else -> "$hz\u00A0Hz"
  }

fun formatKHz(khz: Long?): String =
  when {
    khz == null -> "—"
    khz >= 1_000_000 -> String.format(Locale.US, "%.2f\u00A0GHz", khz / 1_000_000.0)
    else -> String.format(Locale.US, "%.0f\u00A0MHz", khz / 1_000.0)
  }

fun formatBytes(bytes: Long?): String =
  when {
    bytes == null -> "—"
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f\u00A0GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.0f\u00A0MB", bytes / (1L shl 20).toDouble())
    else -> String.format(Locale.US, "%.0f\u00A0KB", bytes / 1024.0)
  }


/** Linux includes guest time in user/nice already. Only the first eight fields contribute. */
data class CpuTicks(val busy: Long, val idle: Long) {
  fun usageSince(previous: CpuTicks): Float? {
    val work = busy - previous.busy
    val rest = idle - previous.idle
    if (work < 0 || rest < 0 || work + rest <= 0) return null
    return 100f * work / (work + rest)
  }
}

fun parseCpuTicks(line: String): CpuTicks? {
  val fields = line.trim().split(Regex("\\s+"))
  if (fields.first() != "cpu" || fields.size < 5) return null
  val counts = fields.drop(1).take(8).map { it.toLongOrNull()?.takeIf { n -> n >= 0 } ?: return null }
  val idle = counts[3] + counts.getOrElse(4) { 0L }
  return CpuTicks(counts.sum() - idle, idle)
}

fun parseSensorPercent(text: String): Int? =
  text.trim().removeSuffix("%").trim().toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    ?.let { kotlin.math.round(it).toInt() }
