package com.example.helios.sensory

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.example.helios.computer.AgentFileSystem
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HardwareProprioception(
    val batteryPct: Int = 100,
    val isCharging: Boolean = true,
    val thermalLabel: String = "NOMINAL",
    val isThermalThrottled: Boolean = false,
    val networkKind: String = "WIFI",
    val lastOllamaLatencyMs: Long = 0L,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors(),
    val totalRamMb: Long = 0L,
    val availableStorageMb: Long = 0L,
    val capturedAtMs: Long = System.currentTimeMillis()
)

data class PrimitiveActionGraph(
    val activeSurface: String,
    val fsCwd: String,
    val workspaceFileCount: Int,
    val queuedTaskCount: Int,
    val pausedTaskCount: Int,
    val compactGraphText: String,
    val graphHashHex: String
)

/**
 * Layer 2 Sensory & Proprioception Monitor.
 * Reads real Android battery, thermal, and connectivity telemetry and compresses
 * active app/workspace state into a ~150-token Primitive Action Graph.
 */
class SensoryMonitor(
    private val context: Context,
    private val fileSystem: AgentFileSystem
) {
    private val appContext = context.applicationContext

    private val _telemetry = MutableStateFlow(sampleTelemetry(0L))
    val telemetry: StateFlow<HardwareProprioception> = _telemetry.asStateFlow()

    fun refreshTelemetry(lastOllamaLatencyMs: Long = _telemetry.value.lastOllamaLatencyMs): HardwareProprioception {
        val snap = sampleTelemetry(lastOllamaLatencyMs)
        _telemetry.value = snap
        return snap
    }

    private fun sampleTelemetry(ollamaLatencyMs: Long): HardwareProprioception {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100) / scale) else {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 100
        }
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val (thermalLabel, throttled) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "NOMINAL" to false
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT" to false
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE" to false
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE" to true
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL" to true
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY" to true
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN" to true
                else -> "NOMINAL" to false
            }
        } else {
            "NOMINAL" to false
        }

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkKind = runCatching {
            val active = cm?.activeNetwork ?: return@runCatching "OFFLINE"
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching "OFFLINE"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                else -> "ONLINE"
            }
        }.getOrDefault("ONLINE")

        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = runCatching {
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        }.getOrDefault(0L)

        val availableStorageMb = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)

        return HardwareProprioception(
            batteryPct = batteryPct.coerceIn(0, 100),
            isCharging = isCharging,
            thermalLabel = thermalLabel,
            isThermalThrottled = throttled,
            networkKind = networkKind,
            lastOllamaLatencyMs = ollamaLatencyMs,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            availableStorageMb = availableStorageMb
        )
    }

    suspend fun capturePrimitiveGraph(
        activeSurface: String,
        queuedTasks: Int,
        pausedTasks: Int,
        activeLeaseSummary: String
    ): PrimitiveActionGraph {
        val cwd = fileSystem.getCurrentVirtualPath()
        val entries = fileSystem.listDirectory(cwd)
        val compact = buildString {
            append("SURFACE[").append(activeSurface).append("] ")
            append("FS[cwd=").append(cwd).append(",entries=").append(entries.take(8).joinToString(",") { it.name }).append("] ")
            append("QUEUE[q=").append(queuedTasks).append(",paused=").append(pausedTasks).append("] ")
            if (activeLeaseSummary.isNotBlank()) {
                append(activeLeaseSummary)
            }
        }
        val hash = Blake3.toHex(Blake3.hash(compact.toByteArray(Charsets.UTF_8))).take(16)
        return PrimitiveActionGraph(
            activeSurface = activeSurface,
            fsCwd = cwd,
            workspaceFileCount = entries.size,
            queuedTaskCount = queuedTasks,
            pausedTaskCount = pausedTasks,
            compactGraphText = compact,
            graphHashHex = hash
        )
    }
}
