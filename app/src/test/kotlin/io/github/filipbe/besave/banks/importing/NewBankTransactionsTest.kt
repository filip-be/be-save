package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.PLN
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewBankTransactionsTest {
    @Test
    fun `knows what it stored under the same reference`() {
        assertEquals(listOf("b"), new(stored = listOf("a"), reported = listOf("a", "b")))
    }

    @Test
    fun `lets each changed reference explain one payment`() {
        assertEquals(emptyList<String>(), new(stored = listOf("a"), reported = listOf("x")))
        assertEquals(listOf("y"), new(stored = listOf("a"), reported = listOf("x", "y")))
        assertEquals(emptyList<String>(), new(stored = listOf("a", "b"), reported = listOf("x", "y")))
    }

    @Test
    fun `adds an equal payment while another one changes its reference`() {
        assertEquals(listOf("y"), new(stored = listOf("a", "b"), reported = listOf("a", "x", "y")))
    }

    @Test
    fun `adds a new equal payment once the bank reports again the one it left out`() {
        assertEquals(emptyList<String>(), new(stored = listOf("a"), reported = listOf("b")))
        assertEquals(listOf("b"), new(stored = listOf("a"), reported = listOf("a", "b")))
    }

    @Test
    fun `gives a changed reference to the payment with the same name`() {
        val stored = listOf(stored("a", name = "Kino Muza"))
        val reported = listOf(reported("x", name = "Piekarnia"), reported("y", name = "KINO MUZA"))

        assertEquals(listOf("x"), newBankTransactions(stored, reported, TODAY).map { it.reference })
    }

    @Test
    fun `takes another day, amount, direction or currency for another payment`() {
        val others = listOf(
            reported("x", bookedOn = TODAY.plusDays(1)),
            reported("x", amount = "12.01"),
            reported("x").copy(direction = Direction.In),
            reported("x").copy(currency = "EUR"),
        )
        for (other in others) assertEquals(listOf(other), newBankTransactions(listOf(stored("a")), listOf(other), TODAY))
    }

    @Test
    fun `keeps both sides of an exchange with one reference`() {
        val exchange = listOf(reported("a").copy(currency = "EUR"), reported("a").copy(direction = Direction.In))

        val new = newBankTransactions(emptyList(), exchange, TODAY)

        assertEquals(exchange, new)
        assertEquals(2, save(new).map { it.id }.toSet().size)
    }

    @Test
    fun `keeps different payments with one reference, such as a transfer and its fee`() {
        val payments = listOf(reported("a"), reported("a", amount = "5.00"), reported("a", bookedOn = TODAY.plusDays(1)))

        val new = newBankTransactions(emptyList(), payments, TODAY)
        assertEquals(payments, new)
        val saved = save(new)
        assertEquals(3, saved.map { it.id }.toSet().size)

        assertTrue(newBankTransactions(saved, payments, TODAY).isEmpty())
        assertEquals(payments.drop(1), newBankTransactions(saved.take(1), payments, TODAY))
    }

    @Test
    fun `counts equal payments that have no reference`() {
        val one = reported(null)
        val first = save(newBankTransactions(emptyList(), listOf(one, one), TODAY))
        assertEquals(2, first.map { it.id }.toSet().size)
        assertEquals("Another phone gives them the same ids", first, save(listOf(one, one)))

        assertTrue(newBankTransactions(first, listOf(one, one), TODAY).isEmpty())

        val third = newBankTransactions(first, listOf(one, one, one), TODAY).single()
        assertEquals(3, (first + save(listOf(third), first.map { it.id }.toSet())).map { it.id }.toSet().size)
    }

    @Test
    fun `leaves out what moves no money, such as the check of a card`() {
        assertTrue(newBankTransactions(emptyList(), listOf(reported("a", amount = "0.00")), TODAY).isEmpty())
    }

    @Test
    fun `gives different content a different version, so that phones agree which one counts`() {
        val (one, other) = listOf("Kino", "Muza").map { save(listOf(reported("a", name = it))).single() }

        assertEquals(one.id, other.id)
        assertNotEquals(one.version, other.version)
    }

    /** Equal payments of 12.00 PLN on one day, told apart only by their references. */
    private fun new(stored: List<String>, reported: List<String>) =
        newBankTransactions(stored.map { stored(it) }, reported.map { reported(it) }, TODAY).map { it.reference }

    private fun stored(reference: String, name: String = "Piekarnia") =
        bankTransaction("12.00", name, day = TODAY, reference = reference)

    private fun reported(reference: String?, name: String = "Piekarnia", amount: String = "12.00", bookedOn: LocalDate = TODAY) = Reported(
        reference = reference,
        direction = Direction.Out,
        amount = amount.toBigDecimal(),
        currency = PLN,
        bookedOn = bookedOn,
        paidOn = bookedOn,
        name = name,
        otherAccount = null,
        description = "",
    )

    private fun save(new: List<Reported>, stored: Set<String> = emptySet()) =
        toBankTransactions(new, "account", stored) { it.amount }
}
