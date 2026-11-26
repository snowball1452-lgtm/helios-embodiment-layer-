package com.example.helios.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.heliosDataStore: DataStore<Preferences> by preferencesDataStore(name = "helios_settings")

enum class RoutingOverride {
    AUTO_PHYSARUM,
    PIN_SPECIALIST,
    FORCE_HYDROGEN_OLLAMA,
    FORCE_CARBON_GEMINI
}

enum class OllamaEndpointMode {
    LOCAL,
    CLOUD
}

enum class ComputerTargetMode {
    LOCAL_SANDBOX,
    REMOTE_BRIDGE
}

data class HeliosSettings(
    val ollamaUrl: String = "http://10.0.2.2:11434",
    val ollamaModel: String = "llama3.2:3b",
    val ollamaEndpointMode: OllamaEndpointMode = OllamaEndpointMode.LOCAL,
    val ollamaCloudUrl: String = "https://ollama.com/api",
    val ollamaCloudModel: String = "gemma4:31b-cloud",
    val geminiModel: String = "gemini-4-hydrogen",
    val routingOverride: RoutingOverride = RoutingOverride.AUTO_PHYSARUM,
    val pinnedTubeId: String = "",
    val pinnedProviderKind: String = "",
    val pinnedModelId: String = "",
    val crtLockThreshold: Float = 0.70f,
    val remoteBridgeUrl: String = "http://10.0.2.2:8090",
    val remoteBridgeToken: String = "",
    val vibeVoiceUrl: String = "",
    val computerMode: ComputerTargetMode = ComputerTargetMode.LOCAL_SANDBOX,
    val googleAccountEmail: String = "",
    val defaultStepBudget: Int = 12,
    val defaultTokenBudget: Int = 12000,
    val defaultWallClockSec: Int = 180,
    val ttsEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val vadNoiseFloor: Float = 0.03f,
    val vadSpeechThreshold: Float = 0.14f,
    val twinMaxTorqueNm: Float = 18.0f,
    val twinBaseFriction: Float = 0.65f,
    val twinFrictionSigma: Float = 0.20f,
    val mujocoBridgeUrl: String = "",
    val pinnedLibraryPathsCsv: String = ""
)

class ConnectionPreferences(private val context: Context) {
    private object Keys {
        val OLLAMA_URL = stringPreferencesKey("ollama_url")
        val OLLAMA_MODEL = stringPreferencesKey("ollama_model")
        val OLLAMA_ENDPOINT_MODE = stringPreferencesKey("ollama_endpoint_mode")
        val OLLAMA_CLOUD_URL = stringPreferencesKey("ollama_cloud_url")
        val OLLAMA_CLOUD_MODEL = stringPreferencesKey("ollama_cloud_model")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val ROUTING_OVERRIDE = stringPreferencesKey("routing_override")
        val PINNED_TUBE_ID = stringPreferencesKey("pinned_tube_id")
        val PINNED_PROVIDER_KIND = stringPreferencesKey("pinned_provider_kind")
        val PINNED_MODEL_ID = stringPreferencesKey("pinned_model_id")
        val CRT_THRESHOLD = floatPreferencesKey("crt_threshold")
        val REMOTE_BRIDGE_URL = stringPreferencesKey("remote_bridge_url")
        val REMOTE_BRIDGE_TOKEN = stringPreferencesKey("remote_bridge_token")
        val VIBEVOICE_URL = stringPreferencesKey("vibevoice_url")
        val COMPUTER_MODE = stringPreferencesKey("computer_mode")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val DEFAULT_STEP_BUDGET = intPreferencesKey("default_step_budget")
        val DEFAULT_TOKEN_BUDGET = intPreferencesKey("default_token_budget")
        val DEFAULT_WALL_CLOCK_SEC = intPreferencesKey("default_wall_clock_sec")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val VAD_NOISE_FLOOR = floatPreferencesKey("vad_noise_floor")
        val VAD_SPEECH_THRESHOLD = floatPreferencesKey("vad_speech_threshold")
        val TWIN_MAX_TORQUE_NM = floatPreferencesKey("twin_max_torque_nm")
        val TWIN_BASE_FRICTION = floatPreferencesKey("twin_base_friction")
        val TWIN_FRICTION_SIGMA = floatPreferencesKey("twin_friction_sigma")
        val MUJOCO_BRIDGE_URL = stringPreferencesKey("mujoco_bridge_url")
        val PINNED_LIBRARY_PATHS_CSV = stringPreferencesKey("pinned_library_paths_csv")
    }

    val settingsFlow: Flow<HeliosSettings> = context.heliosDataStore.data.map { prefs ->
        HeliosSettings(
            ollamaUrl = prefs[Keys.OLLAMA_URL] ?: "http://10.0.2.2:11434",
            ollamaModel = prefs[Keys.OLLAMA_MODEL] ?: "llama3.2:3b",
            ollamaEndpointMode = prefs[Keys.OLLAMA_ENDPOINT_MODE]?.let {
                runCatching { OllamaEndpointMode.valueOf(it) }.getOrNull()
            } ?: OllamaEndpointMode.LOCAL,
            ollamaCloudUrl = prefs[Keys.OLLAMA_CLOUD_URL] ?: "https://ollama.com/api",
            ollamaCloudModel = prefs[Keys.OLLAMA_CLOUD_MODEL] ?: "gemma4:31b-cloud",
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-4-hydrogen",
            routingOverride = prefs[Keys.ROUTING_OVERRIDE]?.let {
                runCatching { RoutingOverride.valueOf(it) }.getOrNull()
            } ?: RoutingOverride.AUTO_PHYSARUM,
            pinnedTubeId = prefs[Keys.PINNED_TUBE_ID] ?: "",
            pinnedProviderKind = prefs[Keys.PINNED_PROVIDER_KIND] ?: "",
            pinnedModelId = prefs[Keys.PINNED_MODEL_ID] ?: "",
            crtLockThreshold = prefs[Keys.CRT_THRESHOLD] ?: 0.70f,
            remoteBridgeUrl = prefs[Keys.REMOTE_BRIDGE_URL] ?: "http://10.0.2.2:8090",
            remoteBridgeToken = prefs[Keys.REMOTE_BRIDGE_TOKEN] ?: "",
            vibeVoiceUrl = prefs[Keys.VIBEVOICE_URL] ?: "",
            computerMode = prefs[Keys.COMPUTER_MODE]?.let {
                runCatching { ComputerTargetMode.valueOf(it) }.getOrNull()
            } ?: ComputerTargetMode.LOCAL_SANDBOX,
            googleAccountEmail = prefs[Keys.GOOGLE_EMAIL] ?: "",
            defaultStepBudget = prefs[Keys.DEFAULT_STEP_BUDGET] ?: 12,
            defaultTokenBudget = prefs[Keys.DEFAULT_TOKEN_BUDGET] ?: 12000,
            defaultWallClockSec = prefs[Keys.DEFAULT_WALL_CLOCK_SEC] ?: 180,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            vadNoiseFloor = prefs[Keys.VAD_NOISE_FLOOR] ?: 0.03f,
            vadSpeechThreshold = prefs[Keys.VAD_SPEECH_THRESHOLD] ?: 0.14f,
            twinMaxTorqueNm = prefs[Keys.TWIN_MAX_TORQUE_NM] ?: 18.0f,
            twinBaseFriction = prefs[Keys.TWIN_BASE_FRICTION] ?: 0.65f,
            twinFrictionSigma = prefs[Keys.TWIN_FRICTION_SIGMA] ?: 0.20f,
            mujocoBridgeUrl = prefs[Keys.MUJOCO_BRIDGE_URL] ?: "",
            pinnedLibraryPathsCsv = prefs[Keys.PINNED_LIBRARY_PATHS_CSV] ?: ""
        )
    }

    suspend fun updateOllamaConfig(url: String, model: String) {
        context.heliosDataStore.edit {
            it[Keys.OLLAMA_URL] = url.trim().trimEnd('/')
            it[Keys.OLLAMA_MODEL] = model.trim()
        }
    }

    suspend fun updateOllamaCloudConfig(mode: OllamaEndpointMode, cloudUrl: String, cloudModel: String) {
        context.heliosDataStore.edit {
            it[Keys.OLLAMA_ENDPOINT_MODE] = mode.name
            it[Keys.OLLAMA_CLOUD_URL] = cloudUrl.trim().trimEnd('/')
            it[Keys.OLLAMA_CLOUD_MODEL] = cloudModel.trim()
        }
    }

    suspend fun updateGeminiModel(model: String) {
        context.heliosDataStore.edit { it[Keys.GEMINI_MODEL] = model }
    }

    suspend fun updateRoutingOverride(override: RoutingOverride) {
        context.heliosDataStore.edit { it[Keys.ROUTING_OVERRIDE] = override.name }
    }

    suspend fun pinSpecialistModel(tubeId: String, providerKind: String, modelId: String) {
        context.heliosDataStore.edit {
            it[Keys.ROUTING_OVERRIDE] = RoutingOverride.PIN_SPECIALIST.name
            it[Keys.PINNED_TUBE_ID] = tubeId.trim()
            it[Keys.PINNED_PROVIDER_KIND] = providerKind.trim()
            it[Keys.PINNED_MODEL_ID] = modelId.trim()
            when (providerKind.trim()) {
                "OLLAMA_CLOUD" -> {
                    it[Keys.OLLAMA_ENDPOINT_MODE] = OllamaEndpointMode.CLOUD.name
                    if (modelId.isNotBlank()) it[Keys.OLLAMA_CLOUD_MODEL] = modelId.trim()
                }
                "LOCAL_OLLAMA" -> {
                    it[Keys.OLLAMA_ENDPOINT_MODE] = OllamaEndpointMode.LOCAL.name
                    if (modelId.isNotBlank()) it[Keys.OLLAMA_MODEL] = modelId.trim()
                }
                "GEMINI_CARBON" -> {
                    if (modelId.isNotBlank()) it[Keys.GEMINI_MODEL] = modelId.trim()
                }
            }
        }
    }

    suspend fun updateCrtThreshold(threshold: Float) {
        context.heliosDataStore.edit { it[Keys.CRT_THRESHOLD] = threshold.coerceIn(0.2f, 0.95f) }
    }

    suspend fun updateRemoteBridge(url: String, token: String) {
        context.heliosDataStore.edit {
            it[Keys.REMOTE_BRIDGE_URL] = url.trim().trimEnd('/')
            it[Keys.REMOTE_BRIDGE_TOKEN] = token
        }
    }

    suspend fun updateVibeVoiceUrl(url: String) {
        context.heliosDataStore.edit { it[Keys.VIBEVOICE_URL] = url.trim().trimEnd('/') }
    }

    suspend fun updateBudgets(steps: Int, tokens: Int, wallClockSec: Int) {
        context.heliosDataStore.edit {
            it[Keys.DEFAULT_STEP_BUDGET] = steps.coerceIn(2, 32)
            it[Keys.DEFAULT_TOKEN_BUDGET] = tokens.coerceIn(1000, 64000)
            it[Keys.DEFAULT_WALL_CLOCK_SEC] = wallClockSec.coerceIn(30, 600)
        }
    }

    suspend fun updateVoicePreferences(ttsEnabled: Boolean, wakeWordEnabled: Boolean) {
        context.heliosDataStore.edit {
            it[Keys.TTS_ENABLED] = ttsEnabled
            it[Keys.WAKE_WORD_ENABLED] = wakeWordEnabled
        }
    }

    suspend fun updateComputerMode(mode: ComputerTargetMode) {
        context.heliosDataStore.edit { it[Keys.COMPUTER_MODE] = mode.name }
    }

    suspend fun updateGoogleAccountEmail(email: String) {
        context.heliosDataStore.edit { it[Keys.GOOGLE_EMAIL] = email }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.heliosDataStore.edit { it[Keys.HAS_COMPLETED_ONBOARDING] = completed }
    }

    suspend fun updateVadCalibration(noiseFloor: Float, speechThreshold: Float) {
        context.heliosDataStore.edit {
            it[Keys.VAD_NOISE_FLOOR] = noiseFloor.coerceIn(0.005f, 0.35f)
            it[Keys.VAD_SPEECH_THRESHOLD] = speechThreshold.coerceIn(0.08f, 0.45f)
        }
    }

    suspend fun updateTwinPhysicsParams(maxTorqueNm: Float, baseFriction: Float, frictionSigma: Float) {
        context.heliosDataStore.edit {
            it[Keys.TWIN_MAX_TORQUE_NM] = maxTorqueNm.coerceIn(4f, 60f)
            it[Keys.TWIN_BASE_FRICTION] = baseFriction.coerceIn(0.10f, 1.15f)
            it[Keys.TWIN_FRICTION_SIGMA] = frictionSigma.coerceIn(0.01f, 0.50f)
        }
    }

    suspend fun updateMujocoBridgeUrl(url: String) {
        context.heliosDataStore.edit {
            it[Keys.MUJOCO_BRIDGE_URL] = url.trim().trimEnd('/')
        }
    }

    suspend fun togglePinnedLibraryPath(virtualPath: String) {
        context.heliosDataStore.edit { prefs ->
            val current = (prefs[Keys.PINNED_LIBRARY_PATHS_CSV] ?: "")
                .split('|')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            if (virtualPath in current) current.remove(virtualPath) else current.add(virtualPath)
            prefs[Keys.PINNED_LIBRARY_PATHS_CSV] = current.sorted().joinToString("|")
        }
    }
}
