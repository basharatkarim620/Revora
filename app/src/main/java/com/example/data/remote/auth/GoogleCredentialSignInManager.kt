package com.example.data.remote.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.os.Build
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.withTimeoutOrNull
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.remote.SupabaseConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom

sealed class GoogleCredentialResult {
    data class Success(
        val idToken: String,
        val rawNonce: String,
        val email: String,
        val displayName: String = "",
        val avatarUrl: String = ""
    ) : GoogleCredentialResult()

    object Cancelled : GoogleCredentialResult()

    data class Error(
        val message: String,
        val cause: Throwable? = null
    ) : GoogleCredentialResult()
}

interface GoogleCredentialAuthenticator {
    suspend fun requestGoogleIdToken(context: Context): GoogleCredentialResult
    suspend fun clearCredentialState(context: Context)
}

open class DefaultGoogleCredentialAuthenticator(
    private val webClientIdProvider: () -> String = { SupabaseConfig.googleWebClientId },
    private val isConfiguredProvider: () -> Boolean = { SupabaseConfig.isGoogleWebClientIdConfigured }
) : GoogleCredentialAuthenticator {

    private val tag = "ArenaX_GoogleAuth"

    override suspend fun requestGoogleIdToken(context: Context): GoogleCredentialResult {
        val webClientId = webClientIdProvider().trim()
        if (!isConfiguredProvider() || webClientId.isBlank()) {
            Log.w(tag, "Google Sign-In aborted: GOOGLE_WEB_CLIENT_ID is not configured")
            return GoogleCredentialResult.Error(
                "Google Sign-In is not configured yet. Please set GOOGLE_WEB_CLIENT_ID in AI Studio Secrets."
            )
        }

        val activity = context.findActivity()
        val credentialContext: Context = if (activity != null) {
            MutableContextWrapper(activity)
        } else {
            context
        }

        return try {
            val credentialManager = CredentialManager.create(credentialContext)
            val (rawNonce, hashedNonce) = generateNoncePair()

            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(hashedNonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val response = credentialManager.getCredential(
                context = credentialContext,
                request = request
            )
            parseCredentialResponse(response = response, rawNonce = rawNonce)
        } catch (_: GetCredentialCancellationException) {
            Log.d(tag, "User cancelled Google Credential Manager prompt")
            GoogleCredentialResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(tag, "No Google credential available on device: ${e.message}")
            GoogleCredentialResult.Error(
                "No Google account is signed in on this device. Please add a Google account in Android Settings and try again.",
                e
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.w(tag, "Credential provider configuration error: ${e.message}")
            GoogleCredentialResult.Error(
                "Google Play Services or Credential Manager is unavailable on this device.",
                e
            )
        } catch (e: GetCredentialInterruptedException) {
            Log.w(tag, "Google sign-in interrupted: ${e.message}")
            GoogleCredentialResult.Error(
                "Google verification was interrupted. Please try again.",
                e
            )
        } catch (e: GetCredentialException) {
            val lower = e.message.orEmpty().lowercase()
            val msg = when {
                "cancel" in lower -> return GoogleCredentialResult.Cancelled
                "network" in lower || "timeout" in lower || "connect" in lower || "16:" in lower ->
                    "Network connection error while contacting Google. Please check your internet and try again."
                "developer error" in lower || "10:" in lower || "sha" in lower || "client" in lower ->
                    "Google OAuth configuration mismatch. Verify your Android SHA-1 and Web Client ID in Google Cloud Console."
                else -> "Google verification failed. Please try again."
            }
            Log.w(tag, "Credential Manager error: ${e.type} / ${e.message}")
            GoogleCredentialResult.Error(msg, e)
        } catch (e: Throwable) {
            Log.w(tag, "Unexpected error requesting Google credential: ${e.message}")
            GoogleCredentialResult.Error(
                "Unable to launch Google verification. Please try again.",
                e
            )
        }
    }

    override suspend fun clearCredentialState(context: Context) {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return
        }
        try {
            val completed = withTimeoutOrNull(1_500L) {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
                true
            }
            if (completed == null) {
                Log.w(tag, "Timed out clearing Credential Manager state; continuing logout")
            }
        } catch (e: Throwable) {
            Log.w(tag, "Unable to clear Credential Manager state: ${e.message}")
        }
    }

    internal fun parseCredentialResponse(
        response: GetCredentialResponse,
        rawNonce: String
    ): GoogleCredentialResult {
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return try {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken.trim()
                if (idToken.isBlank()) {
                    return GoogleCredentialResult.Error("Google did not return a valid identity token.")
                }
                val email = googleIdTokenCredential.id.trim()
                val displayName = googleIdTokenCredential.displayName.orEmpty().trim()
                val avatarUrl = googleIdTokenCredential.profilePictureUri?.toString().orEmpty().trim()
                GoogleCredentialResult.Success(
                    idToken = idToken,
                    rawNonce = rawNonce,
                    email = email,
                    displayName = displayName,
                    avatarUrl = avatarUrl
                )
            } catch (e: GoogleIdTokenParsingException) {
                Log.w(tag, "Invalid Google ID token response: ${e.message}")
                GoogleCredentialResult.Error("Received an invalid Google identity response. Please try again.", e)
            }
        }
        Log.w(tag, "Unexpected credential type returned by Credential Manager: ${credential.type}")
        return GoogleCredentialResult.Error("Unsupported credential type returned. Please select a Google account.")
    }

    companion object {
        fun generateNoncePair(byteLength: Int = 32): Pair<String, String> {
            val randomBytes = ByteArray(byteLength)
            SecureRandom().nextBytes(randomBytes)
            val rawNonce = Base64.encodeToString(
                randomBytes,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray(Charsets.UTF_8))
            val hashedNonce = digest.joinToString("") { "%02x".format(it) }
            return rawNonce to hashedNonce
        }

        private tailrec fun Context.findActivity(): Activity? = when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }
    }
}
