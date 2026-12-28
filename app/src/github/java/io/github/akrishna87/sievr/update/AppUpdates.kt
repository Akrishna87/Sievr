package io.github.akrishna87.sievr.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.akrishna87.sievr.R
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.work.Notifier

/**
 * Updates for the APK people install from GitHub. The Play version has its own do-nothing copy of this file and
 * UpdateUi.kt in src/play, because Google Play only allows an app to be updated through Play.
 */
object AppUpdates {
    private const val UPDATES = "updates"

    lateinit var checker: UpdateChecker
        private set

    fun init(context: Context) {
        checker = UpdateChecker(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(UPDATES, "App updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "When a new version of Sievr is ready to download"
        })
    }

    /** Looks for a new release and, if the user wants to be told, notifies once. */
    suspend fun check(app: SievrApp) {
        val v = checker.check() ?: return
        if (app.user.data.value.updateAlerts && Notifier.canNotify(app) && checker.shouldNotify(v)) {
            showUpdate(app, v.versionName, checker.apkUrl, v.notes)
        }
    }

    /** "Sievr X is available": tapping opens the download in the browser, which installs it over this version. */
    private fun showUpdate(context: Context, versionName: String, apkUrl: String, whatsNew: String = "") {
        if (!Notifier.canNotify(context)) return
        val pending = PendingIntent.getActivity(
            context, "update".hashCode(),
            Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Sievr $versionName is available")
            .setContentText("Tap to download, then open the file to update. Your screens and portfolio are kept.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                (if (whatsNew.isNotBlank()) "New: $whatsNew\n" else "") +
                    "Tap to download, then open the file to update. Your screens, watchlists and portfolio are kept.",
            ))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify("update".hashCode(), notification)
        } catch (_: SecurityException) {
        }
    }
}
