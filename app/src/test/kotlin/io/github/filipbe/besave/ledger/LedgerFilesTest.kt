package io.github.filipbe.besave.ledger

import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.refund
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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
            """{"formatVersion":2,"expenses":[{"id":"e1","version":"v1","replaces":null,""" +
                """"addedAt":"2026-12-24T12:00:00Z","amountPLN":42.50,"date":"2026-11-30","categoryId":"ubrania",""" +
                """"merchant":"","note":"","savedBy":"Anna","savedAt":"2026-12-24T12:00:00Z","deleted":false}]}""",
            json,
        )
    }

    @Test
    fun `reads what it wrote`() {
        val ledger = ledgerOf(expense, refund("20.00", of = expense), income("5000.00"))

        assertEquals(ledger, ledger.files().values.map { ledgerFrom(it.toJson()) }.reduce(Ledger::plus))
        assertEquals(Ledger(setOf(), setOf(), setOf(expense)), ledgerFrom(Ledger(expenseVersions = setOf(expense)).toJson().replace("42.50", "42.5")))
    }

    @Test
    fun `reads files from before there was Income`() {
        val json = Ledger(expenseVersions = setOf(expense)).toJson().replace("\"formatVersion\":2", "\"formatVersion\":1")

        assertEquals(Ledger(expenseVersions = setOf(expense)), ledgerFrom(json))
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
    fun `refuses files it does not understand`() {
        assertThrows(UpdateNeededException::class.java) { ledgerFrom("""{"formatVersion":99,"expenses":"new"}""") }
        for (damaged in listOf("", "[]", "{}", """{"formatVersion":1,"expenses":[{}]}""", Ledger(expenseVersions = setOf(expense)).toJson().replace("42.50", "42.505"))) {
            assertThrows(damaged, IOException::class.java) { ledgerFrom(damaged) }
        }
    }
}
