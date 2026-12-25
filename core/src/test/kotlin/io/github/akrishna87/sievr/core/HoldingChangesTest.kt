package io.github.akrishna87.sievr.core

import io.github.akrishna87.sievr.core.mf.FundPortfolio
import io.github.akrishna87.sievr.core.mf.HoldingChanges
import kotlin.test.Test
import kotlin.test.assertEquals

class HoldingChangesTest {
    private fun item(name: String, weight: Double, isin: String? = name, asset: String = "Equity") =
        FundPortfolio.Item(name, null, asset, weight, isin)

    @Test fun readsOneSchemeFromTheMonthFile() {
        val rows = HoldingChanges.readMonth(
            sequenceOf(
                "month,fund_house,scheme,scheme_id,holding,isin,industry,asset,weight,cap,hedged",
                """2026-10,A,"A Fund, Plan",a/x,"Bank ""One"", Ltd",INE1,Banks,Equity,5.5,Large,""",
                "2026-10,A,B Fund,a/x-two,Other,INE2,Banks,Equity,9,Large,",
            ),
            "a/x",
        )
        assertEquals("Bank \"One\", Ltd", rows.single().name)
        assertEquals("INE1", rows.single().isin)
        assertEquals(5.5, rows.single().weight)
    }

    @Test fun sortsIntoAddedRemovedUpAndDown() {
        val c = HoldingChanges.compare(
            before = listOf(item("Kept up", 2.0), item("Kept down", 6.0), item("Gone", 1.0), item("Same", 3.0),
                item("TREPS", 4.0, null, "Cash")),
            after = listOf(item("Kept up", 3.5), item("Kept down", 4.0), item("New", 2.5), item("Same", 3.001),
                item("Other cash", 9.0, null, "Cash")),
        )
        assertEquals(listOf("New"), c.added.map { it.name })
        assertEquals(listOf("Gone"), c.removed.map { it.name })
        assertEquals(1.5, c.increased.single().difference, 1e-9)
        assertEquals(-2.0, c.reduced.single().difference, 1e-9)
    }

    @Test fun aRenamedHoldingWithTheSameIsinIsNotNew() {
        val c = HoldingChanges.compare(listOf(item("Old name", 2.0, "INE9")), listOf(item("New name", 2.0, "INE9")))
        assertEquals(0, c.added.size + c.removed.size)
    }
}
