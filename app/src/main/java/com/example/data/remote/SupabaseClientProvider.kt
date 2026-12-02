package com.example.data.remote

import android.content.Context
import android.util.Log
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import io.github.jan.supabase.serializer.KotlinXSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * Singleton provider for the official Supabase Kotlin SDK client.
 * Configured using public anon credentials injected via Secrets Gradle Plugin / BuildConfig.
 * Privileged keys (service_role) and database passwords are never included.
 */
object SupabaseClientProvider {
    private const val PREFS_NAME = "arenax_supabase_session"
    private const val KEY_SAVED_SESSION = "saved_session"
    private const val KEY_PKCE_CODE_VERIFIER = "pkce_code_verifier"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
        SupabaseConfig.validateConfiguration()
    }

    fun getApplicationContext(): Context? = appContext

    fun isNetworkAvailable(context: Context? = appContext): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) {
                return@runCatching true
            }
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching true
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private class PersistentCodeVerifierCache : CodeVerifierCache {
        @Volatile
        private var inMemoryVerifier: String? = null

        override suspend fun saveCodeVerifier(codeVerifier: String) {
            inMemoryVerifier = codeVerifier
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putString(KEY_PKCE_CODE_VERIFIER, codeVerifier).apply()
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to persist PKCE code verifier: ${e.message}")
                }
            }
        }

        override suspend fun loadCodeVerifier(): String? {
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val stored = prefs.getString(KEY_PKCE_CODE_VERIFIER, null)
                    if (!stored.isNullOrBlank()) {
                        inMemoryVerifier = stored
                        return stored
                    }
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to load PKCE code verifier: ${e.message}")
                }
            }
            return inMemoryVerifier
        }

        override suspend fun deleteCodeVerifier() {
            inMemoryVerifier = null
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().remove(KEY_PKCE_CODE_VERIFIER).apply()
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to delete PKCE code verifier: ${e.message}")
                }
            }
        }
    }

    private class PersistentSessionManager : SessionManager {
        private val json = Json { ignoreUnknownKeys = true }
        private var inMemorySession: UserSession? = null

        override suspend fun saveSession(session: UserSession) {
            inMemorySession = session
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val str = json.encodeToString(UserSession.serializer(), session)
                    prefs.edit().putString(KEY_SAVED_SESSION, str).apply()
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to persist session to preferences: ${e.message}")
                }
            }
        }

        override suspend fun loadSession(): UserSession? {
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val str = prefs.getString(KEY_SAVED_SESSION, null)
                    if (!str.isNullOrBlank()) {
                        val session = json.decodeFromString(UserSession.serializer(), str)
                        if (session.refreshToken.isBlank()) {
                            prefs.edit()
                                .remove(KEY_SAVED_SESSION)
                                .remove(KEY_PKCE_CODE_VERIFIER)
                                .apply()
                            inMemorySession = null
                            return null
                        }
                        inMemorySession = session
                        return session
                    }
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to load session from preferences: ${e.message}")
                    clearPersistedSessionPrefs()
                }
            }
            return inMemorySession
        }

        override suspend fun deleteSession() {
            inMemorySession = null
            clearPersistedSessionPrefs()
        }
    }

    fun isInvalidRefreshTokenError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return "refresh token not found" in lower ||
            "invalid refresh token" in lower ||
            "refresh_token_not_found" in lower ||
            ("invalid_grant" in lower && "refresh" in lower)
    }

    fun isTransientNetworkError(e: Throwable?): Boolean {
        if (e == null) return false
        if (e is java.io.IOException) return true
        val lower = (e.message ?: "").lowercase()
        return "unable to resolve host" in lower ||
            "unknownhostexception" in lower ||
            "connectexception" in lower ||
            "sockettimeoutexception" in lower ||
            "failed to connect" in lower ||
            "timeout" in lower ||
            "network is unreachable" in lower ||
            "software caused connection abort" in lower ||
            "connection reset" in lower ||
            "unresolvedaddressexception" in lower
    }

    fun hasPersistedSessionPrefs(): Boolean {
        val ctx = appContext ?: return false
        return try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val str = prefs.getString(KEY_SAVED_SESSION, null)
            !str.isNullOrBlank() && str.contains("refreshToken")
        } catch (e: Exception) {
            false
        }
    }

    fun clearPersistedSessionPrefs() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .remove(KEY_SAVED_SESSION)
                .remove(KEY_PKCE_CODE_VERIFIER)
                .apply()
        } catch (e: Exception) {
            Log.w("SupabaseClientProvider", "Failed to clear persisted session preferences: ${e.message}")
        }
    }

    suspend fun clearDeadSession() {
        clearPersistedSessionPrefs()
        try {
            if (SupabaseConfig.isLiveConfigured) {
                client.auth.clearSession()
            }
        } catch (e: Exception) {
            Log.w("SupabaseClientProvider", "Failed to clear in-memory auth session: ${e.message}")
        }
    }

    /**
     * Synchronously returns the active JWT access token for authenticated Storage requests,
     * falling back to the persisted session in SharedPreferences if the Auth plugin has not
     * finished hydrating in-memory state yet.
     */
    fun getCurrentAccessTokenOrNull(): String? {
        runCatching {
            val inMemory = client.auth.currentAccessTokenOrNull()
            if (!inMemory.isNullOrBlank()) return inMemory
        }
        val ctx = appContext ?: return null
        return runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val str = prefs.getString(KEY_SAVED_SESSION, null) ?: return null
            val session = Json { ignoreUnknownKeys = true }.decodeFromString(UserSession.serializer(), str)
            session.accessToken.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Resolves a fresh JWT access token for authenticated Storage downloads, awaiting
     * session initialization when needed.
     */
    suspend fun resolveAccessTokenAsync(): String? {
        getCurrentAccessTokenOrNull()?.let { if (it.isNotBlank()) return it }
        return runCatching {
            client.auth.awaitInitialization()
            client.auth.currentAccessTokenOrNull() ?: getCurrentAccessTokenOrNull()
        }.getOrElse {
            getCurrentAccessTokenOrNull()
        }
    }

    fun getCurrentUserIdOrNull(): String? {
        runCatching {
            val uid = client.auth.currentUserOrNull()?.id
            if (!uid.isNullOrBlank()) return uid
        }
        val ctx = appContext ?: return null
        return runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val str = prefs.getString(KEY_SAVED_SESSION, null) ?: return null
            val session = Json { ignoreUnknownKeys = true }.decodeFromString(UserSession.serializer(), str)
            session.user?.id?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    val client: SupabaseClient by lazy {
        val cleanUrl = SupabaseConfig.supabaseUrl
        val anonKey = SupabaseConfig.supabaseAnonKey

        Log.d("SupabaseClientProvider", "Initializing Supabase client: isLiveConfigured=${SupabaseConfig.isLiveConfigured}")

        createSupabaseClient(
            supabaseUrl = cleanUrl,
            supabaseKey = anonKey
        ) {
            defaultSerializer = KotlinXSerializer(
                Json {
                    ignoreUnknownKeys = true
                    coerceInputValues = true
                    encodeDefaults = true
                    explicitNulls = false
                }
            )
            httpEngine = OkHttp.create {
                config {
                    retryOnConnectionFailure(true)
                    pingInterval(20, TimeUnit.SECONDS)
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(25, TimeUnit.SECONDS)
                }
            }
            requestTimeout = 25.seconds
            install(Auth) {
                scheme = SupabaseConfig.AUTH_REDIRECT_SCHEME
                host = SupabaseConfig.AUTH_REDIRECT_HOST
                defaultRedirectUrl = SupabaseConfig.AUTH_REDIRECT_URL
                codeVerifierCache = PersistentCodeVerifierCache()
                sessionManager = PersistentSessionManager()
            }
            install(Postgrest)
            install(Realtime) {
                reconnectDelay = 15.seconds
                heartbeatInterval = 20.seconds
            }
            install(Storage)
        }
    }
}


