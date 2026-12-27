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
import java.util.Collections
import java.util.EnumSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the live device snapshot from Android APIs and kernel files. Files that
 * Android hides from apps come from the connected shell, all in one command.
 */
@Singleton
class HardwareReader @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val access: ShellAccess,
) {
  /** Kernel files that belong together, as `<dir>/<file>`; a [dir] may hold wildcards. */
  private enum class Group(val dirs: List<String>, val files: List<String>) {
    CORES(listOf("$CPU_ROOT/cpu[0-9]*"), CORE_FILES),
    THERMAL(listOf("$THERMAL_ROOT/thermal_zone*"), THERMAL_FILES),
    GPU(
      listOf(
        "/sys/class/kgsl/kgsl-3d0", "/sys/devices/platform/kgsl-3d0.0/kgsl/kgsl-3d0", "/sys/kernel/gpu", "/sys/class/misc/mali0/device",
        "/sys/devices/platform/gpusysfs",
      ) + listOf("/sys/class/devfreq", "/sys/devices/platform", "/sys/devices/platform/soc").flatMap { base ->
        listOf("$base/*gpu*", "$base/*mali*", "$base/*kgsl*")
      },
      GPU_FILES,
    ),
    TICKS(listOf("/proc"), listOf("stat")),
    ;

    fun isUseful(values: Map<String, String>): Boolean = when (this) {
      CORES -> values.keys.any { it.endsWith("cur_freq") }
      THERMAL -> values.keys.any { it.endsWith("/temp") }
      GPU -> values.keys.any { it.endsWith("cur_freq") || it.endsWith("clock") || it.endsWith("/clk") || it.endsWith("busy") || it.endsWith("percentage") }
      TICKS -> values.isNotEmpty()
    }
  }

  /** Groups the app itself cannot read. Which ones doesn't change while it runs. */
  private val hidden = Collections.synchronizedSet(EnumSet.noneOf(Group::class.java))
  @Volatile private var gpuDir: String? = null
  @Volatile private var lastFromShell: Map<String, String> = emptyMap()
  private val device by lazy(::readDevice)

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

      val values = kernelValues(root)
      TelemetrySnapshot(
        capturedAt = System.currentTimeMillis(),
        device = device,
        cpu = CpuInfo(coresFrom(values)),
        gpu = gpu(values) ?: rendererOnly(root),
        thermal = thermalFrom(values, ::normalizeTempC),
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
        ticks = values[CPU_TICKS]?.let(::parseCpuTicks),
      )
    }

  /** The CPU governors to choose from, or none when neither the app nor the shell can read them. */
  suspend fun governors(): List<String> = withContext(Dispatchers.IO) {
    val cores = "$CPU_ROOT/cpu[0-9]*"
    val lines = expand(cores).mapNotNull { firstLine(File(it, GOVERNORS_FILE)) }.ifEmpty {
      val shell = access.current()?.runner ?: return@withContext emptyList()
      runCatching { KernelFiles.parse(shell.run(KernelFiles.script(listOf("$cores/$GOVERNORS_FILE")))).values }.getOrDefault(emptyList())
    }
    governorsFrom(lines)
  }

  private fun kernelValues(shell: CommandRunner?): Map<String, String> {
    val values = linkedMapOf<String, String>()
    val ask = mutableListOf<Group>()
    for (group in Group.entries) {
      if (shell != null && group in hidden) {
        ask += group
        continue
      }
      val read = readDirectly(group)
      if (shell == null || group.isUseful(read)) values += read
      else {
        hidden += group
        ask += group
      }
    }
    if (shell == null || ask.isEmpty()) return values
    val patterns = ask.flatMap { group -> dirsOf(group).flatMap { dir -> group.files.map { "$dir/$it" } } }
    // While a tweak runs, the last values stay on screen instead of the screen waiting for it.
    runCatching { shell.runIfFree(KernelFiles.script(patterns)) }.getOrDefault("")?.let { lastFromShell = KernelFiles.parse(it) }
    return values + lastFromShell
  }

  private fun dirsOf(group: Group): List<String> = gpuDir?.takeIf { group == Group.GPU }?.let(::listOf) ?: group.dirs

  private fun readDirectly(group: Group): Map<String, String> {
    val values = linkedMapOf<String, String>()
    for (dir in dirsOf(group).flatMap(::expand)) {
      for (name in group.files) firstLine(File(dir, name))?.let { values["$dir/$name"] = it }
    }
    return values
  }

  /** The folders that match the wildcards in the last part of [pattern]. */
  private fun expand(pattern: String): List<String> {
    if ('*' !in pattern) return listOf(pattern)
    val name = Regex(pattern.substringAfterLast('/').replace("*", ".*"))
    return File(pattern.substringBeforeLast('/')).list().orEmpty().filter(name::matches).sorted().map { "${pattern.substringBeforeLast('/')}/$it" }
  }

  private fun firstLine(file: File): String? =
    runCatching { file.bufferedReader().use { it.readLine() }?.trim()?.ifBlank { null } }.getOrNull()

  private fun gpu(values: Map<String, String>): GpuInfo? {
    val dirs = gpuDir?.let(::listOf) ?: values.keys.filterNot { it.startsWith(CPU_ROOT) || it.startsWith(THERMAL_ROOT) || it == CPU_TICKS }
      .map { path -> GPU_FILES.filter { path.endsWith("/$it") }.maxByOrNull { it.length }?.let { path.removeSuffix("/$it") } ?: path }.distinct()
    val found = dirs.map { dir -> dir to values.filterKeys { it.startsWith("$dir/") }.mapKeys { it.key.removePrefix("$dir/") } }
    val (dir, files) = found.firstOrNull { (dir, files) -> Group.GPU.isUseful(files.mapKeys { "$dir/${it.key}" }) } ?: found.firstOrNull() ?: return null
    if (Group.GPU.isUseful(files.mapKeys { "$dir/${it.key}" })) gpuDir = dir
    val info = gpuFrom(dir, files, ::normalizeTempC)
    return if (info.model != null) info else info.copy(model = renderer(access.current()?.runner))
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

  @Volatile private var gpuRendererCache: String? = null
  @Volatile private var rendererAskedOf: CommandRunner? = null

  /** Renderer identity from SurfaceFlinger when the kernel exposes no GPU node. */
  private fun renderer(root: CommandRunner?): String? {
    gpuRendererCache?.let { return it }
    val runner = root?.takeIf { it !== rendererAskedOf } ?: return null
    rendererAskedOf = runner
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


  private fun readStorage(): StorageStats? =
    runCatching {
      val stat = StatFs(Environment.getDataDirectory().absolutePath)
      StorageStats(totalBytes = stat.totalBytes, availableBytes = stat.availableBytes)
    }.getOrNull()
}
