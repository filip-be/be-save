package io.github.filipbe.besave.banks.missingnames

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.importing.Report
import io.github.filipbe.besave.banks.importing.Reported
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.transactions.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingNamesTest {
    // @id:banks/missing-names/decision-counts-more
    @Test
    fun `puts another User's decision above a name, even if the bank books ahead`() {
        for (day in listOf(TODAY.minusDays(2), TODAY.plusDays(3))) {
            val payment = bankTransaction("45.00", day = day)
            val theirs = ledgerOf(payment).let { it + it.decide(payment, expense("45.00", categoryId = "wyjscia", by = "Ben"), NOON) }
            val mine = ledgerOf(payment, expense("10.00", categoryId = "hobby").copy(merchant = "Kino Muza"))
            val named = payment.named("Kino Muza")
            val recognised = mine.recognise(named)!!

            val merged = theirs + ledgerWith(listOf(named, recognised))
            assertEquals("wyjscia", merged.expenses.getValue(payment.id).categoryId)
            assertTrue(merged.toReview.isEmpty())
        }
    }

    @Test
    fun `follows what the bank calls a payment now, and guesses nothing`() {
        val (known, renamed, ambiguous, unknown) = List(4) { bankTransaction("1.00", reference = "$it") }
        val named = bankTransaction("1.00", "Kiosk", reference = "named")
        val account = ConnectedAccount("account", "uid", name = "", number = null, detailsIds = mapOf(known.id to "a", renamed.id to "old", "decided" to "x"))
        val reported = listOf("1" to "new", "2" to "b", "2" to "c", "3" to null, "named" to "d").map { (reference, detailsId) ->
            Reported(reference, Direction.Out, "1.00".toBigDecimal(), "PLN", TODAY, TODAY, "", null, "", detailsId = detailsId)
        }

        val ids = ledgerOf(known, renamed, ambiguous, unknown, named).detailsIds(account, Report(reported, TODAY))

        assertEquals(mapOf(known.id to "a", renamed.id to "new"), ids)
    }
}
