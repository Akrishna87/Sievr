package io.github.akrishna87.sievr

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Whether the app is locked: it starts locked, and locks again after being out of sight for a while. */
object AppLock {
    var locked by mutableStateOf(true)
        private set
    private var visible = 0
    private var leftAt = 0L

    /** A quick glance elsewhere or a rotation doesn't ask again. */
    private const val GRACE_MS = 5_000L

    fun unlock() {
        locked = false
        leftAt = 0L
    }

    fun lock() {
        locked = true
    }

    /** Only lock when the phone has a screen lock to unlock with, so a restored setting can't shut anyone out. */
    fun canLock(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun needed(context: Context): Boolean = locked && SievrApp.instance.user.data.value.appLock && canLock(context)

    fun watch(app: Application) = app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (visible++ == 0 && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) locked = true
        }

        override fun onActivityStopped(activity: Activity) {
            if (--visible == 0 && !locked) leftAt = SystemClock.elapsedRealtime()
        }

        override fun onActivityCreated(activity: Activity, state: Bundle?) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    })
}
