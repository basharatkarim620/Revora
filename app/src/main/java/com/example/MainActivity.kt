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

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            android.util.Log.e("ArenaX_Crash", "FATAL CRASH on thread ${thread.name}: ${throwable.message}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            enableEdgeToEdge()
        } catch (e: Exception) {
            android.util.Log.w("ArenaX", "enableEdgeToEdge fallback on this device API level", e)
        }

        com.example.ui.theme.ThemeManager.init(applicationContext)
        com.example.data.remote.SupabaseClientProvider.init(applicationContext)
        val database = ArenaXDatabase.getInstance(applicationContext)
        val repository = ArenaXRepository(database.arenaXDao())
        val factory = ArenaXViewModelFactory(repository)
        viewModel = ViewModelProvider(this, factory)[ArenaXViewModel::class.java]

        viewModel.handleAuthCallbackIntent(intent)

        setContent {
            MyApplicationTheme {
                ArenaXApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::viewModel.isInitialized) {
            viewModel.handleAuthCallbackIntent(intent)
        }
    }
}
