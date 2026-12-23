package com.projectgraphite.strata.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.projectgraphite.strata.core
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Icons

private const val GRACE = 60_000L

@Composable
fun Locked(content: @Composable () -> Unit) {
    val activity = LocalActivity.current!!
    var open by remember { mutableStateOf(!core.settings.locked) }
    var leftAt by rememberSaveable { mutableLongStateOf(0L) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) open = true }
    val ask = { unlock(activity, { confirm.launch(it) }) { open = true } }
    val secret = core.settings.locked
    SideEffect { activity.window.run { if (secret) addFlags(WindowManager.LayoutParams.FLAG_SECURE) else clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftAt = SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (core.settings.locked && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > GRACE) open = false
    }
    if (open) {
        content()
    } else {
        LaunchedEffect(Unit) { ask() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Empty(Icons.lock, "Strata is locked", "Unlock with your fingerprint, face or screen lock.", action = "Unlock", onAction = ask) }
    }
}

fun canLock(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

@Suppress("DEPRECATION")
private fun unlock(activity: Activity, onConfirm: (Intent) -> Unit, onOpen: () -> Unit) {
    val keyguard = activity.getSystemService(KeyguardManager::class.java)
    if (!keyguard.isDeviceSecure) return onOpen()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return onConfirm(keyguard.createConfirmDeviceCredentialIntent("Unlock Strata", null))
    BiometricPrompt.Builder(activity)
        .setTitle("Unlock Strata")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        .build()
        .authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOpen()
        })
}
