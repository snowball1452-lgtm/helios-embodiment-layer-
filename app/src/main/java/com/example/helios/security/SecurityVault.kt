package com.example.helios.security

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.helios.substrate.Blake3
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal val Context.heliosVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "helios_tink_wallet"
)

/**
 * Hardware-backed SecurityVault using Google Tink (`AES256_GCM`) anchored in Android Keystore
 * and persisted inside Jetpack DataStore.
 *
 * Raw API keys never enter LLM prompts, Room logs, or Tri-Merkle payloads; callers only pass
 * symbolic `vault://...` aliases, and [AuthWalletInterceptor] decrypts at the OkHttp edge.
 */
class SecurityVault(context: Context) {
    private val appContext = context.applicationContext

    private val aead: Aead by lazy { initHardwareBackedAead() }

    private object Keys {
        const val META_SUFFIX_PREFIX = "meta_suffix_"
        const val META_TIME_PREFIX = "meta_time_"
        const val CIPHER_PREFIX = "cipher_"
    }

    private fun initHardwareBackedAead(): Aead {
        AeadConfig.register()
        return try {
            val handle = AndroidKeysetManager.Builder()
                .withSharedPref(appContext, "helios_wallet_keyset", "helios_wallet_keyset_prefs")
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri("android-keystore://helios_wallet_master_key")
                .build()
                .keysetHandle
            handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        } catch (_: Exception) {
            // Headless JVM / Robolectric fallback when AndroidKeyStore provider is unavailable
            val handle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }
    }

    val slotsMetaFlow: Flow<List<VaultSlotMeta>> = appContext.heliosVaultDataStore.data.map { prefs ->
        VaultAliases.allSlots.map { (alias, label) ->
            val keyId = slotId(alias)
            val cipher = prefs[stringPreferencesKey(Keys.CIPHER_PREFIX + keyId)]
            val suffix = prefs[stringPreferencesKey(Keys.META_SUFFIX_PREFIX + keyId)].orEmpty()
            val updated = prefs[stringPreferencesKey(Keys.META_TIME_PREFIX + keyId)]?.toLongOrNull() ?: 0L
            VaultSlotMeta(
                alias = alias,
                label = label,
                isConfigured = !cipher.isNullOrBlank(),
                maskedSuffix = suffix,
                updatedAtMs = updated
            )
        }
    }

    suspend fun storeSecret(alias: String, rawSecret: String) = withContext(Dispatchers.IO) {
        val cleaned = rawSecret.trim()
        require(cleaned.isNotEmpty()) { "Secret cannot be empty" }
        val keyId = slotId(alias)
        val aad = alias.toByteArray(Charsets.UTF_8)
        val ciphertext = aead.encrypt(cleaned.toByteArray(Charsets.UTF_8), aad)
        val encoded = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        val masked = if (cleaned.length > 6) "••••${cleaned.takeLast(4)}" else "••••"
        val now = System.currentTimeMillis().toString()

        appContext.heliosVaultDataStore.edit { prefs ->
            prefs[stringPreferencesKey(Keys.CIPHER_PREFIX + keyId)] = encoded
            prefs[stringPreferencesKey(Keys.META_SUFFIX_PREFIX + keyId)] = masked
            prefs[stringPreferencesKey(Keys.META_TIME_PREFIX + keyId)] = now
        }
    }

    suspend fun deleteSecret(alias: String) = withContext(Dispatchers.IO) {
        val keyId = slotId(alias)
        appContext.heliosVaultDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey(Keys.CIPHER_PREFIX + keyId))
            prefs.remove(stringPreferencesKey(Keys.META_SUFFIX_PREFIX + keyId))
            prefs.remove(stringPreferencesKey(Keys.META_TIME_PREFIX + keyId))
        }
    }

    suspend fun containsSecret(alias: String): Boolean = withContext(Dispatchers.IO) {
        val keyId = slotId(alias)
        val prefs = appContext.heliosVaultDataStore.data.first()
        !prefs[stringPreferencesKey(Keys.CIPHER_PREFIX + keyId)].isNullOrBlank()
    }

    /**
     * Used ONLY by [AuthWalletInterceptor] at the OkHttp network transport boundary.
     */
    internal suspend fun retrieveSecretOrNull(alias: String): String? = withContext(Dispatchers.IO) {
        val keyId = slotId(alias)
        val prefs = appContext.heliosVaultDataStore.data.first()
        val encoded = prefs[stringPreferencesKey(Keys.CIPHER_PREFIX + keyId)] ?: return@withContext null
        runCatching {
            val cipher = Base64.decode(encoded, Base64.NO_WRAP)
            val plain = aead.decrypt(cipher, alias.toByteArray(Charsets.UTF_8))
            String(plain, Charsets.UTF_8)
        }.getOrNull()
    }

    private fun slotId(alias: String): String =
        Blake3.toHex(Blake3.hash(alias.toByteArray(Charsets.UTF_8))).take(16)
}
