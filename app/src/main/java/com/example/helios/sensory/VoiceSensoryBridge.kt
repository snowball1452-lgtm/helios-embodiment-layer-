package com.example.helios.sensory

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.helios.agent.HeliosToolSchemas
import com.example.helios.ai.GeminiCarbonClient
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.security.VaultAliases
import com.example.helios.substrate.ReflexAction
import com.example.helios.substrate.ReflexArcTable
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class VoicePipelineMode(val label: String) {
    IDLE("Voice Standby"),
    WAKE_ARMED("Duplex VAD Gate"),
    ACTIVE_STT("Listening…"),
    SPEAKING("Speaking"),
    LIVE_AUDIO("Gemini Live"),
    MUTED("Voice Muted")
}

data class VoiceBridgeUiState(
    val mode: VoicePipelineMode = VoicePipelineMode.IDLE,
    val wakeWordEnabled: Boolean = false,
    val ttsEnabled: Boolean = true,
    val hasMicPermission: Boolean = false,
    val partialTranscript: String = "",
    val lastTriggerLabel: String = "",
    val lastSpokenSentence: String = "",
    val engineLabel: String = "Android TTS",
    val vadLevel: Float = 0f,
    val isSpeechActive: Boolean = false,
    val aecAttached: Boolean = false,
    val foregroundServiceActive: Boolean = false,
    val geminiLiveEnabled: Boolean = false,
    val geminiLiveConnected: Boolean = false,
    val echoGateActive: Boolean = false,
    val ttsEngineAvailable: Boolean = true,
    val error: String? = null
)

/**
 * Layer 2 & Layer 3 Embodied Full-Duplex Voice Bridge:
 * - Stage A (Zero-Beep Duplex): [HeliosVoiceService] (`foregroundServiceType="microphone"`) captures
 *   16 kHz mono PCM with hardware [android.media.audiofx.AcousticEchoCanceler] + RMS/ZCR VAD, waking
 *   STT only on real speech frames and firing acoustic barge-in immediately during TTS playback.
 * - Pre-Cortex 256-D Gate: [GemmaJudgmentDaemon] squelches ambient noise or jumps Layer 2 -> Layer 3 (<15ms).
 * - Stage B: Bidirectional Gemini Live Audio (`Firebase.ai.liveModel`) OR offline `SpeechRecognizer` +
 *   sentence-chunked Android TTS / VibeVoice LAN fallback.
 */
class VoiceSensoryBridge(
    context: Context,
    private val reflexTable: ReflexArcTable,
    private val gemmaJudgmentDaemon: GemmaJudgmentDaemon,
    authWalletInterceptor: AuthWalletInterceptor,
    private val onVoiceCommand: (String, JudgmentRoute) -> Unit,
    private val onHorizontalLayer3Reflex: (String, JudgmentRoute.Layer1Reflex) -> Unit,
    private val onReflexPause: () -> Unit,
    private val onReflexStatusRequest: () -> String,
    private val onExecuteLiveTool: (suspend (String, JSONObject) -> String)? = null
) {
    companion object {
        const val GEMINI_LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sentenceBuffer = StringBuilder()

    private val audioHttpClient = OkHttpClient.Builder()
        .addInterceptor(authWalletInterceptor)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitializing = true
    private var activeVibeVoiceUrl: String = ""
    private var activeVibeVoicePlayer: MediaPlayer? = null
    private val pendingUtteranceIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val queuedBeforeReady = mutableListOf<String>()
    private var speechRecognizer: SpeechRecognizer? = null
    private var awaitingCommandWindow = false
    private var liveSessionJob: Job? = null
    private var stopLiveSessionCallback: (() -> Unit)? = null

    private val _uiState = MutableStateFlow(
        VoiceBridgeUiState(hasMicPermission = checkMicPermission())
    )
    val uiState: StateFlow<VoiceBridgeUiState> = _uiState.asStateFlow()

    init {
        initTts()
        attachForegroundBus()
    }

    private fun attachForegroundBus() {
        VoiceServiceBus.onAcousticBargeInDetected = {
            mainHandler.post {
                fireBargeInKillSwitch("Full-Duplex VAD Barge-In")
            }
        }
        VoiceServiceBus.onSpeechStartDetected = {
            mainHandler.post {
                val st = _uiState.value
                if (st.wakeWordEnabled && !st.geminiLiveConnected && !awaitingCommandWindow && checkMicPermission()) {
                    awaitingCommandWindow = true
                    startListeningSession(wakeGateMode = false)
                }
            }
        }
        scope.launch {
            VoiceServiceBus.vadLevel.collect { level ->
                _uiState.value = _uiState.value.copy(vadLevel = level)
            }
        }
        scope.launch {
            VoiceServiceBus.isSpeechActive.collect { active ->
                _uiState.value = _uiState.value.copy(isSpeechActive = active)
            }
        }
        scope.launch {
            VoiceServiceBus.aecAttached.collect { attached ->
                _uiState.value = _uiState.value.copy(aecAttached = attached)
            }
        }
        scope.launch {
            VoiceServiceBus.isServiceRunning.collect { running ->
                _uiState.value = _uiState.value.copy(foregroundServiceActive = running)
            }
        }
    }

    private fun checkMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun refreshMicPermission(): Boolean {
        val granted = checkMicPermission()
        _uiState.value = _uiState.value.copy(hasMicPermission = granted)
        return granted
    }

    fun updateSettings(ttsEnabled: Boolean, wakeEnabled: Boolean, vibeVoiceUrl: String) {
        activeVibeVoiceUrl = vibeVoiceUrl.trim().trimEnd('/')
        val engine = when {
            _uiState.value.geminiLiveConnected -> "Gemini Live Native Audio"
            activeVibeVoiceUrl.isNotBlank() -> "VibeVoice LAN + Android TTS"
            else -> "Android TTS"
        }
        val nextMode = when {
            _uiState.value.geminiLiveConnected -> VoicePipelineMode.LIVE_AUDIO
            !ttsEnabled && !wakeEnabled -> VoicePipelineMode.MUTED
            wakeEnabled && checkMicPermission() -> VoicePipelineMode.WAKE_ARMED
            else -> VoicePipelineMode.IDLE
        }
        _uiState.value = _uiState.value.copy(
            ttsEnabled = ttsEnabled,
            wakeWordEnabled = wakeEnabled,
            engineLabel = engine,
            mode = nextMode,
            hasMicPermission = checkMicPermission(),
            error = null
        )
        if (!ttsEnabled) {
            stopSpeaking()
        }
        if (wakeEnabled && checkMicPermission() && !_uiState.value.geminiLiveConnected) {
            // Launch foreground duplex AEC + VAD service instead of looping SpeechRecognizer
            runCatching { HeliosVoiceService.start(appContext) }.onFailure {
                // Fallback to on-demand SpeechRecognizer if foreground start fails in unit test/restricted state
                startListeningSession(wakeGateMode = true)
            }
        } else {
            HeliosVoiceService.stop(appContext)
            if (!_uiState.value.geminiLiveConnected) {
                stopListening()
            }
        }
    }

    @SuppressLint("MissingPermission")
    @OptIn(PublicPreviewAPI::class)
    fun toggleGeminiLiveSession(enabled: Boolean, googleConnected: Boolean) {
        if (!enabled) {
            stopGeminiLiveSession()
            return
        }
        if (!refreshMicPermission()) {
            _uiState.value = _uiState.value.copy(error = "Microphone permission required for Gemini Live.")
            return
        }
        stopListening()
        stopSpeaking()
        HeliosVoiceService.stop(appContext)

        liveSessionJob?.cancel()
        _uiState.value = _uiState.value.copy(
            geminiLiveEnabled = true,
            geminiLiveConnected = false,
            mode = VoicePipelineMode.LIVE_AUDIO,
            engineLabel = "Gemini Live Native Audio",
            lastTriggerLabel = "Connecting Gemini Live…",
            error = null
        )

        liveSessionJob = scope.launch {
            var closeSession: (() -> Unit)? = null
            try {
                val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                    modelName = GEMINI_LIVE_MODEL,
                    generationConfig = liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        speechConfig = SpeechConfig(voice = Voice("FENRIR"))
                    },
                    tools = listOf(HeliosToolSchemas.toFirebaseTool(googleConnected)),
                    systemInstruction = content {
                        text(
                            "You are Helios Agent in full-duplex voice mode on a 4-layer embodied substrate. " +
                                "Be concise, practical, and speak naturally. Invoke native tools whenever asked about files, tasks, Google Calendar/Gmail/Drive, or tool drawers."
                        )
                    }
                )
                val session = liveModel.connect()
                closeSession = {
                    runCatching { session.stopAudioConversation() }
                    runCatching {
                        scope.launch { runCatching { session.close() } }
                    }
                }
                stopLiveSessionCallback = closeSession
                _uiState.value = _uiState.value.copy(
                    geminiLiveConnected = true,
                    mode = VoicePipelineMode.LIVE_AUDIO,
                    lastTriggerLabel = "Gemini Live Active (FENRIR · AEC)"
                )

                val handler: (FunctionCallPart) -> FunctionResponsePart = { functionCall ->
                    val argsJson = JSONObject().apply {
                        for ((k, v) in functionCall.args) {
                            put(k, jsonElementToOrgValue(v))
                        }
                    }
                    val resultText = runCatching {
                        runBlocking {
                            onExecuteLiveTool?.invoke(functionCall.name, argsJson)
                                ?: "Tool ${functionCall.name} queued."
                        }
                    }.getOrElse { e ->
                        "Tool error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                    }
                    FunctionResponsePart(
                        functionCall.name,
                        JsonObject(mapOf("output" to JsonPrimitive(resultText)))
                    )
                }

                session.startAudioConversation(handler)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    geminiLiveEnabled = false,
                    geminiLiveConnected = false,
                    mode = if (_uiState.value.wakeWordEnabled) VoicePipelineMode.WAKE_ARMED else VoicePipelineMode.IDLE,
                    engineLabel = if (activeVibeVoiceUrl.isNotBlank()) "VibeVoice LAN + Android TTS" else "Android TTS",
                    error = "Gemini Live fallback to local VAD/TTS: ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
                if (_uiState.value.wakeWordEnabled && checkMicPermission()) {
                    runCatching { HeliosVoiceService.start(appContext) }
                }
            } finally {
                closeSession?.invoke()
                stopLiveSessionCallback = null
            }
        }
    }

    fun stopGeminiLiveSession() {
        stopLiveSessionCallback?.invoke()
        stopLiveSessionCallback = null
        liveSessionJob?.cancel()
        liveSessionJob = null
        _uiState.value = _uiState.value.copy(
            geminiLiveEnabled = false,
            geminiLiveConnected = false,
            mode = if (_uiState.value.wakeWordEnabled && checkMicPermission()) VoicePipelineMode.WAKE_ARMED else VoicePipelineMode.IDLE,
            engineLabel = if (activeVibeVoiceUrl.isNotBlank()) "VibeVoice LAN + Android TTS" else "Android TTS",
            lastTriggerLabel = "Gemini Live ended"
        )
        if (_uiState.value.wakeWordEnabled && checkMicPermission()) {
            runCatching { HeliosVoiceService.start(appContext) }
        }
    }

    private fun jsonElementToOrgValue(elem: JsonElement): Any {
        return when (elem) {
            is JsonNull -> JSONObject.NULL
            is JsonPrimitive -> {
                if (elem.isString) elem.content
                else elem.booleanOrNull ?: elem.longOrNull ?: elem.doubleOrNull ?: elem.content
            }
            is JsonObject -> JSONObject().apply {
                for ((k, v) in elem) put(k, jsonElementToOrgValue(v))
            }
            is JsonArray -> JSONArray().apply {
                for (item in elem) put(jsonElementToOrgValue(item))
            }
        }
    }

    private fun initTts() {
        ttsInitializing = true
        tts = TextToSpeech(appContext) { status ->
            ttsInitializing = false
            if (status == TextToSpeech.SUCCESS) {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val langStatus = tts?.setLanguage(Locale.US) ?: TextToSpeech.LANG_NOT_SUPPORTED
                if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                    runCatching { tts?.language = Locale.getDefault() }
                }
                tts?.setSpeechRate(1.06f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        VoiceServiceBus.markSpeakerStarted()
                        mainHandler.post {
                            if (!_uiState.value.geminiLiveConnected) {
                                _uiState.value = _uiState.value.copy(
                                    mode = VoicePipelineMode.SPEAKING,
                                    echoGateActive = true,
                                    error = null
                                )
                            }
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != null) pendingUtteranceIds.remove(utteranceId)
                        if (pendingUtteranceIds.isEmpty() && activeVibeVoicePlayer == null) {
                            finishSpeakingState()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId != null) pendingUtteranceIds.remove(utteranceId)
                        if (pendingUtteranceIds.isEmpty() && activeVibeVoicePlayer == null) {
                            finishSpeakingState(errorMessage = "Android TTS failed to synthesize audio on this device.")
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId != null) pendingUtteranceIds.remove(utteranceId)
                        if (pendingUtteranceIds.isEmpty() && activeVibeVoicePlayer == null) {
                            finishSpeakingState(errorMessage = "Android TTS error ($errorCode). Check system TTS engine or VibeVoice LAN.")
                        }
                    }
                })
                ttsReady = true
                _uiState.value = _uiState.value.copy(ttsEngineAvailable = true)
                val deferred = synchronized(queuedBeforeReady) {
                    val copy = queuedBeforeReady.toList()
                    queuedBeforeReady.clear()
                    copy
                }
                deferred.forEach { speakWithAndroidTts(it) }
            } else {
                ttsReady = false
                synchronized(queuedBeforeReady) { queuedBeforeReady.clear() }
                finishSpeakingState(
                    errorMessage = "Android TTS engine unavailable (status=$status). Configure VibeVoice LAN or enable system TTS."
                )
                _uiState.value = _uiState.value.copy(ttsEngineAvailable = false)
            }
        }
    }

    private fun resolveStandbyMode(): VoicePipelineMode {
        val st = _uiState.value
        return when {
            st.geminiLiveConnected -> VoicePipelineMode.LIVE_AUDIO
            !st.ttsEnabled && !st.wakeWordEnabled -> VoicePipelineMode.MUTED
            st.wakeWordEnabled && checkMicPermission() -> VoicePipelineMode.WAKE_ARMED
            else -> VoicePipelineMode.IDLE
        }
    }

    private fun finishSpeakingState(errorMessage: String? = null) {
        VoiceServiceBus.markSpeakerStopped()
        mainHandler.post {
            _uiState.value = _uiState.value.copy(
                mode = resolveStandbyMode(),
                echoGateActive = false,
                error = errorMessage ?: _uiState.value.error
            )
        }
    }

    /**
     * Push-to-Talk also acts as immediate Acoustic Barge-In: flushes TTS & freezes active leases if speaking/running.
     */
    fun triggerPushToTalk() {
        if (!refreshMicPermission()) {
            _uiState.value = _uiState.value.copy(error = "Microphone permission required for Push-to-Talk.")
            return
        }
        if (_uiState.value.geminiLiveConnected) {
            stopGeminiLiveSession()
            return
        }
        stopSpeaking()
        awaitingCommandWindow = true
        startListeningSession(wakeGateMode = false)
    }

    fun stopListening() {
        awaitingCommandWindow = false
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
            _uiState.value = _uiState.value.copy(
                mode = when {
                    _uiState.value.geminiLiveConnected -> VoicePipelineMode.LIVE_AUDIO
                    !_uiState.value.ttsEnabled && !_uiState.value.wakeWordEnabled -> VoicePipelineMode.MUTED
                    _uiState.value.wakeWordEnabled && _uiState.value.foregroundServiceActive -> VoicePipelineMode.WAKE_ARMED
                    else -> VoicePipelineMode.IDLE
                },
                partialTranscript = ""
            )
        }
    }

    private fun startListeningSession(wakeGateMode: Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _uiState.value = _uiState.value.copy(
                    error = "On-device SpeechRecognizer unavailable on this device."
                )
                return@post
            }
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(createRecognitionListener())
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            _uiState.value = _uiState.value.copy(
                mode = if (wakeGateMode && !awaitingCommandWindow) {
                    VoicePipelineMode.WAKE_ARMED
                } else {
                    VoicePipelineMode.ACTIVE_STT
                },
                error = null
            )
            runCatching { speechRecognizer?.startListening(intent) }.onFailure { err ->
                awaitingCommandWindow = false
                _uiState.value = _uiState.value.copy(error = err.localizedMessage)
            }
        }
    }

    /**
     * Direct Layer 2 -> CapabilityLeaseGuard Barge-In Kill-Switch + TTS Flush.
     */
    private fun fireBargeInKillSwitch(triggerLabel: String) {
        CapabilityLeaseGuard.revokeActiveLeases("Acoustic Barge-In: $triggerLabel")
        stopSpeaking()
        awaitingCommandWindow = false
        _uiState.value = _uiState.value.copy(lastTriggerLabel = "BARGE-IN · Lease Frozen")
        onReflexPause()
        speakSentence("Helios paused at checkpoint. Lease frozen for steering.")
    }

    private fun createRecognitionListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {
            if (!VoiceServiceBus.isServiceRunning.value) {
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _uiState.value = _uiState.value.copy(vadLevel = norm)
            }
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            awaitingCommandWindow = false
            _uiState.value = _uiState.value.copy(
                mode = if (_uiState.value.wakeWordEnabled && _uiState.value.foregroundServiceActive) {
                    VoicePipelineMode.WAKE_ARMED
                } else {
                    VoicePipelineMode.IDLE
                },
                partialTranscript = ""
            )
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isBlank()) return
            _uiState.value = _uiState.value.copy(partialTranscript = partial)

            when (reflexTable.evaluateVoiceTrigger(partial)) {
                ReflexAction.PAUSE_AND_STEER -> fireBargeInKillSwitch(partial)
                ReflexAction.READ_STATUS -> {
                    _uiState.value = _uiState.value.copy(lastTriggerLabel = "REFLEX · Helios Status")
                    speakSentence(onReflexStatusRequest())
                }
                else -> Unit
            }
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            _uiState.value = _uiState.value.copy(partialTranscript = "")

            if (text.isNotBlank()) {
                handleFinalTranscript(text)
            }

            if (!awaitingCommandWindow) {
                _uiState.value = _uiState.value.copy(
                    mode = if (_uiState.value.wakeWordEnabled && _uiState.value.foregroundServiceActive) {
                        VoicePipelineMode.WAKE_ARMED
                    } else {
                        VoicePipelineMode.IDLE
                    }
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    internal fun handleFinalTranscript(text: String) {
        val action = reflexTable.evaluateVoiceTrigger(text)
        when (action) {
            ReflexAction.PAUSE_AND_STEER -> {
                fireBargeInKillSwitch(text)
                return
            }
            ReflexAction.READ_STATUS -> {
                _uiState.value = _uiState.value.copy(lastTriggerLabel = "REFLEX · Status")
                speakSentence(onReflexStatusRequest())
                return
            }
            ReflexAction.ACTIVATE_STT_WINDOW -> {
                val stripped = text
                    .replace(Regex("^(hey|ok|wake)\\s+helios[,:\\s]*", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (stripped.isNotBlank()) {
                    awaitingCommandWindow = false
                    evaluateThroughLayer2Daemon(stripped)
                } else {
                    _uiState.value = _uiState.value.copy(
                        lastTriggerLabel = "Listening for command…",
                        mode = VoicePipelineMode.ACTIVE_STT
                    )
                    awaitingCommandWindow = true
                    speakSentence("Listening.")
                }
                return
            }
            else -> Unit
        }

        if (awaitingCommandWindow) {
            awaitingCommandWindow = false
            evaluateThroughLayer2Daemon(text)
        }
    }

    /**
     * Layer 2 Pre-Cortex Gate: runs `GemmaJudgmentDaemon` 256-D + CRT squelch BEFORE waking Layer 4!
     */
    private fun evaluateThroughLayer2Daemon(commandText: String) {
        scope.launch {
            val judgment = gemmaJudgmentDaemon.evaluateInput(
                rawInput = commandText,
                taskPrefix = "classification"
            )
            when (val route = judgment.route) {
                is JudgmentRoute.DropAmbientNoise -> {
                    _uiState.value = _uiState.value.copy(
                        lastTriggerLabel = "SQUELCHED · ${route.label()}"
                    )
                }
                is JudgmentRoute.Layer1Reflex -> {
                    _uiState.value = _uiState.value.copy(
                        lastTriggerLabel = "L2→L3 REFLEX · ${judgment.matchedAnchorLabel ?: "Direct"}"
                    )
                    when (judgment.reflexCommand) {
                        "reflex:pause" -> fireBargeInKillSwitch(commandText)
                        "reflex:status" -> speakSentence(onReflexStatusRequest())
                        else -> onHorizontalLayer3Reflex(
                            judgment.reflexCommand ?: commandText,
                            route
                        )
                    }
                }
                is JudgmentRoute.RouteHydrogen, is JudgmentRoute.EscalateCarbonRing0 -> {
                    _uiState.value = _uiState.value.copy(lastTriggerLabel = "VOICE · ${route.label()}")
                    onVoiceCommand(commandText, route)
                }
            }
        }
    }

    /**
     * Stage B: Buffers streamed LLM tokens and emits complete sentences immediately on `.`, `?`, `!`.
     */
    fun feedStreamingToken(token: String) {
        if (!_uiState.value.ttsEnabled || token.isEmpty()) return
        synchronized(sentenceBuffer) {
            sentenceBuffer.append(token)
            while (true) {
                val current = sentenceBuffer.toString()
                val idx = findSentenceBoundary(current)
                if (idx == -1) break
                val sentence = current.substring(0, idx + 1).trim()
                sentenceBuffer.delete(0, idx + 1)
                if (sentence.isNotBlank()) {
                    speakSentence(sentence)
                }
            }
        }
    }

    fun flushSpeechBuffer() {
        if (!_uiState.value.ttsEnabled) {
            synchronized(sentenceBuffer) { sentenceBuffer.clear() }
            return
        }
        val tail = synchronized(sentenceBuffer) {
            val s = sentenceBuffer.toString().trim()
            sentenceBuffer.clear()
            s
        }
        if (tail.isNotBlank()) {
            speakSentence(tail)
        }
    }

    private fun findSentenceBoundary(text: String): Int {
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '.' || ch == '?' || ch == '!') {
                val nextIsSpaceOrEnd = (i == text.lastIndex) || text[i + 1].isWhitespace()
                if (nextIsSpaceOrEnd && i >= 6) return i
            }
        }
        return -1
    }

    fun speakSentence(sentence: String) {
        val clean = sentence
            .replace(Regex("<tool_call>.*?</tool_call>", RegexOption.DOT_MATCHES_ALL), "")
            .replace("`", "")
            .trim()
        if (!_uiState.value.ttsEnabled || clean.isBlank() || _uiState.value.geminiLiveConnected) return

        VoiceServiceBus.markSpeakerStarted()
        _uiState.value = _uiState.value.copy(
            lastSpokenSentence = clean.take(120),
            mode = VoicePipelineMode.SPEAKING,
            echoGateActive = true,
            error = null
        )

        val vibeUrl = activeVibeVoiceUrl
        if (vibeUrl.isNotBlank()) {
            scope.launch {
                val ok = tryPlayVibeVoiceLan(vibeUrl, clean)
                if (!ok) speakWithAndroidTts(clean)
            }
        } else {
            speakWithAndroidTts(clean)
        }
    }

    private fun speakWithAndroidTts(text: String) {
        if (!ttsReady) {
            if (ttsInitializing) {
                synchronized(queuedBeforeReady) {
                    if (queuedBeforeReady.size < 6) queuedBeforeReady.add(text)
                }
                return
            }
            if (pendingUtteranceIds.isEmpty() && activeVibeVoicePlayer == null) {
                finishSpeakingState(
                    errorMessage = if (!_uiState.value.ttsEngineAvailable) {
                        "Android TTS unavailable — enable Speech Services or VibeVoice LAN."
                    } else null
                )
            }
            return
        }
        val utteranceId = "helios-${System.nanoTime()}"
        pendingUtteranceIds.add(utteranceId)
        mainHandler.post {
            val res = tts?.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId) ?: TextToSpeech.ERROR
            if (res != TextToSpeech.SUCCESS) {
                pendingUtteranceIds.remove(utteranceId)
                if (pendingUtteranceIds.isEmpty() && activeVibeVoicePlayer == null) {
                    finishSpeakingState(errorMessage = "TTS queue rejected speech output (code=$res).")
                }
            } else {
                // Watchdog reset in case an OEM TTS engine drops onDone callback silently
                val maxWaitMs = (text.length * 85L).coerceIn(5_000L, 28_000L)
                mainHandler.postDelayed({
                    if (pendingUtteranceIds.remove(utteranceId) &&
                        pendingUtteranceIds.isEmpty() &&
                        activeVibeVoicePlayer == null &&
                        VoiceServiceBus.isAgentSpeaking
                    ) {
                        finishSpeakingState()
                    }
                }, maxWaitMs)
            }
        }
    }

    private fun tryPlayVibeVoiceLan(baseUrl: String, text: String): Boolean {
        return runCatching {
            val body = JSONObject().apply { put("text", text) }.toString()
            val req = Request.Builder()
                .url(if (baseUrl.endsWith("/tts")) baseUrl else "$baseUrl/tts")
                .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.VIBEVOICE_LAN)
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            audioHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
                val bytes = resp.body?.bytes() ?: return@runCatching false
                if (bytes.isEmpty()) return@runCatching false
                val tmp = File.createTempFile("vibevoice_", ".wav", appContext.cacheDir)
                tmp.writeBytes(bytes)
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(tmp.absolutePath)
                    prepare()
                    setOnCompletionListener { mp ->
                        if (activeVibeVoicePlayer === mp) activeVibeVoicePlayer = null
                        runCatching { mp.release() }
                        runCatching { tmp.delete() }
                        if (pendingUtteranceIds.isEmpty()) {
                            finishSpeakingState()
                        }
                    }
                    setOnErrorListener { mp, _, _ ->
                        if (activeVibeVoicePlayer === mp) activeVibeVoicePlayer = null
                        runCatching { mp.release() }
                        runCatching { tmp.delete() }
                        if (pendingUtteranceIds.isEmpty()) {
                            finishSpeakingState(errorMessage = "VibeVoice LAN playback error.")
                        }
                        true
                    }
                }
                activeVibeVoicePlayer?.let { prev ->
                    runCatching {
                        if (prev.isPlaying) prev.stop()
                        prev.release()
                    }
                }
                activeVibeVoicePlayer = player
                VoiceServiceBus.markSpeakerStarted()
                player.start()
                true
            }
        }.getOrDefault(false)
    }

    fun stopSpeaking() {
        pendingUtteranceIds.clear()
        synchronized(queuedBeforeReady) { queuedBeforeReady.clear() }
        synchronized(sentenceBuffer) { sentenceBuffer.clear() }
        activeVibeVoicePlayer?.let { mp ->
            activeVibeVoicePlayer = null
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mainHandler.post {
            runCatching { tts?.stop() }
        }
        finishSpeakingState()
    }

    fun shutdown() {
        stopGeminiLiveSession()
        HeliosVoiceService.stop(appContext)
        stopSpeaking()
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            runCatching { tts?.shutdown() }
        }
    }
}
