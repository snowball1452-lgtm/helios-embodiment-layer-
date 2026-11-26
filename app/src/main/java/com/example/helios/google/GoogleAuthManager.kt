package com.example.helios.google

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleAuthState(
    val signedInEmail: String = "",
    val displayName: String = "",
    val accessToken: String = "",
    val grantedScopes: Set<String> = emptySet(),
    val isAuthorizing: Boolean = false,
    val lastError: String? = null
) {
    val isWorkspaceConnected: Boolean get() = accessToken.isNotBlank()
}

/**
 * Manages Google Sign-In via Jetpack Credential Manager + OAuth 2.0 scope authorization
 * via Play Services AuthorizationClient for Drive, Gmail, and Calendar layers.
 */
class GoogleAuthManager(private val context: Context) {
    companion object {
        private const val TAG = "GoogleAuthManager"

        const val SCOPE_DRIVE_RO = "https://www.googleapis.com/auth/drive.readonly"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_GMAIL_RO = "https://www.googleapis.com/auth/gmail.readonly"
        const val SCOPE_GMAIL_COMPOSE = "https://www.googleapis.com/auth/gmail.compose"
        const val SCOPE_CALENDAR_RO = "https://www.googleapis.com/auth/calendar.readonly"
        const val SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
        const val SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
        const val SCOPE_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

        val ALL_WORKSPACE_SCOPES = listOf(
            SCOPE_DRIVE_RO,
            SCOPE_DRIVE_FILE,
            SCOPE_GMAIL_RO,
            SCOPE_GMAIL_COMPOSE,
            SCOPE_CALENDAR_RO,
            SCOPE_CALENDAR_EVENTS,
            SCOPE_EMAIL,
            SCOPE_PROFILE
        )
    }

    private val _authState = MutableStateFlow(GoogleAuthState())
    val authState: StateFlow<GoogleAuthState> = _authState.asStateFlow()

    private val credentialManager by lazy { CredentialManager.create(context) }

    fun setPersistedEmailHint(email: String) {
        if (email.isNotBlank() && _authState.value.signedInEmail.isBlank()) {
            _authState.value = _authState.value.copy(signedInEmail = email)
        }
    }

    /**
     * Step 1 (Optional identity sign-in via Credential Manager) so Google sets the default account.
     */
    suspend fun signInWithGoogle(activity: Activity): String? {
        _authState.value = _authState.value.copy(isAuthorizing = true, lastError = null)
        return try {
            val webClientIdRes = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )
            if (webClientIdRes != 0) {
                val serverClientId = context.getString(webClientIdRes)
                val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build()
                val result = credentialManager.getCredential(activity, request)
                val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
                _authState.value = _authState.value.copy(
                    signedInEmail = googleCred.id,
                    displayName = googleCred.displayName.orEmpty(),
                    isAuthorizing = false
                )
                googleCred.id
            } else {
                _authState.value = _authState.value.copy(isAuthorizing = false)
                null
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Credential Manager sign-in cancelled", e)
            _authState.value = _authState.value.copy(
                isAuthorizing = false,
                lastError = "Google Sign-In was cancelled or awaiting certificate confirmation."
            )
            null
        } catch (e: Exception) {
            Log.e(TAG, "Sign-In failed", e)
            _authState.value = _authState.value.copy(
                isAuthorizing = false,
                lastError = e.localizedMessage ?: "Google Sign-In failed"
            )
            null
        }
    }

    /**
     * Step 2: Request Workspace OAuth access token via AuthorizationClient.
     * Returns an IntentSenderRequest if user consent UI must be launched, or null if token was granted immediately.
     */
    suspend fun requestWorkspaceAuthorization(
        activity: Activity,
        scopes: List<String> = ALL_WORKSPACE_SCOPES
    ): IntentSenderRequest? {
        _authState.value = _authState.value.copy(isAuthorizing = true, lastError = null)
        return try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(scopes.map { Scope(it) })
                .build()

            val result = suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(activity)
                    .authorize(authRequest)
                    .addOnSuccessListener { res -> cont.resume(res) }
                    .addOnFailureListener { ex -> cont.resumeWithException(ex) }
            }

            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                    ?: throw IllegalStateException("Missing resolution PendingIntent")
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            } else {
                val token = result.accessToken.orEmpty()
                val granted = result.grantedScopes.toSet()
                _authState.value = _authState.value.copy(
                    accessToken = token,
                    grantedScopes = granted,
                    isAuthorizing = false,
                    lastError = if (token.isBlank()) "OAuth returned empty access token" else null
                )
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Workspace OAuth authorization failed", e)
            _authState.value = _authState.value.copy(
                isAuthorizing = false,
                lastError = e.localizedMessage ?: "OAuth authorization failed"
            )
            null
        }
    }

    fun handleAuthorizationResult(data: Intent?) {
        try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken.orEmpty()
            _authState.value = _authState.value.copy(
                accessToken = token,
                grantedScopes = result.grantedScopes.toSet(),
                isAuthorizing = false,
                lastError = if (token.isBlank()) "Authorization cancelled or empty token" else null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed parsing authorization intent result", e)
            _authState.value = _authState.value.copy(
                isAuthorizing = false,
                lastError = e.localizedMessage ?: "Failed to complete Google OAuth"
            )
        }
    }

    fun updateUserInfo(email: String, name: String) {
        _authState.value = _authState.value.copy(
            signedInEmail = email.ifBlank { _authState.value.signedInEmail },
            displayName = name.ifBlank { _authState.value.displayName }
        )
    }

    suspend fun signOut() {
        runCatching {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
        _authState.value = GoogleAuthState()
    }
}
