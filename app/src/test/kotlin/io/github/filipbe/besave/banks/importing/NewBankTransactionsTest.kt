package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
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

        assertEquals(listOf("x"), newOf(stored, reported).map { it.reference })
    }

    @Test
    fun `takes another day, amount, direction or currency for another payment`() {
        val others = listOf(
            reported("x", bookedOn = TODAY.plusDays(1)),
            reported("x", amount = "12.01"),
            reported("x").copy(direction = Direction.In),
            reported("x").copy(currency = "EUR"),
        )
        for (other in others) assertEquals(listOf(other), newOf(listOf(stored("a")), listOf(other)))
    }

    @Test
    fun `keeps both sides of an exchange with one reference`() {
        val exchange = listOf(reported("a").copy(currency = "EUR"), reported("a").copy(direction = Direction.In))

        val new = newOf(emptyList(), exchange)

        assertEquals(exchange, new)
        assertEquals(2, save(new).map { it.id }.toSet().size)
    }

    @Test
    fun `keeps different payments with one reference, such as a transfer and its fee`() {
        val payments = listOf(reported("a"), reported("a", amount = "5.00"), reported("a", bookedOn = TODAY.plusDays(1)))

        val new = newOf(emptyList(), payments)
        assertEquals(payments, new)
        val saved = save(new)
        assertEquals(3, saved.map { it.id }.toSet().size)

        assertTrue(newOf(saved, payments).isEmpty())
        assertEquals(payments.drop(1), newOf(saved.take(1), payments))
    }

    @Test
    fun `counts equal payments that have no reference`() {
        val one = reported(null)
        val first = save(newOf(emptyList(), listOf(one, one)))
        assertEquals(2, first.map { it.id }.toSet().size)
        assertEquals("Another phone gives them the same ids", first, save(listOf(one, one)))

        assertTrue(newOf(first, listOf(one, one)).isEmpty())

        val third = newOf(first, listOf(one, one, one)).single()
        assertEquals(3, (first + save(listOf(third), first.map { it.id }.toSet())).map { it.id }.toSet().size)
    }

    @Test
    fun `counts equal payments that share a reference`() {
        val one = reported("a")
        val both = save(newOf(emptyList(), listOf(one, one)))
        assertEquals(2, both.map { it.id }.toSet().size)
        assertTrue(newOf(both, listOf(one, one)).isEmpty())

        val first = save(listOf(one))
        val second = save(newOf(first, listOf(one, one)), first.map { it.id }.toSet())
        assertEquals("Later or at once, they get the same ids", both, first + second)
    }

    @Test
    fun `counts equal payments while one of them gets another reference or day`() {
        val one = reported("a")
        val both = save(listOf(one, one))
        for (changed in listOf(reported("x"), reported("a", bookedOn = TODAY.plusDays(1)))) {
            assertTrue(newOf(both, listOf(one, changed)).isEmpty())
            assertEquals(1, newOf(both, listOf(one, one, changed)).size)
            assertEquals(1, newOf(both.take(1), listOf(one, changed)).size)
        }
    }

    @Test
    fun `finds the new one among equal payments that differ in their details`() {
        val cinema = reported("a", name = "Kino Muza")
        val bakery = reported("a")
        for (reported in listOf(listOf(cinema, bakery), listOf(bakery, cinema))) {
            assertEquals(listOf(cinema), newOf(save(listOf(bakery)), reported))
            assertEquals(save(listOf(cinema, bakery)), save(newOf(emptyList(), reported)))
        }
    }

    @Test
    fun `leaves out what moves no money, such as the check of a card`() {
        assertTrue(newOf(emptyList(), listOf(reported("a", amount = "0.00"))).isEmpty())
    }

    @Test
    fun `gives different content a different version, so that phones agree which one counts`() {
        val (one, other) = listOf("Kino", "Muza").map { save(listOf(reported("a", name = it))).single() }

        assertEquals(one.id, other.id)
        assertNotEquals(one.version, other.version)
    }

    @Test
    fun `recognises a payment that the bank moved to another day`() {
        for (day in listOf(TODAY.plusDays(3), TODAY.minusDays(3))) {
            assertEquals(emptyList<Reported>(), newOf(listOf(stored("a")), listOf(reported("a", bookedOn = day)), since = TODAY.minusDays(9)))
        }
    }

    @Test
    fun `lets a moved payment explain only one, and only while it is gone from its old day`() {
        val moved = reported("a", bookedOn = TODAY.plusDays(1))
        val another = reported("a", bookedOn = TODAY.plusDays(2))

        assertEquals(listOf(another), newOf(listOf(stored("a")), listOf(moved, another)))
        assertEquals(listOf(moved), newOf(listOf(stored("a")), listOf(reported("a"), moved)))
    }

    @Test
    fun `takes a reused reference for a new payment if the old one is too long ago to be reported`() {
        val new = reported("a", bookedOn = TODAY.plusDays(20))
        assertEquals(listOf(new), newBankTransactions(listOf(stored("a")), Report(listOf(new), completeSince = TODAY.plusDays(1)), TODAY))
    }

    @Test
    fun `keeps a transfer and its fee apart when the bank moves one of them`() {
        val transfer = reported("a", bookedOn = TODAY.plusDays(1))
        val fee = reported("a", amount = "1.00", bookedOn = TODAY.plusDays(1))

        assertEquals(listOf(fee), newOf(listOf(stored("a")), listOf(transfer, fee)))
    }

    @Test
    fun `follows the reference before the day when both could explain a payment`() {
        val stored = listOf(stored("a"), stored("b").copy(bookedOn = TODAY.plusDays(1)))
        val reported = listOf(reported("a", bookedOn = TODAY.plusDays(1)), reported("c", bookedOn = TODAY.plusDays(1)))

        assertEquals(emptyList<Reported>(), newOf(stored, reported))
    }

    /** As if the bank showed everything [since] that day. */
    private fun newOf(stored: List<BankTransaction>, reported: List<Reported>, since: LocalDate = TODAY) =
        newBankTransactions(stored, Report(reported, completeSince = since), since)

    /** Equal payments of 12.00 PLN on one day, told apart only by their references. */
    private fun new(stored: List<String>, reported: List<String>) =
        newOf(stored.map { stored(it) }, reported.map { reported(it) }).map { it.reference }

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
