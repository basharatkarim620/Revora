package com.example.data.remote

import com.example.BuildConfig

/**
 * Configuration contract for Supabase Backend (Auth, PostgreSQL DB, Realtime, Edge Functions).
 * Authoritatively reads public credentials from BuildConfig generated via Secrets Gradle Plugin / .env.
 * Privileged keys (service_role) and database passwords are never included.
 */
object SupabaseConfig {

    const val AUTH_REDIRECT_SCHEME = "com.aistudio.revora.tqrvsm"
    const val AUTH_REDIRECT_HOST = "login-callback"
    const val AUTH_REDIRECT_URL = "$AUTH_REDIRECT_SCHEME://$AUTH_REDIRECT_HOST"

    fun cleanUrl(raw: String): String {
        var u = raw.trim()
        while (u.endsWith("/")) {
            u = u.removeSuffix("/")
        }
        if (u.endsWith("/rest/v1")) {
            u = u.removeSuffix("/rest/v1")
        }
        if (u.endsWith("/auth/v1")) {
            u = u.removeSuffix("/auth/v1")
        }
        while (u.endsWith("/")) {
            u = u.removeSuffix("/")
        }
        return u
    }

    val supabaseUrl: String
        get() = cleanUrl(BuildConfig.SUPABASE_URL.ifBlank { "https://placeholder.supabase.co" })

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.ifBlank { "placeholder-anon-key" }.trim()

    val isLiveConfigured: Boolean
        get() = supabaseUrl.isNotBlank() &&
                supabaseAnonKey.isNotBlank() &&
                !supabaseUrl.contains("placeholder.supabase.co") &&
                !supabaseUrl.contains("your-project.supabase.co") &&
                !supabaseAnonKey.contains("placeholder-anon-key") &&
                !supabaseAnonKey.contains("your-anon-key")
}

