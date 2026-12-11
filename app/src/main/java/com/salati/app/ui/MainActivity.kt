package com.salati.app.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salati.app.SalatiApp
import com.salati.app.domain.model.ThemeMode
import com.salati.app.ui.navigation.SalatiNavHost
import com.salati.app.ui.theme.SalatiTheme
import kotlinx.coroutines.launch

/**
 * Single activity. Extends AppCompatActivity so per-app language changes
 * (AppCompatDelegate.setApplicationLocales) work on Android 8–12 as well.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SalatiApp).container
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
            SalatiTheme(
                themeMode = settings?.themeMode ?: ThemeMode.SYSTEM,
                dynamicColor = settings?.dynamicColor ?: false,
            ) {
                SalatiNavHost()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions (exact alarms, DND) may have changed while the user was in system settings.
        val app = application as SalatiApp
        app.appScope.launch { runCatching { app.container.scheduleCoordinator.rescheduleAll() } }
    }
}
