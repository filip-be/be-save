package io.github.filipbe.besave.banks.suggesting.trial

import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.bankAccount
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recogniseWaiting
import io.github.filipbe.besave.banks.reviewing.OwnTransferDraft
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.newOwnTransfer
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.Order
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.transactions.Direction
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CasesTest {
    private val ing = bankAccount("Codzienne")

    @Test
    fun `asks once about each Merchant, Payer and Own Transfer that the Users decided`() = runTest {
        val savings = bankAccount("Oszczędności", number = "123")
        val payments = listOf(
            bankTransaction("20.00", "Orlen", bankAccount = ing),
            bankTransaction("30.00", "ORLEN", bankAccount = ing),
            bankTransaction("40.00", "Allegro", bankAccount = ing),
            bankTransaction("200.00", description = "Wypłata z bankomatu 0123", bankAccount = ing),
            bankTransaction("200.00", description = "Wypłata z bankomatu 4567", bankAccount = ing),
            bankTransaction("500.00", "Jan", otherAccount = "123", bankAccount = ing), // To another Bank Account.
            bankTransaction("5000.00", "ACME", Direction.In, otherAccount = "9", bankAccount = ing),
            bankTransaction("7.00", "Nowy", bankAccount = ing), // Nobody has decided it.
        )
        var ledger = ledgerOf(*payments.toTypedArray()) + Ledger(bankAccountVersions = setOf(ing, savings))
        fun decide(index: Int, how: (BankTransaction) -> io.github.filipbe.besave.transactions.Transaction) {
            val payment = ledger.toReview[payments[index].id] ?: return
            ledger += ledger.decide(payment, how(payment), NOON)
        }
        decide(0) { expense("20.00", categoryId = "paliwo") } // Decides the second one too.
        decide(2) { expense("40.00", categoryId = "hobby") }
        for (index in listOf(3, 4, 5)) decide(index) { newOwnTransfer(OwnTransferDraft("200", it.date, ""), Direction.Out, "Anna", NOON) }
        decide(6) { income("5000.00") }

        val model = FakeModel().apply { likely = { _, options -> mapOf(options.first { "Wydatek" in it || "Paliwo" in it || "Przychód" in it || "Odsetki" in it } to 0.95) } }
        val results = ledger.findCases().map { it.askTo(model) }

        fun about(topic: Topic) = results.filter { it.topic == topic }.associate { it.what.lowercase().filterNot(Char::isDigit).trim() to it.isRight }
        assertEquals(mapOf("orlen" to true, "allegro" to true, "wypłata z bankomatu" to false, "acme" to true), about(Topic.Kind))
        assertEquals(mapOf("orlen" to true), about(Topic.ExpenseCategory))
        assertEquals(mapOf("acme" to false), about(Topic.IncomeCategory))
        assertEquals(6, results.size)
    }

    @Test
    fun `asks about the sellers of an Order by what was bought there`() = runTest {
        val shared = bankTransaction("50.00", "Allegro")
        val single = bankTransaction("20.00", "PayU")
        fun order(payment: BankTransaction, vararg sellers: Seller) =
            Order(payment.id, newId(), null, payment.addedAt, sellers.asList(), refundOf = null, sources = setOf(newId()), savedBy = BESAVE, savedAt = NOON)

        val known = listOf("Spiżarnia" to "zakupy-spozywcze", "Mydlarnia" to "kosmetyki", "Kino" to "wyjscia")
            .fold(ledgerOf()) { all, (name, category) -> all + all.addMerchant(listOf(name), name, category, "Anna", NOON) }
        val received = known + ledgerWith(
            listOf(
                shared, order(shared, Seller("Spiżarnia", "30.00".toBigDecimal(), listOf(Item("Kasza", 1, "30.00".toBigDecimal()))), Seller("Mydlarnia", "20.00".toBigDecimal(), listOf(Item("Mydło", 1, "20.00".toBigDecimal())))),
                single, order(single, Seller("Kino", "20.00".toBigDecimal(), listOf(Item("Zamówienie 123")))), // Only what PayU says.
            )
        )
        val model = FakeModel()
        val results = (received + ledgerWith(received.recogniseWaiting())).findCases().map { it.askTo(model) }

        assertEquals(setOf("Spiżarnia (Kasza)", "Mydlarnia (Mydło)"), results.filter { it.topic == Topic.BoughtCategory }.map { it.what }.toSet())
        assertEquals(listOf("Kino"), results.filter { it.topic == Topic.ExpenseCategory }.map { it.what })
        assertTrue("Płatność kartą, odbiorca: kino" in model.asked.map { it.first })
    }

    @Test
    fun `finds how likely a sure answer has to be`() {
        fun result(probability: Double, isRight: Boolean) = Result(Topic.Kind, "", isRight, true, probability, 1.seconds, right = true, answer = isRight)
        val score = Score(List(19) { result(0.8, true) } + result(0.8, false) + result(0.7, false) + result(0.6, true) + result(0.95, true))

        assertEquals(listOf(23, 21, 23), score.run { listOf(count, right, inTop3) })
        assertEquals(1 to 0, score.from(0.9))
        assertEquals(0.8, score.lowestWithWrong(0.05))
        assertNull(Score(listOf(result(0.9, false))).lowestWithWrong(0.05))
    }

    @Test
    fun `counts the kinds of shops for each bank`() {
        val payments = arrayOf(
            bankTransaction("1.00", "Kiosk", bankAccount = ing).copy(merchantCategoryCode = "5994"),
            bankTransaction("2.00", "Orlen", bankAccount = ing),
            bankTransaction("3.00", "Anna", otherAccount = "1", bankAccount = ing),
            bankTransaction("4.00", "ACME", Direction.In, bankAccount = ing),
        )
        assertEquals(mapOf("ING" to (2 to 1)), (ledgerOf(*payments) + Ledger(bankAccountVersions = setOf(ing))).kindsByBank())
    }
}
