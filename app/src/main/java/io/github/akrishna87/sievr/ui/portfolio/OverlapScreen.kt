package io.github.akrishna87.sievr.ui.portfolio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akrishna87.sievr.SievrApp
import io.github.akrishna87.sievr.core.mf.Exposure
import io.github.akrishna87.sievr.data.FAMILY
import io.github.akrishna87.sievr.data.FundInfo
import io.github.akrishna87.sievr.data.UserStore
import io.github.akrishna87.sievr.ui.LocalNav
import io.github.akrishna87.sievr.ui.components.Fmt
import io.github.akrishna87.sievr.ui.components.SectionHeader
import kotlinx.coroutines.CancellationException

/** Where the money really is: overlap between your funds, and each company counted through shares and funds together. */
@Composable
fun OverlapScreen() {
    val nav = LocalNav.current
    val app = SievrApp.instance
    val user by app.user.data.collectAsStateWithLifecycle()
    val mf by app.mf.state.collectAsStateWithLifecycle()
    val marketState by app.market.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.mf.start() }

    // The same people the Portfolio screen is showing.
    val groups = UserStore.groupsOf(user)
    val group = groups.firstOrNull { it.id == user.portfolioGroup } ?: groups.first()
    val members = user.members.filter { UserStore.groupOf(it, groups) == group.id }
    val person = members.firstOrNull { it.id == user.portfolioView } ?: members.singleOrNull()
    val ids = person?.let { setOf(it.id) } ?: members.map { it.id }.toSet()
    val who = person?.name?.takeIf { user.portfolioView != FAMILY || members.size == 1 } ?: "${group.name} total"

    val fundUnits = remember(user.mfHoldings, ids) {
        user.mfHoldings.filter { it.owner in ids }.groupBy { it.code }.mapValues { (_, list) -> list.sumOf { it.units } }
    }
    var funds by remember { mutableStateOf<List<Exposure.Fund>?>(null) }
    var missing by remember { mutableStateOf<List<String>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var all by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(fundUnits, mf.byCode, attempt) {
        if (fundUnits.isNotEmpty() && mf.byCode.isEmpty()) return@LaunchedEffect
        failed = false
        val found = mutableListOf<Exposure.Fund>()
        val without = mutableListOf<String>()
        try {
            for ((code, units) in fundUnits) {
                val scheme = mf.byCode[code] ?: continue
                val p = FundInfo.portfolio(code)
                if (p == null || p.lookThrough) without += scheme.name
                else found += Exposure.Fund(scheme.name, units * scheme.nav, p)
            }
            funds = found
            missing = without
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    val market = app.market.market.takeIf { marketState is io.github.akrishna87.sievr.data.MarketState.Ready }
    val direct = remember(user.holdings, ids, market) {
        user.holdings.filter { it.owner in ids }.mapNotNull { h ->
            val s = market?.get(h.symbol) ?: return@mapNotNull null
            if (!s.isCompany) return@mapNotNull null
            val price = s["price"] ?: return@mapNotNull null
            Exposure.Direct(s.data.isin ?: return@mapNotNull null, s.name, price * h.quantity)
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Overlap & exposure") }, navigationIcon = {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        })
    }) { padding ->
        val ty = MaterialTheme.typography
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val side = Modifier.padding(horizontal = 16.dp)
        val list = funds
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Text(who, side.padding(top = 8.dp), style = ty.labelLarge, color = muted) }
            if (failed) item {
                Column(side.padding(vertical = 16.dp)) {
                    Text("Couldn't load your funds' holdings. Check your connection.", style = ty.bodyMedium)
                    TextButton(onClick = { attempt++ }) { Text("Try again") }
                }
            } else if (list == null) item {
                Column(side.padding(vertical = 24.dp)) {
                    CircularProgressIndicator()
                    Text("Reading your funds' holdings…", Modifier.padding(top = 8.dp), style = ty.bodySmall, color = muted)
                }
            } else {
                val pairs = Exposure.overlaps(list)
                item {
                    SectionHeader("Fund overlap")
                    Text(if (pairs.isEmpty()) "Needs at least two funds that hold shares."
                        else "How much of two funds is the same shares. High overlap means the second fund adds little variety.",
                        side, style = ty.bodySmall, color = muted)
                }
                items(pairs) { p ->
                    Row(side.fillMaxWidth().padding(vertical = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.first, style = ty.bodyMedium)
                            Text("and ${p.second}", style = ty.bodyMedium)
                            Text("${p.common} companies in both", style = ty.bodySmall, color = muted)
                        }
                        Text(Fmt.percent(p.percent, decimals = 0), Modifier.padding(start = 12.dp), style = ty.titleMedium)
                    }
                    HorizontalDivider()
                }
                val companies = Exposure.companies(direct, list)
                val total = direct.sumOf { it.value } + list.sumOf { it.value }
                if (companies.isNotEmpty() && total > 0) {
                    item {
                        SectionHeader("Your biggest companies")
                        Text("Your own shares plus your part of what each fund holds.", side, style = ty.bodySmall, color = muted)
                    }
                    items(if (all) companies.take(50) else companies.take(15)) { c ->
                        Row(side.fillMaxWidth().padding(vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = ty.bodyMedium)
                                Text(listOfNotNull(
                                    c.direct.takeIf { it > 0 }?.let { "direct ${Fmt.price(it)}" },
                                    c.viaFunds.takeIf { it > 0 }?.let { "via ${c.funds} fund${if (c.funds == 1) "" else "s"} ${Fmt.price(it)}" },
                                ).joinToString(" · "), style = ty.bodySmall, color = muted)
                            }
                            Column(Modifier.padding(start = 12.dp), horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                Text(Fmt.price(c.total), style = ty.bodyMedium)
                                Text(Fmt.percent(c.total / total * 100, decimals = 1), style = ty.bodySmall, color = muted)
                            }
                        }
                        HorizontalDivider()
                    }
                    if (companies.size > 15) item {
                        TextButton(onClick = { all = !all }, side) { Text(if (all) "Show top 15" else "Show top 50") }
                    }
                }
                item {
                    Column(side.padding(top = 12.dp)) {
                        if (missing.isNotEmpty()) Text("Not counted, no share list: ${missing.joinToString(", ")}", style = ty.bodySmall, color = muted)
                        Text("Percentages are of the shares and funds counted here. ETFs you hold aren't opened up. " +
                            "Fund holdings are from the latest monthly disclosure (Capital Friends, CC BY 4.0).", style = ty.labelSmall, color = muted)
                    }
                }
            }
        }
    }
}
