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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.portfolio.NetWorth
import io.github.akrishna87.sievr.core.portfolio.PortfolioRisk
import io.github.akrishna87.sievr.core.mf.NavHistory
import io.github.akrishna87.sievr.data.FundInfo
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.clickable
import io.github.akrishna87.sievr.core.portfolio.WorthHistory
import io.github.akrishna87.sievr.ui.components.LineChart
import io.github.akrishna87.sievr.ui.components.Series
import io.github.akrishna87.sievr.data.UserStore
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.BarList
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.ReturnsCard
import io.github.akrishna87.sievr.ui.components.SectionHeader
import io.github.akrishna87.sievr.ui.components.WithMarket
import io.github.akrishna87.sievr.ui.components.changeColor
import io.github.akrishna87.sievr.ui.components.signedMoney

/** One total for a folder, or one person in it: shares, ETFs, trusts and funds together. Folders are never mixed. */
@Composable
fun NetWorthScreen() {
    val nav = LocalNav.current
    val app = SievrApp.instance
    val user by app.user.data.collectAsStateWithLifecycle()
    val mf by app.mf.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.mf.start() }

    val groups = UserStore.groupsOf(user)
    var groupId by rememberSaveable { mutableStateOf(user.portfolioGroup) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val group = groups.firstOrNull { it.id == groupId } ?: groups.first()
    val members = user.members.filter { UserStore.groupOf(it, groups) == group.id }
    val person = members.firstOrNull { it.id == personId }
    val ids = person?.let { setOf(it.id) } ?: members.map { it.id }.toSet()
    val holdings = user.holdings.filter { it.owner in ids }
    val funds = user.mfHoldings.filter { it.owner in ids }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Net worth") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        Column(Modifier.padding(padding)) {
            WithMarket { market ->
                val ty = MaterialTheme.typography
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val side = Modifier.padding(horizontal = 16.dp)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (groups.size > 1) item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(groups, key = { it.id }) { g ->
                                FilterChip(g.id == group.id, { groupId = g.id; personId = null }, { Text(g.name) }, Modifier.padding(4.dp))
                            }
                        }
                    }
                    if (members.size > 1) item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            item { FilterChip(person == null, { personId = null }, { Text("Everyone") }, Modifier.padding(4.dp)) }
                            items(members, key = { it.id }) { m ->
                                FilterChip(person?.id == m.id, { personId = m.id }, { Text(m.name) }, Modifier.padding(4.dp))
                            }
                        }
                    }
                    // Without fund NAVs the funds would count at cost, so wait rather than show a wrong total.
                    if (funds.isNotEmpty() && mf.byCode.isEmpty()) {
                        item { Text(mf.error ?: "Loading the latest NAVs…", side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    val parts = NetWorth.parts(holdings, funds, market, mf.byCode)
                    if (parts.isEmpty()) {
                        item { Text("Nothing here yet. Add holdings under Portfolio.", side.padding(vertical = 24.dp), style = ty.bodyMedium, color = muted) }
                        return@LazyColumn
                    }
                    val total = NetWorth.total(parts)
                    item {
                        ReturnsCard(
                            value = total.value, invested = total.invested, gain = total.gain, gainPercent = total.gainPercent,
                            dayChange = total.dayChange, dayPercent = total.dayPercent,
                            label = (person?.name ?: if (members.size > 1) "${group.name} total" else group.name) + " · net worth",
                        )
                    }
                    item { WorthChart(WorthHistory.series(user.worthHistory, ids), side) }
                    item {
                        Row(side.fillMaxWidth()) {
                            androidx.compose.material3.OutlinedButton(onClick = { nav.go(io.github.akrishna87.sievr.ui.Routes.PAYOUTS) },
                                Modifier.weight(1f).padding(end = 4.dp)) { Text("Payouts") }
                            androidx.compose.material3.OutlinedButton(onClick = { nav.go(io.github.akrishna87.sievr.ui.Routes.TAX) },
                                Modifier.weight(1f).padding(start = 4.dp)) { Text("Capital gains") }
                        }
                    }
                    item {
                        SectionHeader("Where it is")
                        Column(side) { BarList(parts.map { it.label to it.value / total.value * 100 }, { Fmt.percent(it, decimals = 1) }) }
                    }
                    items(parts, key = { it.label }) { p -> PartRow(p.label, p.value, p.gain, p.gainPercent, p.dayChange) }
                    item { RiskSection(holdings, funds, market, mf.byCode, side) }
                    if (person == null && members.size > 1) {
                        item { SectionHeader("By person") }
                        items(members, key = { "p" + it.id }) { m ->
                            val own = NetWorth.total(NetWorth.parts(user.holdings.filter { it.owner == m.id },
                                user.mfHoldings.filter { it.owner == m.id }, market, mf.byCode))
                            PartRow(m.name, own.value, own.gain, own.gainPercent, own.dayChange)
                        }
                    }
                    item {
                        Text("Share prices are from the last market close and fund values from the latest NAV, which can be a day apart.",
                            side.padding(top = 12.dp), style = ty.labelSmall, color = muted)
                    }
                }
            }
        }
    }
}

/** Sharpe ratio of the whole mix, beside Nifty 50's over the same three years. */
@Composable
private fun RiskSection(
    holdings: List<io.github.akrishna87.sievr.core.portfolio.Holding>,
    funds: List<io.github.akrishna87.sievr.core.mf.MfHolding>,
    market: io.github.akrishna87.sievr.core.model.Market,
    schemes: Map<Int, io.github.akrishna87.sievr.core.mf.MfScheme>,
    side: Modifier,
) {
    val ty = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var result by remember { mutableStateOf<PortfolioRisk.Result?>(null) }
    var nifty by remember { mutableStateOf<NavHistory.Risk?>(null) }
    var note by remember { mutableStateOf("Working it out…") }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(holdings, funds, market, attempt) {
        note = "Working it out…"
        result = null
        try {
            val end = java.time.LocalDate.parse(market.snapshot.asOf)
            val weeks = market.snapshot.weeklyDates.map { java.time.LocalDate.ofEpochDay(it.toLong()) }
            val shares = holdings.groupBy { it.symbol }.map { (symbol, lots) ->
                val s = market[symbol]
                val price = s?.get("price") ?: (lots.first().averageCost)
                PortfolioRisk.Holding(symbol, price * lots.sumOf { it.quantity },
                    s?.let { PortfolioRisk.monthEnds(weeks, it.data.w, end) })
            }
            val mutual = funds.groupBy { it.code }.map { (code, lots) ->
                val s = schemes[code]
                val h = FundInfo.history(code)
                PortfolioRisk.Holding(s?.name ?: lots.first().name, s?.let { it.nav * lots.sumOf { l -> l.units } } ?: lots.sumOf { it.invested },
                    PortfolioRisk.monthEnds(h.dates, h.navs, end))
            }
            result = PortfolioRisk.of(shares + mutual)
            nifty = market.snapshot.indices.firstOrNull { it.name == "NIFTY 50" }
                ?.let { PortfolioRisk.monthEnds(weeks, it.w, end) }
                ?.let { p -> NavHistory.riskOf(p.zipWithNext { a, b -> b / a - 1 }) }
            if (result == null) note = "Needs holdings with three years of prices."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            note = "Couldn't load your funds' past NAVs. Tap to retry."
        }
    }
    SectionHeader("Risk and reward (3 years)")
    val r = result
    Column(side) {
        if (r == null) Text(note, Modifier.clickable { attempt++ }, style = ty.bodySmall, color = muted)
        else {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Sharpe ratio", style = ty.labelMedium, color = muted)
                    Text(Fmt.number(r.risk.sharpe, 2), style = ty.headlineSmall)
                    Text("Yearly swing ${Fmt.percent(r.risk.deviation)}", style = ty.bodySmall, color = muted)
                }
                nifty?.let { n ->
                    Column(Modifier.weight(1f)) {
                        Text("Nifty 50", style = ty.labelMedium, color = muted)
                        Text(Fmt.number(n.sharpe, 2), style = ty.headlineSmall)
                        Text("Yearly swing ${Fmt.percent(n.deviation)}", style = ty.bodySmall, color = muted)
                    }
                }
            }
            if (r.leftOut.isNotEmpty()) Text("Based on ${Fmt.percent(r.covered, decimals = 0)} of your value. Too new to count: " +
                r.leftOut.joinToString(", "), Modifier.padding(top = 4.dp), style = ty.bodySmall, color = muted)
            Text("How today's mix would have moved over three years, not your own returns: it ignores when you bought. " +
                "Higher Sharpe means more return above ${Fmt.percent(NavHistory.RISK_FREE)} for the ups and downs. Nifty 50 is " +
                "without dividends, which flatters you a little.", Modifier.padding(top = 4.dp), style = ty.labelSmall, color = muted)
        }
    }
}

private val spans = listOf("1M" to 31L, "6M" to 183L, "1Y" to 366L, "All" to 100_000L)

/** Value and money invested over time, from the figures saved each market day. */
@Composable
private fun WorthChart(all: List<WorthHistory.Point>, side: Modifier) {
    val ty = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var span by rememberSaveable { mutableStateOf(3) }
    SectionHeader("History")
    if (all.size < 2) {
        Text("The chart needs two market days. It's saved from today" + (if (all.isEmpty()) "." else ": come back after the next one."),
            side, style = ty.bodySmall, color = muted)
        return
    }
    val from = runCatching { java.time.LocalDate.parse(all.last().date).minusDays(spans[span].second).toString() }.getOrDefault("")
    val points = all.filter { it.date >= from }.ifEmpty { all.takeLast(1) }
    Column(side) {
        Row { spans.forEachIndexed { i, (label, _) -> FilterChip(span == i, { span = i }, { Text(label) }, Modifier.padding(end = 6.dp)) } }
        LineChart(listOf(
            Series(points.map { it.value }, MaterialTheme.colorScheme.primary),
            Series(points.map { it.invested }, muted, dashed = true),
        ), fill = false)
        Text("Solid: value. Dashed: invested. ${Fmt.isoDate(points.first().date)} to ${Fmt.isoDate(points.last().date)}",
            style = ty.labelSmall, color = muted)
        val change = points.last().value - points.first().value
        val added = points.last().invested - points.first().invested
        if (points.size > 1) Text("Value ${signedMoney(change)}, of which money added ${signedMoney(added)}", style = ty.bodySmall)
    }
}

@Composable
private fun PartRow(name: String, value: Double, gain: Double, gainPercent: Double?, dayChange: Double) {
    val ty = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = ty.bodyLarge)
            Text("Today ${signedMoney(dayChange)}", style = ty.bodySmall, color = changeColor(dayChange))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.price(value), style = ty.bodyLarge)
            Text("${signedMoney(gain)} (${Fmt.percent(gainPercent, true)})", style = ty.bodySmall, color = changeColor(gain))
        }
    }
    HorizontalDivider()
}
