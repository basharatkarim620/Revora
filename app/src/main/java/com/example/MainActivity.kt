package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.ArenaXDatabase
import com.example.data.repository.ArenaXRepository
import com.example.ui.ArenaXApp
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.ui.viewmodel.ArenaXViewModelFactory

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: ArenaXViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        installCrashShieldOnce()

        try {
            enableEdgeToEdge()
        } catch (e: Throwable) {
            android.util.Log.w("ArenaX", "enableEdgeToEdge fallback on this device API level", e)
        }

        runCatching { com.example.ui.theme.ThemeManager.init(applicationContext) }
            .onFailure { android.util.Log.w("ArenaX", "ThemeManager init warning", it) }

        runCatching { com.example.data.remote.SupabaseClientProvider.init(applicationContext) }
            .onFailure { android.util.Log.w("ArenaX", "SupabaseClientProvider init warning", it) }

        runCatching { com.example.service.RevoraFirebaseMessagingService.createNotificationChannels(applicationContext) }
            .onFailure { android.util.Log.w("ArenaX", "Notification channel init warning", it) }

        runCatching { com.example.data.remote.SupabaseConfig.initPersistentSeenState(applicationContext) }
        runCatching { com.example.data.remote.SupabaseConfig.initNotificationPreferences(applicationContext) }
        runCatching { com.example.data.remote.SupabaseConfig.initBlockedUsersState(applicationContext) }
        runCatching { com.example.data.remote.SupabaseConfig.initDeletedMessagesState(applicationContext) }
        runCatching {
            val authStorageOkHttpClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val original = chain.request()
                    val urlStr = original.url.toString()
                    if (com.example.data.remote.SupabaseConfig.isAuthenticatedStorageUrl(urlStr)) {
                        val builder = original.newBuilder()
                        val anonKey = com.example.data.remote.SupabaseConfig.supabaseAnonKey
                        if (anonKey.isNotBlank() && original.header("apikey").isNullOrBlank()) {
                            builder.header("apikey", anonKey)
                        }
                        if (original.header("Authorization").isNullOrBlank()) {
                            val token = com.example.data.remote.SupabaseClientProvider.getCurrentAccessTokenOrNull()
                            if (!token.isNullOrBlank()) {
                                builder.header("Authorization", "Bearer $token")
                            }
                        }
                        chain.proceed(builder.build())
                    } else {
                        chain.proceed(original)
                    }
                }
                .build()

            val imageLoader = coil.ImageLoader.Builder(applicationContext)
                .okHttpClient(authStorageOkHttpClient)
                .memoryCache {
                    coil.memory.MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    coil.disk.DiskCache.Builder()
                        .directory(applicationContext.cacheDir.resolve("revora_image_cache"))
                        .maxSizeBytes(150L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .crossfade(true)
                .build()
            coil.Coil.setImageLoader(imageLoader)
        }.onFailure { android.util.Log.w("ArenaX", "Coil persistent ImageLoader init warning", it) }

        val database = ArenaXDatabase.getInstance(applicationContext)
        val repository = ArenaXRepository(database.arenaXDao())
        val factory = ArenaXViewModelFactory(repository)
        viewModel = ViewModelProvider(this, factory)[ArenaXViewModel::class.java]

        runCatching { viewModel.handleAuthCallbackIntent(intent) }
            .onFailure { android.util.Log.w("ArenaX", "Auth callback intent warning", it) }
        runCatching { viewModel.handleNotificationIntent(intent) }
            .onFailure { android.util.Log.w("ArenaX", "Notification intent warning", it) }

        // Asynchronously retrieve current FCM registration token, cache locally, and sync with backend
        try {
            com.google.firebase.FirebaseApp.initializeApp(applicationContext)
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                .addOnCompleteListener { task ->
                    try {
                        if (task.isSuccessful) {
                            val token = task.result
                            if (!token.isNullOrBlank()) {
                                com.example.service.RevoraFcmTokenManager.saveToken(applicationContext, token)
                                if (::viewModel.isInitialized) {
                                    viewModel.syncDeviceToken(applicationContext)
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        android.util.Log.w("ArenaX", "FCM token listener warning: ${t.message}")
                    }
                }
        } catch (t: Throwable) {
            android.util.Log.w("ArenaX", "FCM token initialization deferred: ${t.message}")
        }

        setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::viewModel.isInitialized) {
            runCatching { viewModel.onAppForegrounded() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && ::viewModel.isInitialized) {
            runCatching { viewModel.onAppBackgrounded() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::viewModel.isInitialized) {
            runCatching { viewModel.handleAuthCallbackIntent(intent) }
            runCatching { viewModel.handleNotificationIntent(intent) }
        }
    }

    companion object {
        @Volatile
        private var crashShieldInstalled = false

        private fun installCrashShieldOnce() {
            if (crashShieldInstalled) return
            synchronized(this) {
                if (crashShieldInstalled) return
                val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    android.util.Log.e(
                        "ArenaX_Crash",
                        "Uncaught exception on thread ${thread.name}: ${throwable.message}",
                        throwable
                    )
                    val isMainThread = thread === android.os.Looper.getMainLooper()?.thread
                    if (isMainThread || throwable is OutOfMemoryError) {
                        defaultHandler?.uncaughtException(thread, throwable)
                    }
                }
                crashShieldInstalled = true
            }
        }
    }
}
