package io.github.filipbe.besave.transactions.refunds

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.editExpense
import io.github.filipbe.besave.transactions.manualentry.problemsWith
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.total
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RefundsTest {
    private val expense = expense("300.00", date = TODAY.minusDays(7))
    private val refund = refund("100.00", of = expense, date = TODAY.minusDays(1))
    private val ledger = ledgerOf(listOf(expense), listOf(refund))

    // @id:transactions/refunds/refunds-an-expense-in-steps
    @Test
    fun `takes the rest of the money later`() {
        val draft = RefundDraft("200", TODAY)
        assertTrue(ledger.problemsWith(draft, expense, null, TODAY).isEmpty())

        val after = ledger + addRefund(draft, expense, "Anna", NOON)

        assertEquals("300.00", after.refundsOf(expense).total().toString())
        assertTrue(after.refunds.values.all { after.categoryOf(it).name == "Ubrania" })
    }

    // @id:transactions/refunds/refuses-more-than-the-expense
    @Test
    fun `refuses more than what is left`() {
        assertEquals(
            listOf(AmountProblem.MoreThanLeft("200.00".toBigDecimal())),
            ledger.problemsWith(RefundDraft("200.01", TODAY), expense, null, TODAY),
        )
    }

    @Test
    fun `an edited Refund does not count against itself`() {
        assertTrue(ledger.problemsWith(RefundDraft("300", refund.date), expense, refund, TODAY).isEmpty())
        assertEquals(
            listOf(AmountProblem.MoreThanLeft("300.00".toBigDecimal())),
            ledger.problemsWith(RefundDraft("300.01", refund.date), expense, refund, TODAY),
        )
    }

    // @id:transactions/refunds/refuses-expense-below-its-refunds
    @Test
    fun `refuses an Expense below its Refunds`() {
        fun problemsAt(amount: String) = ledger.problemsWith(expense.toDraft().copy(amount = amount), expense, TODAY)

        assertEquals(listOf(AmountProblem.AlreadyRefunded("100.00".toBigDecimal())), problemsAt("99.99"))
        assertTrue(problemsAt("100").isEmpty())
    }

    // @id:transactions/refunds/refuses-date-before-the-expense
    @Test
    fun `refuses a Refund before its Expense`() {
        val fromYesterday = expense("50.00", date = TODAY.minusDays(1))
        val ledger = ledgerOf(fromYesterday)

        assertEquals(
            listOf(DateProblem.BeforeExpense(TODAY.minusDays(1))),
            ledger.problemsWith(RefundDraft("50", TODAY.minusDays(2)), fromYesterday, null, TODAY),
        )
        assertEquals(
            listOf(DateProblem.InFuture),
            ledger.problemsWith(RefundDraft("50", TODAY.plusDays(1)), fromYesterday, null, TODAY),
        )
    }

    // @id:transactions/refunds/refuses-expense-after-its-refunds
    @Test
    fun `refuses to move an Expense past its first Refund`() {
        fun problemsOn(date: LocalDate) = ledger.problemsWith(expense.toDraft().copy(date = date), expense, TODAY)

        assertEquals(listOf(DateProblem.AfterRefund(TODAY.minusDays(1))), problemsOn(TODAY))
        assertTrue(problemsOn(TODAY.minusDays(1)).isEmpty())
    }

    // @id:transactions/refunds/returns-with-its-expense
    @Test
    fun `returns when a later edit brings its Expense back`() {
        val deleted = ledger.deleteExpense(expense, "Ben", NOON)
        val edited = ledger.editExpense(expense, expense.toDraft().copy(note = "blue"), "Anna", NOON.plusSeconds(1))
        assertTrue((ledger + deleted).refunds.isEmpty())

        for (merged in listOf(ledger + deleted + edited, ledger + edited + deleted)) {
            assertEquals("blue", merged.expenses.getValue(expense.id).note)
            assertEquals(listOf(refund), merged.refundsOf(expense))
        }
    }

    @Test
    fun `lets Users repair an Expense that was refunded too much while they were offline`() {
        val overRefunded = ledgerOf(listOf(expense), listOf(refund, refund("250.00", of = expense, date = TODAY)))

        fun problemsAt(amount: String) = overRefunded.problemsWith(expense.toDraft().copy(amount = amount), expense, TODAY)
        assertTrue("Other details can change", problemsAt("300.00").isEmpty())
        assertTrue("A step in the right direction", problemsAt("320.00").isEmpty())
        assertEquals(listOf(AmountProblem.AlreadyRefunded("350.00".toBigDecimal())), problemsAt("299.00"))

        assertTrue(overRefunded.problemsWith(RefundDraft("90", refund.date), expense, refund, TODAY).isEmpty())
        assertEquals(
            listOf(AmountProblem.MoreThanLeft("0.00".toBigDecimal())),
            overRefunded.problemsWith(RefundDraft("1", TODAY), expense, null, TODAY),
        )
    }
}
