package io.github.akrishna87.sievr

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import io.github.akrishna87.sievr.ui.SievrRoot

class MainActivity : ComponentActivity() {
    /** A stock to open, from a notification. */
    private val pendingSymbol = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after a rotation the notification's stock has already been opened.
        if (savedInstanceState == null) pendingSymbol.value = intent?.getStringExtra(EXTRA_SYMBOL)
        setContent { SievrRoot(pendingSymbol) }
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.needed(this)) startActivity(Intent(this, LockActivity::class.java))
        // The recent-apps preview shouldn't show the portfolio when the lock is on.
        val locked = SievrApp.instance.user.data.value.appLock
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!locked)
        else window.setFlags(if (locked) WindowManager.LayoutParams.FLAG_SECURE else 0, WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_SYMBOL)?.let { pendingSymbol.value = it }
    }

    companion object {
        const val EXTRA_SYMBOL = "symbol"
    }
}
