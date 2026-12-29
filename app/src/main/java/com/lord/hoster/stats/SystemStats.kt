package com.lord.hoster.stats

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Static CPU identification. Each field is null when Android or the kernel does not report it.
 * Nothing here is inferred from the device name.
 */
data class CpuInfo(
    /** Per-CPU model name from /proc/cpuinfo ("model name"). Often absent on ARM kernels. */
    val processor: String?,
    /** "Hardware" line from /proc/cpuinfo. Usually the board or SoC, not the CPU core model. */
    val hardware: String?,
    /** Build.SOC_MODEL on Android 12+ when reported. */
    val socModel: String?,
    /** Primary ABI the OS runs apps with, e.g. arm64-v8a. Reports the app ABI, not the physical CPU design. */
    val architecture: String?,
    /** Logical processors visible to this process. */
    val logicalCores: Int,
)

/** Live CPU utilization. Null values mean "not measured yet" or "not measurable". */
data class CpuUsage(
    /** Whole-system utilization from consecutive /proc/stat samples. */
    val systemPercent: Float?,
    /** False when /proc/stat cannot be read on this device. */
    val systemAvailable: Boolean,
    /** HOSTER's own process share, normalised to all logical cores (0-100). */
    val appPercent: Float?,
)

data class SystemStats(
    val cpu: CpuInfo,
    val usage: CpuUsage,
    val gpu: GpuProbe.Identity,
    val ramTotal: Long,
    val ramUsed: Long,
    val ramAvailable: Long,
    val storageTotal: Long,
    val storageUsed: Long,
    val storageAvailable: Long,
)

/**
 * Reads hardware telemetry. Not thread-safe: one instance is used by one coroutine at a time.
 *
 * System CPU uses the aggregate "cpu" line of /proc/stat. Utilization is the change in busy time
 * divided by the change in total time between two samples. The first sample only sets the baseline.
 *
 * HOSTER CPU uses Process.getElapsedCpuTime() and SystemClock.elapsedRealtime(). The value is
 * this process's CPU time divided by wall time times the logical core count. It is labelled
 * separately and never presented as system-wide load.
 */
class SystemStatsReader(private val context: Context) {

    private val cpuInfo: CpuInfo by lazy { readCpuInfo() }

    private var prevTotal = -1L
    private var prevIdle = -1L
    private var prevAppCpuMs = -1L
    private var prevWallMs = -1L
    private var lastSampleWallMs = -1L

    fun read(intervalMs: Long): SystemStats {
        val now = SystemClock.elapsedRealtime()
        // After a long pause (for example, the app was in the background), the old baselines
        // span too much time to describe current load. Start over instead.
        if (lastSampleWallMs >= 0 && now - lastSampleWallMs > intervalMs * 3) resetBaselines()
        lastSampleWallMs = now

        val (systemPercent, systemAvailable) = readSystemCpu()
        val appPercent = readAppCpu(now)

        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)

        val storage = StatFs(Environment.getDataDirectory().path)
        val storageTotal = storage.totalBytes
        val storageAvailable = storage.availableBytes

        return SystemStats(
            cpu = cpuInfo,
            usage = CpuUsage(systemPercent, systemAvailable, appPercent),
            gpu = GpuProbe.identify(),
            ramTotal = memory.totalMem,
            ramUsed = memory.totalMem - memory.availMem,
            ramAvailable = memory.availMem,
            storageTotal = storageTotal,
            storageUsed = storageTotal - storageAvailable,
            storageAvailable = storageAvailable,
        )
    }

    private fun resetBaselines() {
        prevTotal = -1L
        prevIdle = -1L
        prevAppCpuMs = -1L
        prevWallMs = -1L
    }

    /** Returns (percent or null, whether /proc/stat is readable). */
    private fun readSystemCpu(): Pair<Float?, Boolean> {
        val line: String? = try {
            File("/proc/stat").useLines { lines -> lines.firstOrNull { it.startsWith("cpu ") } }
        } catch (_: Exception) {
            null
        }
        if (line == null) return null to false

        // Fields: user nice system idle iowait irq softirq steal [guest guest_nice].
        // Guest time is already counted in user, so only the first eight fields form the total.
        val values = line.trim().split(WHITESPACE).drop(1).mapNotNull { it.toLongOrNull() }
        if (values.size < 5) return null to false

        val total = values.take(8).sum()
        val idle = values[3] + values[4] // idle + iowait
        if (total <= 0L || idle < 0L || idle > total) return null to true

        val previousTotal = prevTotal
        val previousIdle = prevIdle
        prevTotal = total
        prevIdle = idle
        if (previousTotal < 0L) return null to true // first sample: baseline only

        val deltaTotal = total - previousTotal
        val deltaIdle = idle - previousIdle
        // Negative deltas mean the counters reset (for example, after a kernel reboot). Discard this sample.
        if (deltaTotal <= 0L || deltaIdle < 0L || deltaIdle > deltaTotal) return null to true

        val busy = deltaTotal - deltaIdle
        return (100f * busy / deltaTotal).coerceIn(0f, 100f) to true
    }

    /** HOSTER process CPU share, normalised to all logical cores. Returns null for the first sample or on failure. */
    private fun readAppCpu(wallNow: Long): Float? {
        val cpuMs = try {
            Process.getElapsedCpuTime()
        } catch (_: RuntimeException) {
            return null
        }
        val previousCpu = prevAppCpuMs
        val previousWall = prevWallMs
        prevAppCpuMs = cpuMs
        prevWallMs = wallNow
        if (previousCpu < 0L || previousWall < 0L) return null

        val deltaWall = wallNow - previousWall
        val deltaCpu = cpuMs - previousCpu
        if (deltaWall <= 0L || deltaCpu < 0L) return null

        val cores = cpuInfo.logicalCores.coerceAtLeast(1)
        return (100f * deltaCpu / (deltaWall.toFloat() * cores)).coerceIn(0f, 100f)
    }

    private fun readCpuInfo(): CpuInfo {
        var processor: String? = null
        var hardware: String? = null
        try {
            File("/proc/cpuinfo").useLines { lines ->
                for (line in lines) {
                    if (processor == null && line.startsWith("model name")) {
                        processor = line.substringAfter(':').trim().ifEmpty { null }
                    } else if (hardware == null && line.startsWith("Hardware")) {
                        hardware = line.substringAfter(':').trim().ifEmpty { null }
                    }
                }
            }
        } catch (_: Exception) {
            // Not readable on this device. The fields stay null.
        }

        val socModel = if (Build.VERSION.SDK_INT >= 31) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
        } else {
            null
        }

        return CpuInfo(
            processor = processor,
            hardware = hardware,
            socModel = socModel,
            architecture = Build.SUPPORTED_ABIS.firstOrNull(),
            logicalCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
        )
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}

/**
 * Emits a fresh [SystemStats] every [refreshMillis] while the screen is resumed.
 * Sampling pauses in the background, and the baselines reset after a long pause.
 */
@Composable
fun rememberSystemStats(refreshMillis: Long): State<SystemStats?> {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val reader = remember(context) { SystemStatsReader(context) }
    return produceState<SystemStats?>(initialValue = null, reader, refreshMillis, lifecycleOwner) {
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                value = withContext(Dispatchers.Default) { reader.read(refreshMillis) }
            }
            delay(refreshMillis)
        }
    }
}
