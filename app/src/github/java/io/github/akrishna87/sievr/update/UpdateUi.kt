package io.github.akrishna87.sievr.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.akrishna87.sievr.BuildConfig
import kotlinx.coroutines.launch

/** "A new version is ready" strip above the tabs; tapping downloads the APK in the browser. */
@Composable
fun UpdateBar() {
    val available by AppUpdates.checker.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val v = available ?: return
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Sievr ${v.versionName} is ready", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdates.checker.apkUrl))) }) { Text("Update") }
        }
    }
}

/** The "Check for updates" row on the More tab. */
@Composable
fun UpdateItem() {
    val updates = AppUpdates.checker
    val available by updates.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val v = available
    ListItem(
        headlineContent = { Text(if (v != null) "Update to ${v.versionName}" else "Check for updates") },
        supportingContent = {
            Text(
                when {
                    v != null -> "Tap to download, then open the file. Your data is kept."
                    checking -> "Checking…"
                    checked -> "You have the latest version (${BuildConfig.VERSION_NAME})."
                    else -> "Installed: ${BuildConfig.VERSION_NAME}"
                },
            )
        },
        leadingContent = { Icon(Icons.Default.SystemUpdate, null) },
        modifier = Modifier.clickable {
            if (v != null) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updates.apkUrl)))
            else if (!checking) scope.launch { checking = true; updates.check(); checking = false; checked = true }
        },
    )
}

/** The update switch, what's installed and what's available, and a warning if Android is blocking notifications. */
@Composable
fun UpdateSettings(on: Boolean, onChange: (Boolean) -> Unit) {
    val updates = AppUpdates.checker
    val available by updates.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    // Re-read on each return to the app, e.g. after allowing notifications in Android's settings.
    var allowed by remember { mutableStateOf(true) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Text("App updates", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Notify me when a new version is released", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(on, onChange)
    }
    if (on && !allowed) {
        Text("Android is blocking Sievr's notifications, so you won't be told.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error)
        TextButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { Text("Allow notifications") }
    }
    val v = available
    Text(
        if (v == null) "Installed: ${BuildConfig.VERSION_NAME}" else "Version ${v.versionName} is ready (you have ${BuildConfig.VERSION_NAME}).",
        style = MaterialTheme.typography.bodySmall, color = muted,
    )
    if (v != null && v.notes.isNotBlank()) Text("New: ${v.notes}", style = MaterialTheme.typography.bodySmall, color = muted)
    Row {
        if (v != null) TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updates.apkUrl)))
        }) { Text("Download update") }
        TextButton(onClick = {
            scope.launch {
                note = "Checking…"
                val found = updates.check()
                note = if (found == null) "No newer version found." else null
            }
        }) { Text("Check now") }
    }
    note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
    Spacer(Modifier.height(16.dp))
}
