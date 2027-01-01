package io.github.filipbe.besave.transactions.income

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.PayerMissing
import io.github.filipbe.besave.transactions.history.historyOf
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomesTest {
    private val draft = IncomeDraft(amount = "5000", date = TODAY, categoryId = "wynagrodzenie", payer = "Pracodawca")

    // @id:transactions/income/refuses-wrong-input
    @Test
    fun `says what is wrong with an Income`() {
        assertTrue(problemsWith(draft, TODAY).isEmpty())
        assertEquals(listOf(AmountProblem.NotAboveZero), problemsWith(draft.copy(amount = "0"), TODAY))
        assertEquals(listOf(AmountProblem.TooManyDecimals), problemsWith(draft.copy(amount = "1.234"), TODAY))
        assertEquals(listOf(DateProblem.InFuture), problemsWith(draft.copy(date = TODAY.plusDays(1)), TODAY))
        assertEquals(listOf(CategoryMissing), problemsWith(draft.copy(categoryId = null), TODAY))
        assertEquals(listOf(PayerMissing), problemsWith(draft.copy(payer = " "), TODAY))
    }

    // @id:transactions/income/edits-and-deletes
    @Test
    fun `keeps both amounts in the History and leaves every Overview when deleted`() {
        val income = income("5000.00", by = "Ben")
        val ledger = ledgerOf(income)

        val edited = ledger + ledger.decide(income, newIncome(income.toDraft().copy(amount = "5200"), "Anna", NOON), NOON)
        val corrected = edited.incomes.getValue(income.id)
        assertEquals(listOf("5000.00", "5200.00"), edited.historyOf(corrected).map { (it.saved as Income).amountPLN.toString() })

        val deleted = edited + edited.deleteIncome(corrected, "Anna", NOON)
        assertTrue(deleted.incomes.isEmpty())
        for (refundsCount in RefundsCount.entries) {
            assertNull(deleted.overview(Period.Month(YearMonth.from(TODAY)), refundsCount).income)
        }
    }

    // @id:transactions/income/lists-each-payer-once
    @Test
    fun `finds each known Payer once, the most used first`() {
        val payers = listOf("Praca dorywcza", "pracodawca", "Pracodawca", "Pracodawca", "Bank", "")
        val ledger = ledgerOf(*payers.map { income("1.00", payer = it) }.toTypedArray())

        for (typed in listOf("prac", " PRAC ")) assertEquals(listOf("Pracodawca", "Praca dorywcza"), ledger.findPayers(typed))
        assertEquals(emptyList<String>(), ledger.findPayers("Urząd"))
        assertEquals("Nothing typed yet", listOf("Pracodawca", "Praca dorywcza", "Bank"), ledger.findPayers(" "))
        assertEquals(listOf(false, false, true), listOf("BANK", " ", "Urząd").map(ledger::isNewPayer))
    }

    @Test
    fun `gives the next Income the name at the bank if the last one has no Payer`() {
        val (first, next) = List(2) { bankTransaction("5000.00", "ACME", Direction.In) }
        val ledger = ledgerOf(first)
        val decided = ledger + ledger.decide(first, newIncome(draft.copy(payer = ""), "Anna", NOON), NOON)

        assertEquals("ACME" to "wynagrodzenie", (decided.recognise(next) as Income).let { it.payer to it.categoryId })
    }

    // @id:transactions/income/takes-the-payers-category
    @Test
    fun `takes the Category of the Payer's latest Income that was not for only one`() {
        val earlier = income("5000.00", payer = "Pracodawca")
        val bonus = income("500.00", categoryId = "inne-przychody", payer = "pracodawca", savedAt = NOON)
        val new = draft.copy(categoryId = null)

        assertEquals("inne-przychody", ledgerOf(earlier, bonus).withUsualCategory(new).categoryId)
        assertEquals("wynagrodzenie", ledgerOf(earlier, bonus.copy(onlyThis = true)).withUsualCategory(new).categoryId)
        assertEquals("odsetki", ledgerOf(earlier).withUsualCategory(new.copy(categoryId = "odsetki")).categoryId)
        assertNull(ledgerOf(earlier).withUsualCategory(new.copy(payer = "Bank")).categoryId)

        val retired = ledgerOf(earlier).let { it + it.retireCategory(it.categories.getValue("wynagrodzenie"), "Anna", NOON) }
        assertNull(retired.withUsualCategory(new).categoryId)
    }
}
