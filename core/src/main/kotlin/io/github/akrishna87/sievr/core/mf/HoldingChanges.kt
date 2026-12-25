package io.github.akrishna87.sievr.core.mf

import kotlin.math.abs

/** What changed in a scheme's holdings from one month to the next. Weights are % of the fund. */
data class HoldingChanges(
    val added: List<Change>,
    val removed: List<Change>,
    val increased: List<Change>,
    val reduced: List<Change>,
) {
    data class Change(val name: String, val before: Double, val after: Double) {
        val difference: Double get() = after - before
    }

    companion object {
        /** One scheme's rows from a month's all-schemes holdings CSV. */
        fun readMonth(lines: Sequence<String>, schemeId: String): List<FundPortfolio.Item> {
            val iterator = lines.iterator()
            if (!iterator.hasNext()) return emptyList()
            val header = fields(iterator.next())
            fun col(name: String) = header.indexOf(name)
            val id = col("scheme_id"); val name = col("holding"); val isin = col("isin"); val asset = col("asset"); val weight = col("weight")
            if (id < 0 || name < 0 || weight < 0) return emptyList()
            val out = mutableListOf<FundPortfolio.Item>()
            for (line in iterator) {
                if (schemeId !in line) continue   // cheap test before splitting the line
                val f = fields(line)
                if (f.getOrNull(id) != schemeId) continue
                val w = f.getOrNull(weight)?.toDoubleOrNull() ?: continue
                out += FundPortfolio.Item(f.getOrNull(name) ?: continue, null, f.getOrNull(asset), w, f.getOrNull(isin)?.takeIf { it.isNotBlank() })
            }
            return out
        }

        fun compare(before: List<FundPortfolio.Item>, after: List<FundPortfolio.Item>): HoldingChanges {
            // Cash and receivables swing daily and say nothing about what was bought or sold.
            fun totals(items: List<FundPortfolio.Item>) = items.filter { it.asset != "Cash" }.groupBy { it.isin ?: it.name.lowercase() }
                .mapValues { (_, rows) -> rows.first().name to rows.sumOf { it.weight } }
            val old = totals(before)
            val new = totals(after)
            val added = new.filterKeys { it !in old }.values.map { Change(it.first, 0.0, it.second) }
            val removed = old.filterKeys { it !in new }.values.map { Change(it.first, it.second, 0.0) }
            val kept = new.filterKeys { it in old }.map { (key, v) -> Change(v.first, old.getValue(key).second, v.second) }
                .filter { abs(it.difference) >= 0.005 }
            return HoldingChanges(
                added.sortedByDescending { it.after },
                removed.sortedByDescending { it.before },
                kept.filter { it.difference > 0 }.sortedByDescending { it.difference },
                kept.filter { it.difference < 0 }.sortedBy { it.difference },
            )
        }

        /** One CSV line's fields; quoted fields may hold commas and doubled quotes. */
        private fun fields(line: String): List<String> {
            val out = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    c == '"' && quoted && line.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> { out += field.toString(); field.clear() }
                    else -> field.append(c)
                }
                i++
            }
            out += field.toString()
            return out
        }
    }
}
