package io.github.filipbe.besave.banks.suggesting

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductLinesTest {
    @Test
    fun `asks only about lines that a price follows`() {
        val table = """
            Dziękujemy za zamówienie
            Numer: 10234
            Produkt
            Ilość
            Cena
            Buty trekkingowe męskie 43
            1
            1 249,00 zł
            Regulamin sklepu
            Zwroty do 30 dni
        """.trimIndent()
        assertEquals(listOf("Ilość", "Cena", "Buty trekkingowe męskie 43"), linesWithPrice(table))
    }

    @Test
    fun `leaves out the price in the same line`() {
        assertEquals(
            listOf("Nasiona pomidora 1 g", "Karma dla kota 2 kg, 1 szt.", "Razem"),
            linesWithPrice("Nasiona pomidora 1 g – 6,49 zł\nKarma dla kota 2 kg, 1 szt. 54.90 PLN\n2 szt. x 19,50 zł\nRazem: 61,39 zł\nDziękujemy"),
        )
    }
}
