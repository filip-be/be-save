package io.github.filipbe.besave.transactions.history

import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.historyOf
import io.github.filipbe.besave.transactions.Transaction

/**
 * One saved version, and the version its User was looking at, or null if it is the first one.
 * An imported Transaction began as a Bank Transaction, and may have been of another kind.
 */
data class HistoryEntry(val saved: Dated, val before: Dated?)

/** The oldest entry comes first. */
fun Ledger.historyOf(transaction: Transaction): List<HistoryEntry> {
    val versions = datedVersions.historyOf(transaction.id)
    return versions.map { saved -> HistoryEntry(saved, versions.find { it.version == saved.replaces }) }
}
