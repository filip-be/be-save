package io.github.filipbe.besave.banks.importing

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardPaymentTest {
    @Test
    fun `finds the shop and the day among the details`() {
        val shops = mapOf(
            "SHOP Z1234 K.1" to "SHOP",
            "SHOP 1234" to "SHOP",
            "SHOP K.12" to "SHOP",
            "PIZZERIA 24 H" to "PIZZERIA 24 H",
            "KINO 5" to "KINO 5",
            "1234" to "1234",
        )
        for ((written, shop) in shops) {
            assertEquals(
                CardPayment(shop, LocalDate.parse("2026-01-02")),
                cardPaymentIn(listOf("$written POL 1 012,34 PLN 2026-01-02 123456------1234 JAN KOWALSKI POZNAN")),
            )
        }
    }

    @Test
    fun `finds the shop behind the kind of the payment`() {
        val kind = "Transakcja kartą debetową"
        for (lines in listOf(listOf("$kind, DUMPLINGS PL", kind), listOf(kind, "$kind, DUMPLINGS PL"))) {
            assertEquals(CardPayment("DUMPLINGS PL"), cardPaymentIn(lines))
        }
    }

    @Test
    fun `does not guess from other texts`() {
        for (lines in listOf(
            emptyList(),
            listOf("Płatność BLIK", "Płatność BLIK"),
            listOf("Opłata", "Opłata,"),
            listOf("Opłata za kartę, grudzień"),
            listOf("SHOP POL 12,34 PLN 2026-13-02 123456------1234 JAN KOWALSKI"),
            listOf("Czynsz za 2026-01-02, 12,34 PLN"),
        )) assertNull(lines.toString(), cardPaymentIn(lines))
    }
}
