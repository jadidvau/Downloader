package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import com.example.ui.QuantumDashboardScreen
import com.example.ui.QuantumViewModel
import com.example.ui.theme.QuantumTheme

class MainActivity : ComponentActivity() {
    private val viewModel: QuantumViewModel by viewModels()
    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        handleIncomingIntent(intent)
        viewModel.checkForUpdatesOnLaunch()

        setContent {
            QuantumTheme {
                // Request POST_NOTIFICATIONS on Android 13+ for foreground download controls
                val notificationLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { /* Handled gracefully — downloads still proceed */ }
                )
                // Request legacy WRITE_EXTERNAL_STORAGE only on API 24-28
                val storageLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { /* Handled gracefully — falls back to app external Downloads/ */ }
                )

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    }
                }

                QuantumDashboardScreen(
                    viewModel = viewModel,
                    isInPipMode = isInPipMode
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onResume() {
        super.onResume()
        // If user just returned from "Install unknown apps" Settings, auto-continue installation
        viewModel.retryInstallIfPending()
        // Safely detect newly copied download URLs for the floating neon banner
        viewModel.checkClipboardForLink()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        viewModel.handleIncomingExternalLink(
                            rawText = sharedText,
                            mimeType = null,
                            isViewAction = false
                        )
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val targetUrl = intent.dataString
                if (!targetUrl.isNullOrBlank()) {
                    viewModel.handleIncomingExternalLink(
                        rawText = targetUrl,
                        mimeType = intent.type,
                        isViewAction = true
                    )
                }
            }
        }
    }
}
