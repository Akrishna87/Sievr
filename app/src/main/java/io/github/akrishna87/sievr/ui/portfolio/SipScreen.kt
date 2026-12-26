package io.github.akrishna87.sievr.ui.portfolio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.mf.Sip
import io.github.akrishna87.sievr.core.mf.Sips
import io.github.akrishna87.sievr.data.UserStore
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.SectionHeader
import java.time.LocalDate
import java.util.UUID

/** Monthly investments for everyone in the folder the Portfolio screen is showing. */
@Composable
fun SipScreen() {
    val nav = LocalNav.current
    val app = SievrApp.instance
    val user by app.user.data.collectAsStateWithLifecycle()
    val mf by app.mf.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.mf.start() }
    val groups = UserStore.groupsOf(user)
    val group = groups.firstOrNull { it.id == user.portfolioGroup } ?: groups.first()
    val members = user.members.filter { UserStore.groupOf(it, groups) == group.id }
    val ids = members.map { it.id }.toSet()
    fun nameOf(owner: String) = members.firstOrNull { it.id == owner }?.name?.takeIf { members.size > 1 }
    val sips = user.sips.filter { it.owner in ids }.sortedBy { it.next }
    val entries = user.sipEntries.filter { it.owner in ids }.take(12)

    var picking by remember { mutableStateOf<String?>(null) }          // whose SIP is being added
    var askWho by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Pair<MfScheme, String>?>(null) }
    var removing by remember { mutableStateOf<Sip?>(null) }
    var undoing by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("SIPs") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        val ty = MaterialTheme.typography
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val side = Modifier.padding(horizontal = 16.dp)
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(side.padding(top = 8.dp)) {
                    Text("Enter a SIP once. After each date, Sievr adds the units at that day's NAV. Counting starts from the next date, " +
                        "because the units you've already entered include past instalments.", style = ty.bodySmall, color = muted)
                    Button(onClick = {
                        if (members.size > 1) askWho = true else picking = members.firstOrNull()?.id
                    }, Modifier.padding(top = 8.dp)) { Text("Add a SIP") }
                    if (sips.isNotEmpty()) Text("${Fmt.price(sips.sumOf { it.amount })} a month in ${group.name}",
                        Modifier.padding(top = 8.dp), style = ty.titleSmall)
                }
            }
            items(sips, key = { it.id }) { s ->
                Row(side.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = ty.bodyMedium)
                        Text(listOfNotNull(nameOf(s.owner), "${Fmt.price(s.amount)} on day ${s.day}", "next ${Fmt.isoDate(s.next)}").joinToString(" · "),
                            style = ty.bodySmall, color = muted)
                    }
                    TextButton(onClick = { removing = s }) { Text("Stop") }
                }
                HorizontalDivider()
            }
            if (entries.isNotEmpty()) item { SectionHeader("Added instalments") }
            items(entries, key = { "e" + it.id }) { e ->
                Row(side.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = ty.bodyMedium)
                        Text(listOfNotNull(nameOf(e.owner), Fmt.isoDate(e.date), "${Fmt.price(e.amount)} → ${Fmt.units(e.units)} units at ${Fmt.nav(e.nav)}")
                            .joinToString(" · "), style = ty.bodySmall, color = muted)
                    }
                    TextButton(onClick = { undoing = e.id }) { Text("Undo") }
                }
                HorizontalDivider()
            }
        }
    }

    if (askWho) OwnerPickerDialog(members, onDismiss = { askWho = false }) { askWho = false; picking = it }
    picking?.let { owner ->
        val schemes = mf.data?.schemes
        if (schemes == null) AlertDialog(onDismissRequest = { picking = null }, title = { Text("SIP") },
            text = { Text(mf.error ?: "Downloading the latest NAVs…") },
            confirmButton = { TextButton(onClick = { picking = null }) { Text("Close") } })
        else SchemeSearch(schemes, onDismiss = { picking = null }, title = "Which fund?", onPick = { s -> picking = null; chosen = s to owner })
    }
    chosen?.let { (scheme, owner) ->
        var amount by remember(scheme.code) { mutableStateOf("") }
        var day by remember(scheme.code) { mutableStateOf("") }
        val a = amount.replace(",", "").toDoubleOrNull()
        val d = day.trim().toIntOrNull()?.takeIf { it in 1..31 }
        val next = d?.let { Sips.nextDate(it, LocalDate.now()) }
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(scheme.name, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount a month (₹)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(day, { day = it }, label = { Text("Day of the month (1–31)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    next?.let { Text("First one counted: ${Fmt.isoDate(it.toString())}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = a != null && a > 0 && next != null, onClick = {
                    app.user.addSip(Sip(UUID.randomUUID().toString(), scheme.code, scheme.name, owner, a!!, d!!, next!!.toString()))
                    chosen = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
    }
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null }, title = { Text("Stop this SIP?") },
            text = { Text("Sievr stops adding it. The units you hold stay as they are.") },
            confirmButton = { TextButton(onClick = { app.user.removeSip(s.id); removing = null }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
    undoing?.let { id ->
        AlertDialog(
            onDismissRequest = { undoing = null }, title = { Text("Undo this instalment?") },
            text = { Text("Its units and amount are taken out of the holding. Use this if the payment failed.") },
            confirmButton = { TextButton(onClick = { app.user.undoSipInstalment(id); undoing = null }) { Text("Undo") } },
            dismissButton = { TextButton(onClick = { undoing = null }) { Text("Keep") } },
        )
    }
}
