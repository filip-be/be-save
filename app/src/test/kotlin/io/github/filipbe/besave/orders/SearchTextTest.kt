package io.github.filipbe.besave.orders

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTextTest {
    private val day = LocalDate.parse("2026-12-24")

    @Test
    fun `looks for the amount with a comma and with a point`() {
        assertEquals("""("197,53" OR "197.53")""", amountsIn(searchText("197.53".toBigDecimal(), day..day)))
        assertEquals("""("45,00" OR "45.00")""", amountsIn(searchText("45".toBigDecimal(), day..day)))
    }

    @Test
    fun `looks for thousands with and without a space`() {
        assertEquals("""("1234,50" OR "1234.50" OR "1 234,50" OR "1 234.50")""", amountsIn(searchText("1234.5".toBigDecimal(), day..day)))
    }

    @Test
    fun `asks for whole days in Poland, also when the clocks change`() {
        val text = searchText("1.00".toBigDecimal(), LocalDate.parse("2026-10-24")..LocalDate.parse("2026-10-25"), "allegro.pl")

        val start = Instant.parse("2026-10-23T22:00:00Z").epochSecond
        val end = Instant.parse("2026-10-25T23:00:00Z").epochSecond
        assertEquals("""from:allegro.pl ("1,00" OR "1.00") after:$start before:$end""", text)
    }

    private fun amountsIn(text: String) = text.substringBefore(" after:")
}
