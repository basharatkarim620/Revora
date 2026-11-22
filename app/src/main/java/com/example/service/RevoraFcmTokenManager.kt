package com.example.service

import android.content.Context
import android.os.Build
import android.util.Log
import java.util.UUID

/**
 * Local manager for Firebase Cloud Messaging device registration tokens and stable installation IDs.
 *
 * Security & Privacy:
 * - Uses a randomized local installation UUID, NOT hardware IMEI/serial identifiers.
 * - Manages tokens safely for authenticated Supabase registration.
 */
object RevoraFcmTokenManager {

    private const val PREFS_NAME = "revora_fcm_prefs"
    private const val KEY_FCM_TOKEN = "fcm_registration_token"
    private const val KEY_DEVICE_ID = "fcm_installation_device_id"
    private const val KEY_TOKEN_UPDATED_AT = "fcm_token_updated_at"
    private const val TAG = "Revora_FCM"

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var deviceId = prefs.getString(KEY_DEVICE_ID, null)
        if (deviceId.isNullOrBlank()) {
            deviceId = "dev_" + UUID.randomUUID().toString()
            prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply()
        }
        return deviceId
    }

    fun getDeviceModel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
    }

    fun saveToken(context: Context, token: String) {
        if (token.isBlank()) return
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_FCM_TOKEN, token.trim())
                .putLong(KEY_TOKEN_UPDATED_AT, System.currentTimeMillis())
                .apply()
            Log.d(TAG, "FCM registration token safely cached locally (length: ${token.length})")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cache FCM token: ${e.message}")
        }
    }

    fun getToken(context: Context): String? {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(KEY_FCM_TOKEN, null)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read FCM token: ${e.message}")
            null
        }
    }

    fun clearLocalToken(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().remove(KEY_FCM_TOKEN).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear local FCM token: ${e.message}")
        }
    }
}
