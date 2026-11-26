package com.example.helios.computer

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DiscoveredSimEndpoint(
    val serviceName: String,
    val host: String,
    val port: Int,
    val wsUrl: String,
    val isCloud: Boolean = false
)

data class MujocoBridgeStatus(
    val connected: Boolean = false,
    val activeUrl: String = "",
    val discovering: Boolean = false,
    val lastTelemetryAtMs: Long = 0L,
    val lastMessage: String = "Standby (Cloud wss:// or LAN mDNS auto-discovery)",
    val discoveredEndpoints: List<DiscoveredSimEndpoint> = emptyList()
)

/**
 * Zero-tunnel WebSocket bridge for cloud-hosted (`wss://`) and LAN mDNS auto-discovered
 * (`_helios-mujoco._tcp`) SO-ARM101 MuJoCo physics simulations.
 *
 * Works without `adb reverse` or hardcoded localhost tunnels; live joint telemetry feeds
 * directly back into [TwinPhysicsGate] while outgoing commands remain strictly fenced behind
 * the 500ms Monte Carlo CVaR safety verifier.
 */
class MujocoMotorBridge(
    private val context: Context,
    private val onTelemetryFrame: (TwinKinematicsState) -> Unit = {}
) {
    companion object {
        const val NSD_SERVICE_TYPE = "_helios-mujoco._tcp."
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(MujocoBridgeStatus())
    val status: StateFlow<MujocoBridgeStatus> = _status.asStateFlow()

    private var activeSocket: WebSocket? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun startLanDiscovery() {
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: run {
            _status.value = _status.value.copy(lastMessage = "NSD unavailable on this device")
            return
        }
        stopLanDiscovery()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _status.value = _status.value.copy(
                    discovering = true,
                    lastMessage = "Scanning LAN via mDNS ($NSD_SERVICE_TYPE)…"
                )
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    nsdManager.resolveService(
                        serviceInfo,
                        object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    resolved.hostAddresses.firstOrNull()?.hostAddress
                                } else {
                                    resolved.host?.hostAddress
                                } ?: return
                                val port = resolved.port.takeIf { it > 0 } ?: 8765
                                val wsUrl = "ws://$host:$port/ws"
                                val item = DiscoveredSimEndpoint(
                                    serviceName = resolved.serviceName,
                                    host = host,
                                    port = port,
                                    wsUrl = wsUrl,
                                    isCloud = false
                                )
                                val updated = (_status.value.discoveredEndpoints.filterNot { it.wsUrl == wsUrl } + item)
                                _status.value = _status.value.copy(
                                    discoveredEndpoints = updated,
                                    lastMessage = "Discovered ${resolved.serviceName} at $wsUrl"
                                )
                            }
                        }
                    )
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val filtered = _status.value.discoveredEndpoints.filterNot { it.serviceName == serviceInfo.serviceName }
                _status.value = _status.value.copy(discoveredEndpoints = filtered)
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _status.value = _status.value.copy(discovering = false)
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _status.value = _status.value.copy(
                    discovering = false,
                    lastMessage = "mDNS discovery start failed ($errorCode)"
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _status.value = _status.value.copy(discovering = false)
            }
        }

        runCatching {
            nsdManager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            discoveryListener = listener
        }.onFailure { err ->
            _status.value = _status.value.copy(
                discovering = false,
                lastMessage = "NSD discovery unavailable: ${err.localizedMessage ?: "error"}"
            )
        }
    }

    fun stopLanDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return
        runCatching { nsdManager.stopServiceDiscovery(listener) }
        _status.value = _status.value.copy(discovering = false)
    }

    fun connect(rawUrl: String) {
        val normalized = normalizeWsUrl(rawUrl)
        if (normalized.isBlank()) {
            _status.value = _status.value.copy(connected = false, lastMessage = "MuJoCo bridge URL is empty")
            return
        }
        disconnect()
        _status.value = _status.value.copy(
            connected = false,
            activeUrl = normalized,
            lastMessage = "Connecting to $normalized…"
        )
        val req = Request.Builder().url(normalized).build()
        activeSocket = client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _status.value = _status.value.copy(
                        connected = true,
                        activeUrl = normalized,
                        lastMessage = "Connected to SO-ARM101 MuJoCo bridge ($normalized)"
                    )
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    parseIncomingTelemetry(text)?.let { state ->
                        onTelemetryFrame(state)
                    }
                    _status.value = _status.value.copy(lastTelemetryAtMs = System.currentTimeMillis())
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _status.value = _status.value.copy(
                        connected = false,
                        lastMessage = "Bridge disconnected: ${t.localizedMessage ?: "socket error"}"
                    )
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _status.value = _status.value.copy(
                        connected = false,
                        lastMessage = "Bridge closed ($code${if (reason.isNotBlank()) ": $reason" else ""})"
                    )
                }
            }
        )
    }

    fun disconnect() {
        runCatching { activeSocket?.close(1000, "Operator disconnect") }
        activeSocket = null
        _status.value = _status.value.copy(connected = false)
    }

    /**
     * Dispatches verified joint waypoints strictly after [TwinPhysicsGate.runSafetyRehearsal] approves.
     */
    fun sendVerifiedTrajectory(
        targetJointsDeg: List<Float>,
        verdict: TwinSafetyVerdict
    ): Boolean {
        if (!verdict.approvedForActuator) return false
        val ws = activeSocket ?: return false
        val payload = JSONObject().apply {
            put("type", "so101_waypoint")
            put("joints_deg", JSONArray(targetJointsDeg.take(6)))
            put("cvar_risk", verdict.cvarRiskScore)
            put("receipt_cid", verdict.receiptCid ?: "")
            put("timestamp_ms", System.currentTimeMillis())
        }.toString()
        return ws.send(payload)
    }

    fun shutdown() {
        stopLanDiscovery()
        disconnect()
    }

    private fun normalizeWsUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
            trimmed.startsWith("wss://", ignoreCase = true) -> trimmed
            trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.removePrefix("https://")
            trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.removePrefix("http://")
            else -> "wss://$trimmed"
        }
    }

    private fun parseIncomingTelemetry(rawText: String): TwinKinematicsState? {
        return runCatching {
            val obj = JSONObject(rawText)
            val arr = obj.optJSONArray("joints_deg") ?: obj.optJSONArray("joints")
            val joints = if (arr != null && arr.length() >= 3) {
                (0 until arr.length()).map { arr.optDouble(it, 0.0).toFloat() }
            } else {
                listOf(-65f, 32f, -40f, 10f, 0f)
            }
            TwinKinematicsState(
                jointAnglesDeg = joints,
                endEffectorX = obj.optDouble("ee_x", 0.28).toFloat(),
                endEffectorY = obj.optDouble("ee_y", 0.14).toFloat(),
                endEffectorZ = obj.optDouble("ee_z", 0.24).toFloat(),
                imuPitchDeg = obj.optDouble("imu_pitch", 1.2).toFloat(),
                imuRollDeg = obj.optDouble("imu_roll", -0.5).toFloat(),
                peakTorqueNm = obj.optDouble("peak_torque_nm", 4.2).toFloat(),
                modeLabel = obj.optString("mode", "MuJoCo Live WebSocket")
            )
        }.getOrNull()
    }
}
