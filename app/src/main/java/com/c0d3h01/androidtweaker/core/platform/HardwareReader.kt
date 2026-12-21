package com.c0d3h01.androidtweaker.core.platform

import android.app.ActivityManager
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.battery.normalizeTempC
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the live device snapshot from Android APIs and sysfs, falling back to the shell. */
@Singleton
class HardwareReader @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val access: ShellAccess,
) {
  suspend fun read(): TelemetrySnapshot =
    withContext(Dispatchers.IO) {
      val root = access.current()?.runner
      val meminfo =
        runCatching { File("/proc/meminfo").readText() }.getOrNull()
          ?: root?.let { runner -> runCatching { runner.run("cat /proc/meminfo") }.getOrNull() }
      val memPair = meminfo?.let { parseMeminfo(it) }
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val mi = ActivityManager.MemoryInfo()
      am?.getMemoryInfo(mi)
      val total = if (mi.totalMem > 0) mi.totalMem else memPair?.first ?: 0L
      val available = if (mi.totalMem > 0) mi.availMem else memPair?.second ?: 0L
      val swapTotal = meminfo?.let { meminfoKb(it, "SwapTotal") }?.times(1024)
      val swapFree = meminfo?.let { meminfoKb(it, "SwapFree") }?.times(1024)
      val zram = runCatching { File("/sys/block/zram0/disksize").readText().trim().toLong() }.getOrNull()

      TelemetrySnapshot(
        capturedAt = System.currentTimeMillis(),
        device = readDevice(),
        cpu = CpuInfo(readCores(root)),
        gpu = readGpu(root),
        thermal = readThermal(root),
        memory =
          if (total > 0) {
            MemoryStats(
              totalBytes = total,
              availableBytes = available,
              swapTotalBytes = swapTotal,
              swapFreeBytes = swapFree,
              zramBytes = zram,
            )
          } else {
            null
          },
        storage = readStorage(),
      )
    }

  fun cpuTicks(): CpuTicks? {
    val line = runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }.getOrNull()
      ?: access.current()?.runner?.let { runCatching { it.run("head -n 1 /proc/stat") }.getOrNull() }
    return line?.let(::parseCpuTicks)
  }

  private fun readDevice(): DeviceInfo {
    val soc =
      when {
        Build.VERSION.SDK_INT >= 31 -> Build.SOC_MODEL.ifBlank { null }
        else -> null
      } ?: cpuinfoHardware() ?: Build.HARDWARE
    return DeviceInfo(
      manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() },
      model = Build.MODEL ?: "Android device",
      soc = soc,
      android = Build.VERSION.RELEASE ?: "—",
      sdk = Build.VERSION.SDK_INT,
      abi = Build.SUPPORTED_ABIS.firstOrNull(),
      kernel = System.getProperty("os.version"),
      securityPatch = Build.VERSION.SECURITY_PATCH?.ifBlank { null },
    )
  }

  private fun cpuinfoHardware(): String? =
    runCatching {
      File("/proc/cpuinfo")
        .useLines { lines ->
          lines
            .firstOrNull { it.startsWith("Hardware", true) }
            ?.substringAfter(':')
            ?.trim()
            ?.ifBlank { null }
        }
    }.getOrNull()

  private fun readCores(root: CommandRunner?): List<CoreSample> {
    val rootDir = File("/sys/devices/system/cpu")
    val dirs =
      rootDir
        .listFiles()
        ?.filter { it.isDirectory && it.name.matches(Regex("cpu\\d+")) }
        ?.sortedBy { it.name.removePrefix("cpu").toIntOrNull() ?: 0 }
        .orEmpty()
    if (dirs.isEmpty()) return readCoresViaShell(root)
    return dirs
      .map { dir ->
        val index = dir.name.removePrefix("cpu").toIntOrNull() ?: return@map null
        val freq = File(dir, "cpufreq")
        val cur =
          normalizeKHz(
            fileLong(File(freq, "scaling_cur_freq"))
              ?: fileLong(File(freq, "cpuinfo_cur_freq")),
          )
        val min =
          normalizeKHz(
            fileLong(File(freq, "cpuinfo_min_freq"))
              ?: fileLong(File(freq, "scaling_min_freq")),
          )
        val max =
          normalizeKHz(
            fileLong(File(freq, "cpuinfo_max_freq"))
              ?: fileLong(File(freq, "scaling_max_freq")),
          )
        val gov = fileText(File(freq, "scaling_governor"))
        val online =
          if (index == 0) {
            true
          } else {
            fileText(File(dir, "online"))?.trim() != "0"
          }
        CoreSample(
          index = index,
          online = online,
          curKHz = cur?.takeIf { it > 0 },
          minKHz = min,
          maxKHz = max,
          governor = gov,
        )
      }.filterNotNull()
  }

  /**
   * Fallback for devices where SELinux hides /sys/devices/system/cpu from the
   * app process. The shared root shell sees the same nodes.
   */
  private fun readCoresViaShell(root: CommandRunner?): List<CoreSample> {
    if (root == null) return emptyList()
    val out =
      runCatching {
        root.run(
          """
          for d in /sys/devices/system/cpu/cpu[0-9]*; do
            [ -d "${'$'}d" ] || continue
            i=${'$'}{d##*/cpu}
            p=${'$'}d/cpufreq
            online=1
            [ "${'$'}i" != "0" ] && [ -r "${'$'}d/online" ] && online=${'$'}(cat "${'$'}d/online" 2>/dev/null)
            cur=${'$'}(cat "${'$'}p/scaling_cur_freq" 2>/dev/null || cat "${'$'}p/cpuinfo_cur_freq" 2>/dev/null)
            min=${'$'}(cat "${'$'}p/cpuinfo_min_freq" 2>/dev/null || cat "${'$'}p/scaling_min_freq" 2>/dev/null)
            max=${'$'}(cat "${'$'}p/cpuinfo_max_freq" 2>/dev/null || cat "${'$'}p/scaling_max_freq" 2>/dev/null)
            gov=${'$'}(cat "${'$'}p/scaling_governor" 2>/dev/null)
            echo "${'$'}i|${'$'}online|${'$'}cur|${'$'}min|${'$'}max|${'$'}gov"
          done
          """.trimIndent(),
        )
      }.getOrNull() ?: return emptyList()
    return out
      .lines()
      .mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size < 6) return@mapNotNull null
        val index = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
        CoreSample(
          index = index,
          online = parts[1].trim() != "0",
          curKHz = normalizeKHz(parts[2].trim().toLongOrNull())?.takeIf { it > 0 },
          minKHz = normalizeKHz(parts[3].trim().toLongOrNull()),
          maxKHz = normalizeKHz(parts[4].trim().toLongOrNull()),
          governor = parts[5].trim().ifBlank { null },
        )
      }.sortedBy { it.index }
  }

  private fun readGpu(root: CommandRunner?): GpuInfo? {
    val dir = findGpuDir()
    if (dir == null) {
      return root?.let { readGpuViaShell(it) ?: rendererOnly(it) } ?: rendererOnly(null)
    }
    val devfreq = File(dir, "devfreq").takeIf { it.isDirectory } ?: dir

    fun first(vararg names: String): Long? = names.firstNotNullOfOrNull { fileLong(File(devfreq, it)) }
    val cur =
      first("cur_freq", "scaling_cur_freq", "gpu_clock", "clk")
        ?: fileLong(File(dir, "cur_freq"))
        ?: fileLong(File(dir, "gpu_clock"))
    val min = first("min_freq", "scaling_min_freq")
    val max = first("max_freq", "scaling_max_freq")
    val governor =
      fileText(File(devfreq, "governor"))
        ?: fileText(File(dir, "gpu_governor"))
        ?: fileText(File(dir, "governor"))
    val model =
      fileText(File(dir, "gpu_model"))
        ?: fileText(File(dir, "model"))
        ?: guessGpuModel(dir)
    val busy = listOf("gpu_busy_percentage", "utilization", "load").firstNotNullOfOrNull { name ->
      fileText(File(dir, name))?.let(::parseSensorPercent)
    } ?: fileText(File(dir, "gpubusy"))?.let(::gpuBusyPercent)
    val temp =
      fileLong(File(dir, "temp"))
        ?.let { normalizeTempC(it) }
    return GpuInfo(
      path = dir.absolutePath,
      model = model ?: renderer(root),
      curHz = normalizeHz(cur),
      minHz = normalizeHz(min),
      maxHz = normalizeHz(max),
      governor = governor,
      busyPercent = busy?.takeIf { it in 0..100 },
      tempC = temp,
    )
  }

  private fun readGpuViaShell(root: CommandRunner): GpuInfo? {
    val out =
      runCatching {
        root.run(
          """
          for p in /sys/class/kgsl/kgsl-3d0 /sys/devices/platform/kgsl-3d0.0/kgsl/kgsl-3d0 /sys/kernel/gpu /sys/class/devfreq/* /sys/devices/platform/*gpu* /sys/devices/platform/*mali* /sys/devices/platform/soc/*gpu* /sys/devices/platform/soc/*mali*; do
            [ -d "${'$'}p" ] || continue
            case "${'$'}p" in *gpu*|*mali*|*kgsl*) ;; *) continue ;; esac
            echo "PATH=${'$'}p"
            for f in gpu_model model devfreq/cur_freq cur_freq devfreq/min_freq min_freq devfreq/max_freq max_freq devfreq/governor governor gpu_governor gpu_busy_percentage utilization load gpubusy gpu_clock clk temp; do
              [ -e "${'$'}p/${'$'}f" ] && echo "${'$'}f=${'$'}(cat "${'$'}p/${'$'}f" 2>/dev/null)"
            done
            break
          done
          """.trimIndent(),
        )
      }.getOrNull() ?: return null
    val fields =
      out
        .lines()
        .mapNotNull { line ->
          val at = line.indexOf('=')
          if (at <= 0) null else line.substring(0, at) to line.substring(at + 1).trim()
        }.toMap()
    if (fields.isEmpty()) return null
    val path = fields["PATH"]

    fun first(vararg keys: String): Long? = keys.firstNotNullOfOrNull { fields[it]?.toLongOrNull() }
    return GpuInfo(
      path = path,
      model =
        fields["gpu_model"]
          ?: fields["model"]
          ?: path?.let { p ->
            if (p.contains("kgsl")) {
              "Adreno"
            } else if (p.contains("mali")) {
              "Mali"
            } else {
              null
            }
          }
          ?: renderer(root),
      curHz = normalizeHz(first("devfreq/cur_freq", "cur_freq", "gpu_clock", "clk")),
      minHz = normalizeHz(first("devfreq/min_freq", "min_freq")),
      maxHz = normalizeHz(first("devfreq/max_freq", "max_freq")),
      governor = fields["devfreq/governor"] ?: fields["gpu_governor"] ?: fields["governor"],
      busyPercent =
        listOf("gpu_busy_percentage", "utilization", "load").firstNotNullOfOrNull { fields[it]?.let(::parseSensorPercent) }
          ?: fields["gpubusy"]?.let(::gpuBusyPercent),
      tempC = fields["temp"]?.toLongOrNull()?.let { normalizeTempC(it) },
    )
  }

  private fun findGpuDir(): File? {
    val direct =
      listOf(
        "/sys/class/kgsl/kgsl-3d0",
        "/sys/devices/platform/kgsl-3d0.0/kgsl/kgsl-3d0",
        "/sys/kernel/gpu",
        "/sys/class/misc/mali0/device",
        "/sys/devices/platform/gpusysfs",
        "/sys/devices/platform/soc/13000000.mali",
        "/sys/class/devfreq/mali",
      ).map(::File).firstOrNull { it.isDirectory }
    if (direct != null) return direct
    for (base in listOf("/sys/class/devfreq", "/sys/devices/platform", "/sys/devices/platform/soc")) {
      File(base)
        .listFiles()
        ?.firstOrNull { file ->
          val name = file.name.lowercase()
          name.contains("gpu") || name.contains("mali") || name.contains("kgsl")
        }?.let { dir ->
          File(dir, "devfreq").takeIf { it.isDirectory }?.let { return it }
          return dir
        }
    }
    return null
  }


  @Volatile private var gpuRendererCache: String? = null

  /** Renderer identity from SurfaceFlinger when the kernel exposes no GPU node. */
  private fun renderer(root: CommandRunner?): String? {
    gpuRendererCache?.let { return it }
    val runner = root ?: return null
    val out =
      runCatching {
        runner.run("dumpsys SurfaceFlinger 2>/dev/null | grep -m1 'GLES:' || getprop ro.hardware.egl")
      }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
    val text =
      out.lineSequence().firstOrNull { it.contains("GLES:", true) }?.substringAfter("GLES:")?.trim()
        ?: out.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        ?: return null
    val model = gpuRendererName(text) ?: return null
    gpuRendererCache = model
    return model
  }

  private fun rendererOnly(root: CommandRunner?): GpuInfo? {
    val model = renderer(root) ?: return null
    return GpuInfo(
      path = null,
      model = model,
      curHz = null,
      minHz = null,
      maxHz = null,
      governor = null,
      busyPercent = null,
      tempC = null,
    )
  }


  private fun guessGpuModel(dir: File): String? {
    val p = dir.absolutePath.lowercase()
    return when {
      p.contains("kgsl") -> "Adreno"
      p.contains("mali") -> "Mali"
      else -> null
    }
  }

  private fun readThermal(root: CommandRunner?): List<ThermalZone> {
    val zones =
      File("/sys/class/thermal")
        .listFiles()
        ?.filter { it.name.startsWith("thermal_zone") }
        .orEmpty()
    var readings =
      zones.mapNotNull { zone ->
        val type = fileText(File(zone, "type")) ?: return@mapNotNull null
        val raw = fileLong(File(zone, "temp")) ?: return@mapNotNull null
        val temp = normalizeTempC(raw) ?: return@mapNotNull null
        type to temp
      }
    if (readings.isEmpty() && root != null) {
      readings =
        runCatching {
          root.run(
            """
            for z in /sys/class/thermal/thermal_zone*; do
              t=${'$'}(cat "${'$'}z/type" 2>/dev/null)
              v=${'$'}(cat "${'$'}z/temp" 2>/dev/null)
              [ -n "${'$'}t" ] && [ -n "${'$'}v" ] && echo "${'$'}t|${'$'}v"
            done
            """.trimIndent(),
          )
        }.getOrDefault("")
          .lines()
          .mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 2) return@mapNotNull null
            val temp = normalizeTempC(parts[1].trim().toLongOrNull() ?: return@mapNotNull null) ?: return@mapNotNull null
            parts[0].trim() to temp
          }
    }
    return rankThermalZones(readings)
  }

  private fun readStorage(): StorageStats? =
    runCatching {
      val stat = StatFs(Environment.getDataDirectory().absolutePath)
      StorageStats(totalBytes = stat.totalBytes, availableBytes = stat.availableBytes)
    }.getOrNull()

  private fun fileText(file: File): String? = runCatching { file.readText().trim().ifBlank { null } }.getOrNull()

  private fun fileLong(file: File): Long? = runCatching { file.readText().trim().toLongOrNull() }.getOrNull()
}
