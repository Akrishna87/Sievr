package io.github.akrishna87.sievr

import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.ui.theme.SievrTheme

/**
 * The lock screen: a separate screen on top of the app, so it also covers any open dialog. The phone's own
 * fingerprint, face or PIN check does the unlocking; Sievr never sees or stores any of them.
 */
class LockActivity : ComponentActivity() {
    private var asking = false
    private var asked = false

    private val keyguard = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        asking = false
        if (result.resultCode == RESULT_OK) unlocked()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Back leaves the app; it must not reveal what's underneath.
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        val user = SievrApp.instance.user.data.value
        setContent {
            SievrTheme(user.theme, user.fontScale, user.fontFamily, user.skinColor, user.skinTint) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Sievr is locked", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { ask() }) { Text("Unlock") }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Ask straight away, once; after a cancel the button asks again.
        if (!asked) ask()
    }

    private fun unlocked() {
        AppLock.unlock()
        finish()
    }

    private fun ask() {
        if (asking) return
        asked = true
        if (!AppLock.canLock(this)) return unlocked()
        asking = true
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricPrompt.Builder(this)
                .setTitle("Unlock Sievr")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
                .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        asking = false
                        unlocked()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        asking = false
                    }
                })
        } else {
            // Older Android: its own "confirm your screen lock" screen, which offers fingerprint where set up.
            @Suppress("DEPRECATION")
            val intent: Intent? = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Unlock Sievr", null)
            if (intent != null) keyguard.launch(intent) else unlocked()
        }
    }
}
