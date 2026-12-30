package io.github.filipbe.besave.ledger

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.bankAccount
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerFilesTest {
    private val expense = expense(
        amount = "42.50",
        date = LocalDate.parse("2026-11-30"),
        savedAt = Instant.parse("2026-12-24T12:00:00Z"),
        id = "e1",
    ).copy(version = "v1")

    @Test
    fun `writes amounts as exact numbers and days as days`() {
        val json = Ledger(expenseVersions = setOf(expense)).toJson()

        assertEquals(
            """{"formatVersion":7,"expenses":[{"id":"e1","version":"v1","replaces":null,""" +
                """"addedAt":"2026-12-24T12:00:00Z","amountPLN":42.50,"date":"2026-11-30","categoryId":"ubrania-i-obuwie",""" +
                """"merchant":"","note":"","savedBy":"Anna","savedAt":"2026-12-24T12:00:00Z","deleted":false}]}""",
            json,
        )
    }

    @Test
    fun `reads what it wrote`() {
        val ledger = ledgerOf(expense, refund("20.00", of = expense), income("5000.00"), bankTransaction("20.00", currency = "EUR", amountPLN = null)) +
            Ledger(bankAccountVersions = setOf(bankAccount("Codzienne")))

        assertEquals(ledger, ledger.files().values.map { ledgerFrom(it.toJson()) }.reduce(Ledger::plus))
        assertEquals(Ledger(expenseVersions = setOf(expense)), ledgerFrom(Ledger(expenseVersions = setOf(expense)).toJson().replace("42.50", "42.5")))
    }

    @Test
    fun `reads files from earlier versions of the app`() {
        val json = Ledger(expenseVersions = setOf(expense)).toJson()

        for (version in 1..6) {
            val earlier = json.replace("\"formatVersion\":7", "\"formatVersion\":$version")
            assertEquals(Ledger(expenseVersions = setOf(expense)), ledgerFrom(earlier))
        }
    }

    @Test
    fun `keeps Merchants and their names in a file of their own, and those that nobody saved in none`() {
        val payment = bankTransaction("45.00", "Kino Muza", day = LocalDate.parse("2026-11-30"))
        val ledger = ledgerOf(payment, expense.copy(merchant = "Rossmann"))
        assertEquals(setOf("categories.json", "transactions-2026-11.json", "transactions-2026-12.json"), ledger.files().keys)

        val decided = ledger + ledger.decide(payment, newExpense(ExpenseDraft("45", payment.date, "wyjscia"), "Anna", NOON), NOON)
        val merchants = decided.files().getValue("merchants.json")

        assertTrue(isLedgerFile("merchants.json"))
        assertEquals(listOf("Kino Muza"), merchants.merchantVersions.map { it.name })
        assertEquals(listOf("Kino Muza"), merchants.merchantNameVersions.map { it.name })
        assertEquals(merchants, ledgerFrom(merchants.toJson()))
        assertEquals(decided, decided.files().values.map { ledgerFrom(it.toJson()) }.reduce(Ledger::plus))
    }

    @Test
    fun `keeps a Transaction in the month it was added, in UTC`() {
        val lateInDecember = expense("1.00", LocalDate.parse("2026-06-01"), savedAt = Instant.parse("2026-12-31T23:59:59Z"))
        val refund = refund("1.00", of = lateInDecember, savedAt = Instant.parse("2027-01-01T00:00:00Z"))

        val files = ledgerOf(lateInDecember, refund).files()

        assertEquals(listOf("categories.json", "transactions-2026-12.json", "transactions-2027-01.json"), files.keys.toList())
        assertEquals(setOf(refund), files.getValue("transactions-2027-01.json").refundVersions)
    }

    @Test
    fun `keeps a decision about a Bank Transaction in the same file`() {
        val payment = bankTransaction("45.00", "Kino Muza", day = LocalDate.parse("2026-11-30"))
        val ledger = ledgerOf(payment) + Ledger(bankAccountVersions = setOf(bankAccount("Codzienne")))
        val decided = ledger + ledger.decide(payment, newExpense(ExpenseDraft("45", payment.date, "wyjscia"), "Anna", NOON), NOON)

        assertEquals(listOf("categories.json", "merchants.json", "bank-accounts.json", "transactions-2026-11.json"), decided.files().keys.toList())
    }

    @Test
    fun `refuses files it does not understand`() {
        assertThrows(UpdateNeededException::class.java) { ledgerFrom("""{"formatVersion":99,"expenses":"new"}""") }
        for (damaged in listOf("", "[]", "{}", """{"formatVersion":1,"expenses":[{}]}""", Ledger(expenseVersions = setOf(expense)).toJson().replace("42.50", "42.505"))) {
            assertThrows(damaged, IOException::class.java) { ledgerFrom(damaged) }
        }
    }
}
