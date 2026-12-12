package com.salati.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salati.app.SalatiApp
import com.salati.app.domain.model.ThemeMode
import com.salati.app.ui.navigation.SalatiNavHost
import com.salati.app.ui.theme.SalatiTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Single activity. Extends AppCompatActivity so per-app language changes
 * (AppCompatDelegate.setApplicationLocales) work on Android 8–12 as well.
 */
class MainActivity : AppCompatActivity() {

    /** Adhkar category to open, set by a smart-adhkar notification. */
    private val pendingAdhkar = MutableStateFlow<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        val container = (application as SalatiApp).container
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
            val onboardingDone by container.runtimeState.onboardingDone.collectAsStateWithLifecycle(initialValue = null)
            splash.setKeepOnScreenCondition { onboardingDone == null }
            SalatiTheme(
                themeMode = settings?.themeMode ?: ThemeMode.DARK,
                dynamicColor = settings?.dynamicColor ?: false,
            ) {
                val done = onboardingDone
                if (done == null) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                } else {
                    SalatiNavHost(
                        startOnSetup = !done,
                        pendingAdhkar = pendingAdhkar,
                        onAdhkarHandled = { pendingAdhkar.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getIntExtra(EXTRA_OPEN_ADHKAR, -1) ?: -1
        if (id > 0) {
            pendingAdhkar.value = id
            intent?.removeExtra(EXTRA_OPEN_ADHKAR)
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions (exact alarms, DND, location) may have changed while the user was in system settings.
        val app = application as SalatiApp
        app.appScope.launch {
            runCatching { app.container.scheduleCoordinator.rescheduleAll() }
            runCatching { app.container.smartAdhkar.registerGeofences() }
        }
    }

    companion object {
        const val EXTRA_OPEN_ADHKAR = "open_adhkar"
    }
}
