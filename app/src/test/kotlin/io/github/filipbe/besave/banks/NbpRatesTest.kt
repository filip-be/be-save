package io.github.filipbe.besave.banks

import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class NbpRatesTest {
    private val nbp = MockWebServer()
    private lateinit var rates: NbpRates
    private val day = LocalDate.parse("2026-11-16")
    private val now = Instant.parse("2026-12-24T23:30:00Z")

    @Before
    fun start() {
        nbp.start()
        rates = NbpRates(nbp.url("/"))
    }

    @After
    fun stop() = nbp.close()

    @Test
    fun `finds the last rate before a day in table A`() = runTest {
        answer(200, """{"table":"A","code":"EUR","rates":[{"effectiveDate":"2026-11-12","mid":4.1},{"effectiveDate":"2026-11-13","mid":4.2500}]}""")

        assertEquals("4.2500", rates.rateBefore(day, "EUR", now).toString())
        assertEquals("GET /api/exchangerates/rates/a/EUR/2026-11-01/2026-11-15/?format=json HTTP/1.1", nbp.takeRequest().requestLine)
    }

    @Test
    fun `looks into table B for what A lacks`() = runTest {
        answer(404, "404 NotFound")
        answer(200, """{"table":"B","code":"AED","rates":[{"effectiveDate":"2026-11-10","mid":0.9876}]}""")

        assertEquals("0.9876", rates.rateBefore(day, "AED", now).toString())
        nbp.takeRequest()
        assertEquals("/api/exchangerates/rates/b/AED/2026-11-01/2026-11-15/", nbp.takeRequest().url.encodedPath)
    }

    @Test
    fun `never asks beyond today in Poland, which the bank refuses`() = runTest {
        for ((payment, until) in listOf("2027-06-01" to "2026-12-25", "2026-12-25" to "2026-12-24")) {
            answer(200, """{"rates":[{"effectiveDate":"2026-12-24","mid":4.4388}]}""")
            assertEquals("4.4388", rates.rateBefore(LocalDate.parse(payment), "EUR", now).toString())
            assertEquals(until, nbp.takeRequest().url.pathSegments[6])
        }
    }

    @Test
    fun `tells a currency without a rate from a failure`() {
        runTest {
            repeat(2) { answer(404, "404 NotFound") }
            assertNull(rates.rateBefore(day, "XYZ", now))
        }
        answer(503, "")
        assertThrows(IOException::class.java) { runTest { rates.rateBefore(day, "EUR", now) } }
        answer(200, "<html>")
        assertThrows(IOException::class.java) { runTest { rates.rateBefore(day, "EUR", now) } }
    }

    private fun answer(code: Int, body: String) = nbp.enqueue(MockResponse(code, body = body))
}
