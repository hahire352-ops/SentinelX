package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.ui.theme.SentinelTheme
import com.example.ui.theme.SentinelXTheme
import com.sentinelx.app.AlertManager
import com.sentinelx.app.BiometricAuthHelper
import com.sentinelx.app.BiometricStatus
import com.sentinelx.app.SentinelViewModel
import com.sentinelx.app.ui.SentinelXApp

class MainActivity : FragmentActivity() {

    private val viewModel: SentinelViewModel by viewModels()

    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
            Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
            else -> Unit
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        // Do NOT force FLAG_SECURE on startup: Android SurfaceFlinger renders FLAG_SECURE
        // windows as completely black in screen-streaming emulator previews. Users can still
        // opt into FLAG_SECURE manually inside the Safety tab on a physical device.
        runCatching { AlertManager.createChannel(this) }
        lifecycle.addObserver(lifecycleObserver)

        val biometricStatus = runCatching { BiometricAuthHelper.status(this) }
            .getOrDefault(BiometricStatus.UNAVAILABLE)

        runCatching {
            setContent {
                SentinelXTheme {
                    SentinelXApp(
                        viewModel = viewModel,
                        biometricStatus = biometricStatus,
                        onRequestBiometricUnlock = {
                            runCatching {
                                BiometricAuthHelper.promptUnlock(
                                    activity = this,
                                    onSuccess = { viewModel.onBiometricUnlockSucceeded() },
                                    onError = { message -> viewModel.setPinError(message) }
                                )
                            }.onFailure { err ->
                                viewModel.setPinError(err.message ?: "Biometric prompt unavailable.")
                            }
                        },
                        onTestBiometricPrompt = {
                            runCatching {
                                BiometricAuthHelper.promptUnlock(
                                    activity = this,
                                    title = "SENTINEL X Biometric Check",
                                    subtitle = "Verify your device biometric lock",
                                    negativeButtonText = "Cancel",
                                    onSuccess = { viewModel.showMessage("Biometric verification succeeded") },
                                    onError = { message -> viewModel.showMessage(message) }
                                )
                            }.onFailure { err ->
                                viewModel.showMessage(err.message ?: "Biometric prompt unavailable.")
                            }
                        },
                        onScreenCaptureBlockedChanged = { blocked ->
                            if (blocked) {
                                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            } else {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            }
                        }
                    )
                }
            }
        }.onFailure { err ->
            setContent {
                SentinelXTheme {
                    StartupCrashFallback(
                        message = err.message ?: "Unexpected initialization error.",
                        onRetry = { recreate() }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        lifecycle.removeObserver(lifecycleObserver)
        super.onDestroy()
    }
}

@Composable
private fun StartupCrashFallback(
    message: String,
    onRetry: () -> Unit
) {
    val accents = SentinelTheme.accents
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Startup error",
                    tint = accents.danger,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "SENTINEL X could not start",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("startup_retry_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Retry Launch")
                }
            }
        }
    }
}

