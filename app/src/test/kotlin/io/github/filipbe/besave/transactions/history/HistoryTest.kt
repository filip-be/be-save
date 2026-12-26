package io.github.filipbe.besave.transactions.history

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.YESTERDAY_NOON
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.manualentry.editExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryTest {
    private val expense = expense("50.00", by = "Ben", savedAt = YESTERDAY_NOON)
    private val ledger = ledgerOf(expense)

    // @id:transactions/history/keeps-edits-that-lost
    @Test
    fun `shows each edit against the version its User was looking at`() {
        val theirs = ledger.editExpense(expense, expense.toDraft().copy(amount = "60"), "Ben", NOON)
        val mine = ledger.editExpense(expense, expense.toDraft().copy(note = "gift"), "Anna", NOON.plusSeconds(1))

        val (added, lost, latest) = (ledger + mine + theirs).historyOf(expense)

        assertEquals(HistoryEntry(expense, before = null), added)
        assertEquals("Ben 50.00 → 60.00", lost.amountChange())
        assertEquals("Anna 50.00 → 50.00", latest.amountChange())
        assertEquals("gift", (latest.saved as Expense).note)
    }

    private fun HistoryEntry.amountChange() = "${saved.savedBy} ${(before as Expense).amountPLN} → ${(saved as Expense).amountPLN}"
}
