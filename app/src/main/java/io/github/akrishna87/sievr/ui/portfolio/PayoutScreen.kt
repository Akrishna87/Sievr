package io.github.akrishna87.sievr.ui.portfolio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.portfolio.Payouts
import io.github.akrishna87.sievr.data.UserStore
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.SectionHeader
import io.github.akrishna87.sievr.ui.components.WithMarket
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dividends and trust distributions: what's likely in the next year and what was declared in the last. */
@Composable
fun PayoutScreen() {
    val nav = LocalNav.current
    val user by SievrApp.instance.user.data.collectAsStateWithLifecycle()
    val groups = UserStore.groupsOf(user)
    val group = groups.firstOrNull { it.id == user.portfolioGroup } ?: groups.first()
    val members = user.members.filter { UserStore.groupOf(it, groups) == group.id }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val person = members.firstOrNull { it.id == personId }
    val ids = person?.let { setOf(it.id) } ?: members.map { it.id }.toSet()

    Scaffold(topBar = {
        TopAppBar(title = { Text("Payout calendar") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        Column(Modifier.padding(padding)) {
            WithMarket { market ->
                val ty = MaterialTheme.typography
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val side = Modifier.padding(horizontal = 16.dp)
                val today = LocalDate.now()
                val held = user.holdings.filter { it.owner in ids }.groupBy { it.symbol }.mapNotNull { (symbol, lots) ->
                    val s = market[symbol] ?: return@mapNotNull null
                    Payouts.Held(symbol, s.name, lots.sumOf { it.quantity }, s.data.div)
                }
                val coming = Payouts.upcoming(held, today)
                val past = Payouts.lastYear(held, today)
                // Older data files carry no payout history at all.
                val noHistory = market.stocks.none { it.data.div.isNotEmpty() }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (members.size > 1) item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            item { FilterChip(person == null, { personId = null }, { Text("Everyone") }, Modifier.padding(4.dp)) }
                            items(members, key = { it.id }) { m ->
                                FilterChip(person?.id == m.id, { personId = m.id }, { Text(m.name) }, Modifier.padding(4.dp))
                            }
                        }
                    }
                    if (noHistory) {
                        item { Text("Payout history arrives with the next market data update.", side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    if (coming.isEmpty()) {
                        item { Text("Nothing you hold declared a dividend or distribution in the last 12 months.",
                            side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    item {
                        Column(side.padding(top = 8.dp)) {
                            Text("Expected in the next 12 months", style = ty.labelLarge, color = muted)
                            Text(Fmt.price(coming.sumOf { it.amount }), style = ty.headlineMedium)
                            Text("About ${Fmt.price(coming.sumOf { it.amount } / 12)} a month on average", style = ty.bodySmall, color = muted)
                        }
                    }
                    coming.groupBy { it.date.withDayOfMonth(1) }.forEach { (month, items) ->
                        item(key = "m$month") {
                            SectionHeader("${month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))} · ${Fmt.price(items.sumOf { it.amount })}")
                        }
                        items(items) { p -> PayoutRow(p, "around ${p.date.format(DateTimeFormatter.ofPattern("d MMM", Locale.US))}") }
                    }
                    item { SectionHeader("Last 12 months · ${Fmt.price(past.sumOf { it.amount })}") }
                    items(past) { p -> PayoutRow(p, Fmt.isoDate(p.date.toString())) }
                    item {
                        Text("Expected amounts repeat last year's payouts on the quantity you hold now; companies can change or skip " +
                            "them. Dates are ex-dates: the money usually reaches your bank days or weeks later, before tax. " +
                            "\"Last 12 months\" also uses today's quantity, so it isn't a record of what you received. Mutual funds aren't included.",
                            side.padding(top = 12.dp), style = ty.labelSmall, color = muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun PayoutRow(p: Payouts.Item, whenText: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyMedium)
            Text("$whenText · ${Fmt.price(p.perUnit)} each", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(Fmt.price(p.amount), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
}
