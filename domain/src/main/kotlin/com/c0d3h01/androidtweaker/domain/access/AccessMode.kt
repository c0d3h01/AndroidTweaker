package com.c0d3h01.androidtweaker.domain.access

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/**
 * The privileged backend currently available. Persisted by [name], so entries
 * must never be renamed.
 */
enum class AccessMode(
  /** Root-equivalent: may write sysfs, apply profiles and hold charging. */
  val isRoot: Boolean,
  /** Any shell at all: may run `settings`, `cmd`, `pm`. */
  val hasShell: Boolean,
) {
  ROOT(isRoot = true, hasShell = true),
  SHIZUKU_ROOT(isRoot = true, hasShell = true),
  SHIZUKU(isRoot = false, hasShell = true),
  NONE(isRoot = false, hasShell = false),
  ;

  companion object {
    fun fromName(name: String?): AccessMode? = entries.firstOrNull { it.name == name }

    /** Shizuku reports the uid of the process it spawns for us. */
    fun forShizukuUid(uid: Int): AccessMode = when (uid) {
      0 -> SHIZUKU_ROOT
      2000 -> SHIZUKU
      else -> NONE
    }
  }
}

/** Root manager details shown in settings and diagnostics. */
@Serializable
data class RootInfo(
  val granted: Boolean,
  val manager: String? = null,
  val managerVersion: String? = null,
  val selinux: String? = null,
  val suPath: String? = null,
  val error: String? = null,
) {
  companion object {
    /** Parses the output of the probe script run in the root shell. */
    fun parseProbe(output: String): RootInfo = output.asked("rootInfo")

    val PROBE_SCRIPT: String =
      """
      printf 'selinux=%s\n' "${'$'}(getenforce 2>/dev/null)"
      printf 'su=%s\n' "${'$'}(command -v su 2>/dev/null)"
      if [ -d /data/adb/ksu ]; then
        echo "KernelSU"
        if [ -x /data/adb/ksu/bin/ksud ]; then /data/adb/ksu/bin/ksud -V 2>/dev/null; elif [ -x /data/adb/ksud ]; then /data/adb/ksud -V 2>/dev/null; fi
      elif [ -d /data/adb/magisk ]; then
        echo "Magisk"
        if [ -x /data/adb/magisk/magisk ]; then /data/adb/magisk/magisk -v 2>/dev/null; else magisk -v 2>/dev/null; fi
      elif [ -d /data/adb/ap ] || [ -d /data/adb/apatch ]; then
        echo "APatch"
        if [ -x /data/adb/apd ]; then /data/adb/apd -V 2>/dev/null; elif [ -x /data/adb/ap/bin/apd ]; then /data/adb/ap/bin/apd -V 2>/dev/null; fi
      else
        echo "Root"
      fi
      """.trimIndent()
  }
}
