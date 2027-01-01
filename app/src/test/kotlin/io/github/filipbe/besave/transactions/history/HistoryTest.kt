package io.github.filipbe.besave.transactions.history

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.YESTERDAY_NOON
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.Reported
import io.github.filipbe.besave.banks.importing.withKindsOfShops
import io.github.filipbe.besave.banks.missingnames.named
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.editExpense
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.toDraft
import io.github.filipbe.besave.transactions.Expense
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

    @Test
    fun `tells when the bank told the name, but not that it told the kind of shop later`() {
        val payment = bankTransaction("45.00", reference = "1")
        val named = payment.named("Kiosk")
        fun BankTransaction.withKind() = ledgerOf(this).withKindsOfShops(bankAccountId, listOf(
            Reported(reference, direction, amount, currency, bookedOn, date, name, otherAccount, description, merchantCategoryCode = "5994"),
        )).single()

        val orders = listOf(
            listOf(payment, payment.withKind()) to listOf(payment),
            listOf(payment, named, named.withKind()) to listOf(payment, named),
            payment.withKind().let { listOf(payment, it, it.named("Kiosk")) }.let { it to listOf(it.first(), it.last()) },
        )
        for ((versions, shown) in orders) {
            val ledger = ledgerOf(*versions.toTypedArray())
            val decided = ledger + ledger.decide(versions.last(), expense("45.00"), NOON)
            val history = decided.historyOf(decided.expenses.getValue(payment.id))

            assertEquals(shown, history.dropLast(1).map { it.saved })
            assertEquals("Shown as a change of what the User saw", versions.last(), history.last().before)
        }
    }

    private fun HistoryEntry.amountChange() = "${saved.savedBy} ${(before as Expense).amountPLN} → ${(saved as Expense).amountPLN}"
}
