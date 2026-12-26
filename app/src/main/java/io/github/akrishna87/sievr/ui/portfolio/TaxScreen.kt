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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.portfolio.CapitalGains
import io.github.akrishna87.sievr.core.portfolio.Growth
import io.github.akrishna87.sievr.data.UserData
import io.github.akrishna87.sievr.data.UserStore
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.SectionHeader
import io.github.akrishna87.sievr.ui.components.WithMarket
import io.github.akrishna87.sievr.ui.components.changeColor
import io.github.akrishna87.sievr.ui.components.signedMoney
import java.time.LocalDate

/** One person's holdings as dated lots. SIP instalments from the last year are split out as their own, newer lots. */
private fun lots(user: UserData, owner: String, market: Market, schemes: Map<Int, MfScheme>, today: LocalDate): List<CapitalGains.Lot> {
    val shares = user.holdings.filter { it.owner == owner }.mapNotNull { h ->
        val s = market[h.symbol] ?: return@mapNotNull null
        val price = s["price"] ?: return@mapNotNull null
        // Gold, silver, debt, liquid and overseas ETFs aren't taxed like shares.
        val equity = !(s.isEtf && s.industry in setOf("Gold", "Silver", "Liquid", "Debt", "International"))
        CapitalGains.Lot(h.symbol, h.averageCost * h.quantity, price * h.quantity, Growth.parse(h.since), equity)
    }
    val yearAgo = today.minusMonths(12)
    val funds = user.mfHoldings.filter { it.owner == owner }.flatMap { h ->
        val s = schemes[h.code] ?: return@flatMap emptyList()
        val equity = CapitalGains.equityFund(s.assetClass, s.category, s.name)
        val recent = user.sipEntries.filter { it.owner == owner && it.code == h.code && (Growth.parse(it.date)?.isBefore(yearAgo) == false) }
        val recentUnits = recent.sumOf { it.units }.coerceAtMost(h.units)
        val recentCost = recent.sumOf { it.amount }.coerceAtMost(h.invested)
        listOfNotNull(
            if (h.units - recentUnits > 0.0005)
                CapitalGains.Lot(s.name, h.invested - recentCost, (h.units - recentUnits) * s.nav, Growth.parse(h.since), equity) else null,
            if (recentUnits > 0)
                CapitalGains.Lot("${s.name} (SIPs this year)", recentCost, recentUnits * s.nav,
                    recent.minOf { Growth.parse(it.date) ?: today }, equity) else null,
        )
    }
    return shares + funds
}

@Composable
fun TaxScreen() {
    val nav = LocalNav.current
    val app = SievrApp.instance
    val user by app.user.data.collectAsStateWithLifecycle()
    val mf by app.mf.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.mf.start() }
    val groups = UserStore.groupsOf(user)
    val group = groups.firstOrNull { it.id == user.portfolioGroup } ?: groups.first()
    val members = user.members.filter { UserStore.groupOf(it, groups) == group.id }
    var personId by rememberSaveable { mutableStateOf(user.portfolioView) }
    // Tax is per person, so there's no combined view.
    val person = members.firstOrNull { it.id == personId } ?: members.firstOrNull()
    val today = LocalDate.now()

    Scaffold(topBar = {
        TopAppBar(title = { Text("Capital gains") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        Column(Modifier.padding(padding)) {
            WithMarket { market ->
                val ty = MaterialTheme.typography
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val side = Modifier.padding(horizontal = 16.dp)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (members.size > 1) item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(members, key = { it.id }) { m ->
                                FilterChip(person?.id == m.id, { personId = m.id }, { Text(m.name) }, Modifier.padding(4.dp))
                            }
                        }
                    }
                    if (person == null) return@LazyColumn
                    if (mf.byCode.isEmpty() && user.mfHoldings.any { it.owner == person.id }) {
                        item { Text(mf.error ?: "Loading the latest NAVs…", side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    val lots = lots(user, person.id, market, mf.byCode, today)
                    if (lots.isEmpty()) {
                        item { Text("No holdings to estimate.", side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    val e = CapitalGains.estimate(lots, today)
                    item {
                        Column(side.padding(top = 8.dp)) {
                            Text("Estimated tax if ${person.name} sold everything today", style = ty.labelLarge, color = muted)
                            Text(Fmt.price(e.tax), style = ty.headlineMedium)
                            Line("Short-term gain (12 months or less)", e.shortGain)
                            Line("Long-term gain (over 12 months)", e.longGain)
                            Text("Long-term taxed after the ${Fmt.price(CapitalGains.EXEMPTION)} yearly exemption: ${Fmt.price(e.taxableLong)}",
                                style = ty.bodySmall, color = muted)
                            if (e.undatedGain != 0.0) Line("Gain with no purchase date (not counted)", e.undatedGain)
                            if (e.otherGain != 0.0) Line("Gold, debt, overseas and mixed (not counted)", e.otherGain)
                        }
                    }
                    item { SectionHeader("Holdings") }
                    items(lots.sortedByDescending { it.gain }) { lot ->
                        Row(side.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(lot.name, style = ty.bodyMedium)
                                val term = when (lot.term(today)) {
                                    CapitalGains.Term.LONG -> "Long-term"
                                    CapitalGains.Term.SHORT -> "Short-term until ${Fmt.isoDate(lot.since!!.plusMonths(12).plusDays(1).toString())}"
                                    CapitalGains.Term.UNKNOWN -> "Add the purchase date (Portfolio → Edit)"
                                }
                                Text(if (lot.equity) term else "Taxed under other rules", style = ty.bodySmall, color = muted)
                            }
                            Text(signedMoney(lot.gain), Modifier.padding(start = 12.dp), style = ty.bodyMedium, color = changeColor(lot.gain))
                        }
                        HorizontalDivider()
                    }
                    item {
                        Text("An estimate, not tax advice. It uses FY 2026-27 rates for listed shares and equity funds plus 4% cess, " +
                            "with one purchase date and average price per holding (only Sievr's own SIP instalments are split out). " +
                            "It ignores surcharge, exit loads, losses from earlier years, exemption already used this year and " +
                            "pre-2018 grandfathering. Check with a tax adviser before selling.",
                            side.padding(top = 12.dp), style = ty.labelSmall, color = muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, gain: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(signedMoney(gain), style = MaterialTheme.typography.bodyMedium, color = changeColor(gain))
    }
}
