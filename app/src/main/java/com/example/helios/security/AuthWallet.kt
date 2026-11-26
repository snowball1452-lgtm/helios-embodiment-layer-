package com.example.helios.security

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

object VaultAliases {
    const val OLLAMA_CLOUD = "vault://ollama_cloud"
    const val GEMINI_CARBON = "vault://gemini_carbon"
    const val REMOTE_BRIDGE = "vault://remote_bridge"
    const val VIBEVOICE_LAN = "vault://vibevoice_lan"
    const val ARTCRAFT_SESSION = "vault://artcraft_session"
    const val ARTCRAFT_AVT = "vault://artcraft_avt"
    const val HUGGINGFACE_TOKEN = "vault://huggingface"

    val allSlots = listOf(
        OLLAMA_CLOUD to "Ollama Cloud API Key",
        GEMINI_CARBON to "Gemini Carbon API Key",
        HUGGINGFACE_TOKEN to "HuggingFace Token (Optional)",
        REMOTE_BRIDGE to "Remote Bridge Token",
        VIBEVOICE_LAN to "VibeVoice LAN Bearer",
        ARTCRAFT_SESSION to "ArtCraft Session Cookie",
        ARTCRAFT_AVT to "ArtCraft Visitor Token"
    )

    fun labelFor(alias: String): String =
        allSlots.firstOrNull { it.first == alias }?.second ?: alias
}

data class VaultSlotMeta(
    val alias: String,
    val label: String,
    val isConfigured: Boolean,
    val maskedSuffix: String,
    val updatedAtMs: Long
)

class MissingVaultKeyException(
    val vaultAlias: String,
    val label: String
) : IOException("Vault key required for $label ($vaultAlias)")

/**
 * Unified Out-of-Band Credential Broker delegating encrypted storage to [SecurityVault].
 * LLM prompts, chat history, Room logs, and Tri-Merkle hashes ONLY ever see `vault://...` handles.
 */
class AuthWallet(
    val securityVault: SecurityVault,
    var vaultIntegrityAuditor: VaultIntegrityAuditor? = null
) {
    constructor(context: Context) : this(SecurityVault(context), null)

    val slotsMetaFlow: Flow<List<VaultSlotMeta>> get() = securityVault.slotsMetaFlow

    suspend fun putSecret(
        alias: String,
        rawSecret: String,
        callerDomain: CallerTrustDomain = CallerTrustDomain.HELIOS_A_TRUSTED
    ) {
        vaultIntegrityAuditor?.assertVaultScopeAllowed(callerDomain, "PUT_SECRET")
        securityVault.storeSecret(alias, rawSecret)
        vaultIntegrityAuditor?.recordVaultMutation(
            vaultAlias = alias,
            opType = "PUT_SECRET",
            payloadCommitmentBytes = rawSecret.trim().toByteArray(Charsets.UTF_8),
            callerDomain = callerDomain,
            snapshotSummary = "Sealed $alias into Tink Keystore"
        )
    }

    suspend fun removeSecret(
        alias: String,
        callerDomain: CallerTrustDomain = CallerTrustDomain.HELIOS_A_TRUSTED
    ) {
        vaultIntegrityAuditor?.assertVaultScopeAllowed(callerDomain, "REMOVE_SECRET")
        securityVault.deleteSecret(alias)
        vaultIntegrityAuditor?.recordVaultMutation(
            vaultAlias = alias,
            opType = "REMOVE_SECRET",
            payloadCommitmentBytes = "REMOVED|$alias".toByteArray(Charsets.UTF_8),
            callerDomain = callerDomain,
            snapshotSummary = "Removed $alias from Tink Keystore"
        )
    }

    suspend fun hasSecret(alias: String): Boolean =
        securityVault.containsSecret(alias)

    internal suspend fun decryptSecretOrNull(
        alias: String,
        callerDomain: CallerTrustDomain = CallerTrustDomain.HELIOS_A_TRUSTED
    ): String? {
        vaultIntegrityAuditor?.assertVaultScopeAllowed(callerDomain, "DECRYPT_SECRET")
        return securityVault.retrieveSecretOrNull(alias)
    }
}

/**
 * OkHttp edge interceptor that pulls credentials from [SecurityVault] / [AuthWallet] in-memory
 * and injects `Authorization: Bearer <secret>` (or `Cookie` / custom header for ArtCraft) strictly
 * at the network transport boundary.
 * Requests carrying `X-Helios-Vault-Alias` have internal marker headers stripped before leaving device.
 */
class AuthWalletInterceptor(
    private val securityVault: SecurityVault
) : Interceptor {
    constructor(wallet: AuthWallet) : this(wallet.securityVault)

    companion object {
        const val HEADER_VAULT_ALIAS = "X-Helios-Vault-Alias"
        const val HEADER_VAULT_REQUIRED = "X-Helios-Vault-Required"
        const val HEADER_AUTH_MODE = "X-Helios-Auth-Mode"
        const val MODE_COOKIE = "COOKIE"
        const val MODE_AVT = "AVT"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val explicitAlias = original.header(HEADER_VAULT_ALIAS)
        val required = original.header(HEADER_VAULT_REQUIRED)?.toBoolean() ?: false
        val authMode = original.header(HEADER_AUTH_MODE)

        val host = original.url.host
        val resolvedAlias = when {
            !explicitAlias.isNullOrBlank() -> explicitAlias
            host.equals("ollama.com", ignoreCase = true) -> VaultAliases.OLLAMA_CLOUD
            host.equals("huggingface.co", ignoreCase = true) ||
                host.endsWith(".huggingface.co", ignoreCase = true) ||
                host.equals("hf.co", ignoreCase = true) ||
                host.endsWith(".hf.co", ignoreCase = true) -> VaultAliases.HUGGINGFACE_TOKEN
            else -> null
        }

        val builder = original.newBuilder()
            .removeHeader(HEADER_VAULT_ALIAS)
            .removeHeader(HEADER_VAULT_REQUIRED)
            .removeHeader(HEADER_AUTH_MODE)

        if (resolvedAlias != null) {
            val secret = runBlocking { securityVault.retrieveSecretOrNull(resolvedAlias) }
            if (secret.isNullOrBlank()) {
                if (required || original.url.host.equals("ollama.com", ignoreCase = true)) {
                    throw MissingVaultKeyException(
                        vaultAlias = resolvedAlias,
                        label = VaultAliases.labelFor(resolvedAlias)
                    )
                }
            } else {
                when (authMode) {
                    MODE_COOKIE -> builder.header("Cookie", secret)
                    MODE_AVT -> builder.header("X-ArtCraft-AVT", secret)
                    else -> builder.header("Authorization", "Bearer $secret")
                }
            }
        }

        return chain.proceed(builder.build())
    }
}
