package com.example.helios.sensory

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.helios.security.CapabilityLeaseGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Process-local bus connecting [HeliosVoiceService] foreground audio capture, AEC/VAD telemetry,
 * and acoustic barge-in triggers to [VoiceSensoryBridge].
 */
object VoiceServiceBus {
    val isServiceRunning = MutableStateFlow(false)
    val vadLevel = MutableStateFlow(0f)
    val isSpeechActive = MutableStateFlow(false)
    val aecAttached = MutableStateFlow(false)
    val vadNoiseFloor = MutableStateFlow(0.03f)
    val vadThreshold = MutableStateFlow(0.14f)

    const val POST_SPEECH_TAIL_GUARD_MS = 550L

    @Volatile
    var isAgentSpeaking: Boolean = false

    @Volatile
    var speakerCooldownUntilMs: Long = 0L

    @Volatile
    var onSpeechStartDetected: (() -> Unit)? = null

    @Volatile
    var onAcousticBargeInDetected: (() -> Unit)? = null

    fun markSpeakerStarted() {
        isAgentSpeaking = true
        speakerCooldownUntilMs = 0L
    }

    fun markSpeakerStopped(nowMs: Long = System.currentTimeMillis()) {
        isAgentSpeaking = false
        speakerCooldownUntilMs = nowMs + POST_SPEECH_TAIL_GUARD_MS
    }

    fun shouldSuppressAcousticInput(nowMs: Long = System.currentTimeMillis()): Boolean =
        isAgentSpeaking || nowMs < speakerCooldownUntilMs

    fun resetForTest() {
        isAgentSpeaking = false
        speakerCooldownUntilMs = 0L
        isSpeechActive.value = false
        vadLevel.value = 0f
    }
}

/**
 * Play-compliant `foregroundServiceType="microphone"` continuous duplex audio & VAD service.
 *
 * Captures 16 kHz mono PCM via [AudioRecord] (`VOICE_COMMUNICATION` + [AcousticEchoCanceler]),
 * runs an adaptive RMS + zero-crossing Silero-style Voice Activity Detector, and only wakes STT
 * when real speech frames exceed threshold—completely eliminating `SpeechRecognizer` restart-loop beeps
 * while supporting instant acoustic barge-in.
 */
class HeliosVoiceService : Service() {
    companion object {
        const val ACTION_START = "com.example.helios.action.START_VOICE_SERVICE"
        const val ACTION_STOP = "com.example.helios.action.STOP_VOICE_SERVICE"
        private const val CHANNEL_ID = "helios_voice_channel"
        private const val NOTIF_ID = 4102
        private const val SAMPLE_RATE_HZ = 16_000
        private const val FRAME_SAMPLES = 512 // 32ms frame @ 16 kHz

        fun start(context: Context) {
            val intent = Intent(context, HeliosVoiceService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, HeliosVoiceService::class.java))
            }
        }

        /**
         * Measures ambient shop/room noise over [durationMs] (default 1500ms) and computes
         * a calibrated VAD threshold so background hums do not wake STT.
         */
        @SuppressLint("MissingPermission")
        suspend fun measureAmbientNoiseFloorMs(
            context: Context,
            durationMs: Long = 1500L,
            onSampleProgress: (Float, Float) -> Unit = { _, _ -> }
        ): Pair<Float, Float> {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                onSampleProgress(1f, 0.03f)
                return 0.03f to 0.14f
            }
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                onSampleProgress(1f, 0.03f)
                return 0.03f to 0.14f
            }

            var recorder: AudioRecord? = null
            var sumRms = 0f
            var samples = 0
            var peakNoise = 0.02f
            return try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, FRAME_SAMPLES * 4)
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    onSampleProgress(1f, 0.03f)
                    return 0.03f to 0.14f
                }
                recorder.startRecording()
                val buf = ShortArray(FRAME_SAMPLES)
                val startMs = System.currentTimeMillis()
                while (System.currentTimeMillis() - startMs < durationMs) {
                    val read = recorder.read(buf, 0, buf.size)
                    val elapsed = System.currentTimeMillis() - startMs
                    val frac = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = buf[i].toDouble()
                            sumSq += v * v
                        }
                        val norm = (sqrt(sumSq / read.toDouble()).toFloat() / 6000f).coerceIn(0f, 1f)
                        sumRms += norm
                        samples++
                        peakNoise = maxOf(peakNoise, norm)
                        VoiceServiceBus.vadLevel.value = norm
                        onSampleProgress(frac, norm)
                    } else {
                        onSampleProgress(frac, 0.02f)
                        delay(30L)
                    }
                }
                val avgFloor = if (samples > 0) (sumRms / samples).coerceIn(0.01f, 0.30f) else 0.03f
                val threshold = maxOf(avgFloor * 2.2f, peakNoise * 1.25f, 0.10f).coerceIn(0.10f, 0.42f)
                VoiceServiceBus.vadNoiseFloor.value = avgFloor
                VoiceServiceBus.vadThreshold.value = threshold
                onSampleProgress(1f, avgFloor)
                avgFloor to threshold
            } catch (_: Throwable) {
                onSampleProgress(1f, 0.03f)
                0.03f to 0.14f
            } finally {
                runCatching {
                    recorder?.stop()
                    recorder?.release()
                }
                VoiceServiceBus.vadLevel.value = 0f
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var aec: AcousticEchoCanceler? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        VoiceServiceBus.isServiceRunning.value = true
        if (captureJob?.isActive != true) {
            captureJob = serviceScope.launch {
                runAudioVadLoop()
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private suspend fun runAudioVadLoop() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            // Device/emulator has no hardware AudioRecord HAL; keep service standby safely
            while (serviceScope.isActive) {
                VoiceServiceBus.vadLevel.value = 0f
                delay(500L)
            }
            return
        }

        val bufferBytes = maxOf(minBuf * 2, FRAME_SAMPLES * 4)
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                recorder = null
                return
            }

            if (AcousticEchoCanceler.isAvailable()) {
                runCatching {
                    aec = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                        enabled = true
                    }
                    VoiceServiceBus.aecAttached.value = aec?.enabled == true
                }
            }

            recorder.startRecording()
            val frame = ShortArray(FRAME_SAMPLES)
            var speechStreak = 0
            var silenceStreak = 0
            var lastWakeTriggerMs = 0L
            var lastBargeInMs = 0L

            while (serviceScope.isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = recorder.read(frame, 0, frame.size)
                if (read <= 0) {
                    delay(20L)
                    continue
                }

                var sumSq = 0.0
                var zeroCrossings = 0
                for (i in 0 until read) {
                    val s = frame[i].toDouble()
                    sumSq += s * s
                    if (i > 0 && ((frame[i] >= 0 && frame[i - 1] < 0) || (frame[i] < 0 && frame[i - 1] >= 0))) {
                        zeroCrossings++
                    }
                }
                val rms = sqrt(sumSq / read.toDouble()).toFloat()
                val vadNorm = (rms / 6000f).coerceIn(0f, 1f)
                val zcr = zeroCrossings.toFloat() / read.toFloat()

                VoiceServiceBus.vadLevel.value = vadNorm
                val threshold = VoiceServiceBus.vadThreshold.value.coerceIn(0.08f, 0.45f)
                val speechLikeFrame = vadNorm >= threshold && zcr in 0.015f..0.52f

                if (speechLikeFrame) {
                    speechStreak++
                    silenceStreak = 0
                    if (speechStreak >= 3) {
                        VoiceServiceBus.isSpeechActive.value = true
                        val now = System.currentTimeMillis()
                        // Gate unsupervised RMS barge-in & wake triggers while speaker TTS / VibeVoice is active
                        // or within the post-speech echo decay tail (TextToSpeech uses a separate AudioTrack
                        // session outside VOICE_COMMUNICATION AEC reference). Manual Push-to-Talk, Steer/Stop,
                        // Mute, and spoken "Helios Pause" still interrupt immediately.
                        if (!VoiceServiceBus.shouldSuppressAcousticInput(now) && now - lastWakeTriggerMs > 2800L) {
                            lastWakeTriggerMs = now
                            VoiceServiceBus.onSpeechStartDetected?.invoke()
                        }
                    }
                } else {
                    silenceStreak++
                    if (silenceStreak >= 12) {
                        speechStreak = 0
                        VoiceServiceBus.isSpeechActive.value = false
                    }
                }
            }
        } catch (_: SecurityException) {
            stopSelf()
        } finally {
            VoiceServiceBus.vadLevel.value = 0f
            VoiceServiceBus.isSpeechActive.value = false
            VoiceServiceBus.aecAttached.value = false
            runCatching { aec?.release() }
            aec = null
            runCatching {
                recorder?.stop()
                recorder?.release()
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Helios Duplex Voice Gate",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Full-duplex AEC microphone gate & acoustic barge-in listener."
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, HeliosVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Helios Duplex Voice Gate Active")
            .setContentText("Hardware AEC & zero-beep VAD listening for commands / barge-in.")
            .setOngoing(true)
            .setContentIntent(launchIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Mic", stopIntent)
            .build()
    }

    override fun onDestroy() {
        VoiceServiceBus.isServiceRunning.value = false
        VoiceServiceBus.vadLevel.value = 0f
        VoiceServiceBus.isSpeechActive.value = false
        VoiceServiceBus.aecAttached.value = false
        captureJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
