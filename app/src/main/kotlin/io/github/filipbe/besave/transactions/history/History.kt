package io.github.filipbe.besave.transactions.history

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.historyOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction

/** One saved version, and the version its User was looking at, or null if they added the Transaction. */
data class HistoryEntry(val saved: Transaction, val before: Transaction?)

/** The oldest entry comes first. */
fun Ledger.historyOf(transaction: Transaction): List<HistoryEntry> {
    val versions = when (transaction) {
        is Expense -> expenseVersions.historyOf(transaction.id)
        is Refund -> refundVersions.historyOf(transaction.id)
        is Income -> incomeVersions.historyOf(transaction.id)
    }
    return versions.map { saved -> HistoryEntry(saved, versions.find { it.version == saved.replaces }) }
}
