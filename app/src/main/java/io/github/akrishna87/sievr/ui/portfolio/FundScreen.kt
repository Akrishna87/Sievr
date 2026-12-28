package io.github.akrishna87.sievr.ui.portfolio

import io.github.akrishna87.sievr.ui.components.swipeTabs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.mf.FundDetails
import io.github.akrishna87.sievr.core.mf.FundPortfolio
import io.github.akrishna87.sievr.core.mf.HoldingChanges
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import io.github.akrishna87.sievr.ui.components.BarList
import androidx.compose.material3.TextButton
import io.github.akrishna87.sievr.core.mf.NavHistory
import io.github.akrishna87.sievr.data.FundInfo
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.LineChart
import io.github.akrishna87.sievr.ui.components.MetricGrid
import io.github.akrishna87.sievr.ui.components.SectionHeader
import io.github.akrishna87.sievr.ui.components.Series
import io.github.akrishna87.sievr.ui.components.changeColor
import kotlinx.coroutines.CancellationException

private val ranges = listOf("6M" to 6, "1Y" to 12, "3Y" to 36, "5Y" to 60, "All" to 1200)

/** Everything about one mutual fund: NAV chart and returns, size, cost, manager, and similar funds. */
@Composable
fun FundScreen(code: Int) {
    val nav = LocalNav.current
    val app = SievrApp.instance
    val mf by app.mf.state.collectAsStateWithLifecycle()
    val user by app.user.data.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.mf.start() }
    val s = mf.byCode[code]

    var history by remember(code) { mutableStateOf<NavHistory?>(null) }
    var historyNote by remember(code) { mutableStateOf("Loading past NAVs…") }
    var details by remember(code) { mutableStateOf<FundDetails?>(null) }
    var detailsNote by remember(code) { mutableStateOf("Loading fund details…") }
    LaunchedEffect(code) {
        try {
            val h = FundInfo.history(code)
            if (h.navs.isEmpty()) historyNote = "No past NAVs for this fund." else history = h
        } catch (e: CancellationException) { throw e } catch (e: Exception) { historyNote = "Couldn't load past NAVs. Check your connection." }
    }
    LaunchedEffect(s?.code) {
        val scheme = s ?: return@LaunchedEffect
        try {
            details = FundInfo.details(scheme)
            if (details == null) detailsNote = "No extra details are published for this fund."
        } catch (e: CancellationException) { throw e } catch (e: Exception) { detailsNote = "Couldn't load fund details. Check your connection." }
    }
    var months by rememberSaveable { mutableStateOf(12) }
    var portfolio by remember(code) { mutableStateOf<FundPortfolio?>(null) }
    var portfolioNote by remember(code) { mutableStateOf("Loading holdings…") }
    var allHoldings by rememberSaveable(code) { mutableStateOf(false) }
    LaunchedEffect(code) {
        try {
            portfolio = FundInfo.portfolio(code)
            if (portfolio == null) portfolioNote = "No holdings are published for this fund."
        } catch (e: CancellationException) { throw e } catch (e: Exception) { portfolioNote = "Couldn't load holdings. Check your connection." }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Mutual fund") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        val ty = MaterialTheme.typography
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val side = Modifier.padding(horizontal = 16.dp)
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(side) {
                    Text(s?.name ?: "Scheme $code", style = ty.titleMedium)
                    if (s != null) {
                        Text("${s.assetClass} · ${s.subCategory}" + (if (s.amc.isNotBlank()) " · ${s.amc}" else ""), style = ty.bodySmall, color = muted)
                        Text(Fmt.nav(s.nav), style = ty.headlineSmall, modifier = Modifier.padding(top = 8.dp))
                        Row {
                            Text("NAV on ${Fmt.isoDate(s.date)} · ", style = ty.bodySmall, color = muted)
                            Text(Fmt.percent(s.dayChangePercent, true, 2), style = ty.bodySmall, color = changeColor(s.dayChangePercent))
                        }
                    }
                }
            }
            val h = history
            if (h == null) item { Text(historyNote, side.padding(vertical = 16.dp), style = ty.bodySmall, color = muted) }
            else {
                item {
                    val from = h.startIndex(months)
                    val values = h.navs.subList(from, h.navs.size)
                    Row(Modifier.padding(horizontal = 12.dp)) {
                        ranges.forEach { (label, m) -> FilterChip(months == m, { months = m }, { Text(label) }, Modifier.padding(horizontal = 3.dp)) }
                    }
                    LineChart(listOf(Series(values, MaterialTheme.colorScheme.primary)), side, bubble = { i ->
                        val at = from + i
                        val since = (h.navs.last() / h.navs[at] - 1) * 100
                        "${Fmt.isoDate(h.dates[at].toString())}\nNAV ${Fmt.nav(h.navs[at])}" +
                            (if (at < h.navs.lastIndex) "\n${Fmt.percent(since, true, 2)} since then" else "")
                    })
                    Text("Tap or drag across the chart to see the NAV on a date", side, style = ty.labelSmall, color = muted)
                    Text("${Fmt.isoDate(h.dates[from].toString())} to ${Fmt.isoDate(h.dates.last().toString())}", side, style = ty.labelSmall, color = muted)
                }
                item {
                    SectionHeader("Returns")
                    MetricGrid(listOf("1 month" to 1, "6 months" to 6, "1 year" to 12, "3 years" to 36, "5 years" to 60, "10 years" to 120)
                        .map { (label, m) -> label to Fmt.percent(h.returnOver(m), true, 2) })
                    Text("Beyond one year, the figure is per year.", side, style = ty.labelSmall, color = muted)
                }
                item {
                    val risk = remember(h) { h.risk() }
                    SectionHeader("Risk and reward (3 years)")
                    if (risk == null) Text("Needs three years of NAVs.", side, style = ty.bodySmall, color = muted)
                    else {
                        MetricGrid(listOf("Sharpe ratio" to Fmt.number(risk.sharpe, 2), "Yearly swing" to Fmt.percent(risk.deviation)))
                        Text("Sharpe ratio is the return above a risk-free ${Fmt.percent(NavHistory.RISK_FREE)} for each unit of " +
                            "ups and downs; higher is better. Compare it only between similar funds. Calculated by Sievr from monthly " +
                            "NAVs, so fund factsheets can differ a little.", side, style = ty.labelSmall, color = muted)
                    }
                }
            }
            val mine = user.mfHoldings.filter { it.code == code }
            if (mine.isNotEmpty()) item {
                SectionHeader("Your holding")
                val units = mine.sumOf { it.units }
                val invested = mine.sumOf { it.invested }
                MetricGrid(listOf("Units" to Fmt.units(units), "Invested" to Fmt.price(invested),
                    "Current value" to Fmt.price(s?.let { units * it.nav })))
            }
            val p = portfolio
            if (p == null) item {
                SectionHeader("Assets and holdings")
                Text(portfolioNote, side, style = ty.bodySmall, color = muted)
            } else {
                val asOf = monthName(p.month)
                item {
                    SectionHeader("Asset split")
                    Column(side) {
                        BarList(p.assets, { Fmt.percent(it, decimals = 1) })
                        Text("As of $asOf" + if (p.lookThrough) ", looking through to what its funds hold" else "",
                            style = ty.labelSmall, color = muted)
                    }
                }
                if (p.companySizes.isNotEmpty()) item {
                    SectionHeader("By company size")
                    Column(side) { BarList(p.companySizes, { Fmt.percent(it, decimals = 1) }) }
                }
                if (p.sectors.isNotEmpty()) item {
                    SectionHeader("Top sectors")
                    Column(side) { BarList(p.sectors.take(8), { Fmt.percent(it, decimals = 1) }) }
                }
                item { ChangesSection(p, code, side) }
                if (p.holdings.isNotEmpty()) {
                    item { SectionHeader(if (allHoldings) "All ${p.holdings.size} holdings" else "Top holdings") }
                    if (allHoldings && p.holdings.size > 10) item {
                        TextButton(onClick = { allHoldings = false }, side) { Text("Show top 10") }
                    }
                    items(if (allHoldings) p.holdings else p.holdings.take(10)) { h ->
                        Row(side.fillMaxWidth().padding(vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(h.name, style = ty.bodyMedium)
                                (h.industry ?: h.asset)?.let { Text(it, style = ty.bodySmall, color = muted) }
                            }
                            Text(Fmt.percent(h.weight, decimals = 2), Modifier.padding(start = 12.dp), style = ty.bodyMedium)
                        }
                        HorizontalDivider()
                    }
                    if (p.holdings.size > 10) item {
                        TextButton(onClick = { allHoldings = !allHoldings }, side) {
                            Text(if (allHoldings) "Show top 10" else "Show all ${p.holdings.size}")
                        }
                    }
                }
                item {
                    val open = LocalUriHandler.current
                    TextButton(onClick = { runCatching { open.openUri("https://capitalfriends.in") } }, side) {
                        Text("Data: Capital Friends (CC BY 4.0)")
                    }
                }
            }
            val d = details
            if (d == null) item { Text(detailsNote, side.padding(vertical = 16.dp), style = ty.bodySmall, color = muted) }
            else {
                item {
                    SectionHeader("About this fund")
                    MetricGrid(listOf(
                        "Fund size (AUM)" to (d.aumCrore?.let { "₹${Fmt.indian(it, 0)} Cr" } ?: "—"),
                        "Expense ratio" to (d.expenseRatio?.let { Fmt.percent(it, decimals = 2) } ?: "—"),
                        "Rating" to (d.rating?.let { "$it of 5" } ?: "—"),
                        "Risk" to (d.risk ?: "—"),
                        "Volatility" to Fmt.percent(d.volatility),
                        "Turnover a year" to Fmt.percent(d.turnover, decimals = 0),
                        "Minimum SIP" to Fmt.price(d.minSip),
                        "Minimum lump sum" to Fmt.price(d.minLumpSum),
                        "Lock-in" to (d.lockInYears?.let { "${Fmt.number(it, 0)} years" } ?: "None"),
                    ))
                    Column(side.padding(top = 8.dp)) {
                        d.startDate?.let { Text("Started ${Fmt.isoDate(it)}", style = ty.bodySmall) }
                        d.manager?.let { Text("Managed by $it", style = ty.bodySmall) }
                        d.objective?.let { Text(it, style = ty.bodySmall, color = muted, modifier = Modifier.padding(top = 8.dp)) }
                    }
                }
                d.documentsUrl?.let { url ->
                    item {
                        val open = LocalUriHandler.current
                        OutlinedButton(onClick = { runCatching { open.openUri(url) } }, side) { Text("Open fund documents") }
                    }
                }
                if (d.peers.isNotEmpty()) {
                    item { SectionHeader("Similar funds") }
                    items(d.peers.take(6)) { p ->
                        Column(side.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(p.name, style = ty.bodyMedium)
                            Text("1Y ${Fmt.percent(p.year1, true)} · 3Y ${Fmt.percent(p.year3, true)} a year" +
                                (p.expenseRatio?.let { " · expense ${Fmt.percent(it, decimals = 2)}" } ?: ""), style = ty.bodySmall, color = muted)
                        }
                        HorizontalDivider()
                    }
                }
            }
            item {
                val list = user.watchlists.first()
                val watched = code in list.funds
                OutlinedButton(onClick = { app.user.toggleWatchFund(code, list.id) }, Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(if (watched) "Remove from ${list.name}" else "Add to ${list.name}")
                }
                Text("NAV history: api.mfapi.in (AMFI figures). Fund details: Kuvera, via mf.captnemo.in; they can be out of date.",
                    side, style = ty.labelSmall, color = muted)
            }
        }
    }
}

/** What the fund bought and sold since the month before, loaded when asked for. */
@Composable
private fun ChangesSection(p: FundPortfolio, code: Int, side: Modifier) {
    val ty = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val before = runCatching { java.time.YearMonth.parse(p.month).minusMonths(1).toString() }.getOrNull() ?: return
    var asked by rememberSaveable(code) { mutableStateOf(false) }
    var changes by remember(code) { mutableStateOf<HoldingChanges?>(null) }
    var note by remember(code) { mutableStateOf("Comparing…") }
    var kind by rememberSaveable(code) { mutableStateOf(0) }
    var all by rememberSaveable(code) { mutableStateOf(false) }
    var attempt by remember(code) { mutableStateOf(0) }
    LaunchedEffect(code, asked, attempt) {
        if (!asked) return@LaunchedEffect
        note = "Comparing…"
        try {
            changes = FundInfo.changes(p)
            if (changes == null) note = "${monthName(before)}'s holdings aren't published for this fund."
        } catch (e: CancellationException) { throw e } catch (e: Exception) { note = "Couldn't load last month's holdings. Tap to retry." }
    }
    SectionHeader("Changes since ${monthName(before)}")
    Column(side.fillMaxWidth().swipeTabs(if (asked) kind else 0, if (asked) 4 else 1) { kind = it; all = false }) {
        val c = changes
        OutlinedButton(onClick = { asked = !asked; all = false }) {
            Text(if (asked) "Hide changes" else "Show what was bought and sold")
        }
        if (!asked) Unit
        else if (c == null) Text(note, Modifier.clickable { attempt++ }.padding(vertical = 8.dp), style = ty.bodySmall, color = muted)
        else {
            val groups = listOf("Added" to c.added, "Removed" to c.removed, "Increased" to c.increased, "Reduced" to c.reduced)
            LazyRow {
                items(groups.size) { i ->
                    FilterChip(kind == i, { kind = i; all = false }, { Text("${groups[i].first} (${groups[i].second.size})") },
                        Modifier.padding(end = 6.dp))
                }
            }
            val list = groups[kind].second
            if (all && list.size > 10) TextButton(onClick = { all = false }) { Text("Show top 10") }
            if (list.isEmpty()) Text("None.", Modifier.padding(vertical = 8.dp), style = ty.bodySmall, color = muted)
            (if (all) list else list.take(10)).forEach { h ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = ty.bodyMedium)
                        Text("${Fmt.percent(h.before, decimals = 2)} → ${Fmt.percent(h.after, decimals = 2)}", style = ty.bodySmall, color = muted)
                    }
                    Text(Fmt.percent(h.difference, true, 2), Modifier.padding(start = 12.dp), style = ty.bodyMedium, color = changeColor(h.difference))
                }
                HorizontalDivider()
            }
            if (list.size > 10) TextButton(onClick = { all = !all }) { Text(if (all) "Show top 10" else "Show all ${list.size}") }
            Text("These are shares of the fund's money. They also move when a price moves, so a small increase or " +
                "reduction doesn't always mean the fund bought or sold.", style = ty.labelSmall, color = muted)
        }
    }
}

/** "2026-11" → "November 2026". */
private fun monthName(month: String): String = runCatching {
    java.time.YearMonth.parse(month).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.US))
}.getOrDefault(month)
