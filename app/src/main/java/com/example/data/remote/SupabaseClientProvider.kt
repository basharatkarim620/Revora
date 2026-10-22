package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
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
                        inMemorySession = session
                        return session
                    }
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to load session from preferences: ${e.message}")
                }
            }
            return inMemorySession
        }

        override suspend fun deleteSession() {
            inMemorySession = null
            val ctx = appContext
            if (ctx != null) {
                try {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit()
                        .remove(KEY_SAVED_SESSION)
                        .remove(KEY_PKCE_CODE_VERIFIER)
                        .apply()
                } catch (e: Exception) {
                    Log.w("SupabaseClientProvider", "Failed to delete session: ${e.message}")
                }
            }
        }
    }

    val client: SupabaseClient by lazy {
        val cleanUrl = SupabaseConfig.supabaseUrl
        val anonKey = SupabaseConfig.supabaseAnonKey

        Log.d("SupabaseClientProvider", "Initializing Supabase client: isLiveConfigured=${SupabaseConfig.isLiveConfigured}")

        createSupabaseClient(
            supabaseUrl = cleanUrl,
            supabaseKey = anonKey
        ) {
            install(Auth) {
                scheme = SupabaseConfig.AUTH_REDIRECT_SCHEME
                host = SupabaseConfig.AUTH_REDIRECT_HOST
                defaultRedirectUrl = SupabaseConfig.AUTH_REDIRECT_URL
                codeVerifierCache = PersistentCodeVerifierCache()
                sessionManager = PersistentSessionManager()
            }
            install(Postgrest)
            install(Realtime)
            install(Storage)
        }
    }
}

