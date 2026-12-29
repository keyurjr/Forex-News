package com.forexnews.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.Settings
import com.forexnews.app.ui.navigation.AppNav
import com.forexnews.app.ui.theme.ForexNewsTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by ServiceLocator.settings.settings
                .collectAsStateWithLifecycle(initialValue = Settings())
            ForexNewsTheme(settings = settings) {
                AppNav()
            }
        }

        maybeAskNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val settings = ServiceLocator.settings.current()
            runCatching { ServiceLocator.scheduler.rescheduleAll() }
            if (settings.refreshOnOpen) {
                runCatching { ServiceLocator.calendar.refresh() }
                runCatching { ServiceLocator.news.refresh() }
            }
        }
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
