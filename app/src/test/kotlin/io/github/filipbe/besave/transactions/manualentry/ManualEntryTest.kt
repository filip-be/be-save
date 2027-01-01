package io.github.filipbe.besave.transactions.manualentry

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.editExpense
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.findMerchants
import io.github.filipbe.besave.merchants.sortedMerchants
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.toDraft
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.MerchantMissing
import io.github.filipbe.besave.transactions.parseAmount
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualEntryTest {
    private val draft = ExpenseDraft(amount = "42.50", date = TODAY, categoryId = "paliwo", merchant = "Orlen")

    // @id:transactions/manual-entry/refuses-wrong-amounts
    @Test
    fun `says what is wrong with an amount`() {
        val expected = mapOf(
            "0" to AmountProblem.NotAboveZero,
            "-5" to AmountProblem.NotAboveZero,
            "1.234" to AmountProblem.TooManyDecimals,
            "" to AmountProblem.NotANumber,
            "abc" to AmountProblem.NotANumber,
            "1,234.50" to AmountProblem.NotANumber,
        )
        for ((amount, problem) in expected) {
            assertEquals(amount, listOf(problem), ledgerOf().problemsWith(draft.copy(amount = amount), null, TODAY))
        }
    }

    @Test
    fun `reads amounts as people write them`() {
        for (text in listOf("1234.5", "1234,50", "1 234,5", "1234.500")) {
            assertEquals(text, 0, parseAmount(text)!!.compareTo("1234.50".toBigDecimal()))
        }
    }

    // @id:transactions/manual-entry/refuses-future-dates
    @Test
    fun `refuses dates in the future`() {
        assertEquals(
            listOf(DateProblem.InFuture),
            ledgerOf().problemsWith(draft.copy(date = TODAY.plusDays(1)), null, TODAY),
        )
        assertTrue(ledgerOf().problemsWith(draft, null, TODAY).isEmpty())
    }

    @Test
    fun `needs a Category and a Merchant`() {
        assertEquals(listOf(CategoryMissing), ledgerOf().problemsWith(draft.copy(categoryId = null), null, TODAY))
        assertEquals(listOf(MerchantMissing), ledgerOf().problemsWith(draft.copy(merchant = ""), null, TODAY))
    }

    @Test
    fun `picks no Retired Category with a Merchant`() {
        val ledger = ledgerOf(expense("5", categoryId = "bilety").copy(merchant = "MPK"))
        val picked = draft.copy(categoryId = null, merchant = "MPK", merchantId = ledger.findMerchants("MPK").single().id)
        assertEquals("bilety", ledger.withUsualCategories(picked).categoryId)

        val retired = ledger + ledger.retireCategory(ledger.categories.getValue("bilety"), "Anna", NOON)
        assertNull(retired.withUsualCategories(picked).categoryId)
    }

    // @id:transactions/manual-entry/suggests-each-merchant-once
    @Test
    fun `lists each Merchant once, the most used first`() {
        val merchants = listOf("Bar Biedra", "biedronka", "Biedronka", "Biedronka", "Orlen", "")
        val ledger = ledgerOf() + ledgerWith(merchants.map { expense("5").copy(merchant = it) })

        fun found(typed: String) = ledger.findMerchants(typed).map { it.name }
        for (typed in listOf("bied", " BIED ")) {
            assertEquals(listOf("biedronka", "bar biedra"), found(typed).map { it.lowercase() })
        }
        assertEquals(emptyList<String>(), found("Lidl"))
        assertEquals("Nothing typed yet", ledger.sortedMerchants().toSet(), ledger.findMerchants("").toSet())
    }

    // @id:transactions/manual-entry/keeps-retired-category-when-edited
    @Test
    fun `keeps a Retired Category when edited`() {
        val expense = expense("50.00", categoryId = "bilety").copy(merchant = "MPK")
        val ledger = ledgerOf(expense).let { it + it.retireCategory(it.categories.getValue("bilety"), "Anna", NOON) }
        val edit = expense.toDraft().copy(amount = "55")
        assertTrue(ledger.problemsWith(edit, expense, TODAY).isEmpty())

        val edited = ledger + ledger.editExpense(expense, edit, "Anna", NOON)

        assertEquals("bilety", edited.expenses.getValue(expense.id).categoryId)
    }

    // @id:transactions/manual-entry/deletes-an-expense
    @Test
    fun `deletes an Expense with its Refund, also from every Overview`() {
        val expense = expense("50.00")
        val ledger = ledgerOf(expense, refund("20.00", of = expense))

        val after = ledger + ledger.deleteExpense(expense, "Anna", NOON)

        assertTrue(after.expenses.isEmpty())
        assertTrue(after.refunds.isEmpty())
        for (refundsCount in RefundsCount.entries) {
            assertTrue(after.overview(Period.Month(YearMonth.from(TODAY)), refundsCount).groups.isEmpty())
        }
    }

    @Test
    fun `keeps the time it was added, whatever happens later`() {
        val expense = expense("50.00")
        val ledger = ledgerOf(expense)

        val edited = (ledger + ledger.editExpense(expense, draft, "Ben", NOON)).expenses.getValue(expense.id)

        assertEquals(expense.addedAt, edited.addedAt)
        assertEquals(expense.version, edited.replaces)
        assertNull(expense.replaces)
    }
}
