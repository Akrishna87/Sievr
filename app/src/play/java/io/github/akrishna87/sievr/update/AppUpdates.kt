package io.github.akrishna87.sievr.update

import android.app.NotificationManager
import android.content.Context
import io.github.akrishna87.sievr.SievrApp

/** Google Play updates this version itself, so there is nothing to check. The GitHub APK's updater is in src/github. */
object AppUpdates {
    fun init(context: Context) {
        // Left behind when this version is installed over the GitHub APK.
        context.getSystemService(NotificationManager::class.java).deleteNotificationChannel("updates")
    }

    @Suppress("UNUSED_PARAMETER", "RedundantSuspendModifier")
    suspend fun check(app: SievrApp) = Unit
}
