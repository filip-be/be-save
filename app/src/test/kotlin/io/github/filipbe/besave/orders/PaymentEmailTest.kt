package io.github.filipbe.besave.orders

import io.github.filipbe.besave.TODAY
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The emails of Allegro and the Payment Services, with their real structure and made-up content. */
class PaymentEmailTest {
    // ---- Allegro

    @Test
    fun `reads each seller with the products, and no address`() {
        val email = allegroEmail(
            "100.00",
            Basket("MYDLARNIA &quot;PIANA&quot; Sp. z o.o.", "60.00", listOf(Triple("Mydło 100 g", 4, "10.5"), Triple("Szampon &amp; odżywka", 1, "18"))),
            basket("Zdrowa Spiżarnia", "40.0", "Kasza"),
            day = TODAY,
        )
        val sellers = listOf(
            seller("MYDLARNIA \"PIANA\" Sp. z o.o.", "60.00", Item("Mydło 100 g", 4, "42.00".toBigDecimal()), Item("Szampon & odżywka", 1, "18.00".toBigDecimal())),
            seller("Zdrowa Spiżarnia", "40.00", Item("Kasza", 1, "40.00".toBigDecimal())),
        )
        assertEquals(PaymentEmail("100.00".toBigDecimal(), sellers), read(email))
    }

    // @id:orders/finding-orders/delivery-and-discount
    @Test
    fun `spreads what a coupon took off, and gives the delivery to its seller`() {
        val email = allegroEmail(
            "90.00",
            Basket("Mydlarnia", "70.00", listOf(Triple("Mydło", 6, "10.00"))),
            basket("Zdrowa Spiżarnia", "30.00"),
            day = TODAY,
        )
        assertEquals(listOf("63.00", "27.00"), read(email)!!.sellers.map { "${it.amountPLN}" })
    }

    @Test
    fun `gives the last grosz to the seller who gets the most`() {
        fun spread(paid: String, vararg prices: String) = spread(paid.toBigDecimal(), prices.map { seller("S$it", it) }).map { "${it.amountPLN}" }

        assertEquals(listOf("3.33", "3.33", "3.34"), spread("10.00", "33.33", "33.33", "33.34"))
        assertEquals(listOf("10.00", "20.01", "10.00"), spread("40.01", "10.00", "20.00", "10.00"))
        assertEquals(listOf("0.01"), spread("0.01", "5.00", "1.00", "1.00"))

        val random = Random(1)
        repeat(10_000) {
            val prices = List(random.nextInt(1, 8)) { BigDecimal(random.nextInt(1, 50_000)).movePointLeft(2) }
            val paid = BigDecimal(random.nextInt(1, prices.sumOf { it }.movePointRight(2).toInt() + 1_000)).movePointLeft(2)
            val sellers = spread(paid, prices.mapIndexed { index, price -> seller("$index", "$price") })
            assertEquals(paid, sellers.sumOf { it.amountPLN })
            assertTrue(sellers.all { it.amountPLN.signum() > 0 && it.amountPLN.scale() == 2 })
        }
    }

    @Test
    fun `takes two Orders of one seller together`() {
        val email = allegroEmail("30.00", basket("Mydlarnia", "10.00", "Mydło"), basket("MYDLARNIA", "20.00", "Gąbka"), day = TODAY)
        assertEquals(listOf("Mydlarnia" to listOf("Mydło", "Gąbka")), read(email)!!.sellers.map { seller -> seller.name to seller.items.map { it.name } })
        assertEquals("30.00".toBigDecimal(), read(email)!!.sellers.single().amountPLN)
    }

    @Test
    fun `counts on the prices if the text does not say what was paid`() {
        val email = allegroEmail("90.00", basket("Mydlarnia", "100.00"), day = TODAY)
        assertEquals("100.00".toBigDecimal(), read(email.copy(html = email.html.replace("Płatność", "Zapłacono")))!!.amountPLN)
    }

    // @id:orders/finding-orders/unreadable-email
    @Test
    fun `understands all of an email or nothing`() {
        val email = allegroEmail("100.00", basket("Mydlarnia", "60.00"), basket("Zdrowa Spiżarnia", "40.00"), day = TODAY)
        val changes = listOf(
            "ld+json" to "json", "\"Order\"" to "\"Invoice\"", "\"Zdrowa Spiżarnia\"" to "\"\"", "\"Zdrowa Spiżarnia\"" to "{}", "\"40.00\"" to "\"1e999999999\"",
            "\"40.00\"" to "\"-40.00\"", "\"40.00\"" to "null", "\"PLN\"" to "\"EUR\"", "\"acceptedOffer\"" to "\"offers\"", "}]</script>" to "</script>",
            "\"value\":\"1\"" to "\"value\":\"99999999999\"", "\"60.00\"" to "[".repeat(100_000),
        )
        assertNotNull(read(email))
        for ((from, to) in changes) assertNull(to.take(20), read(email.copy(html = email.html.replace(from, to))))
        // Something for free is not a seller who was paid.
        assertEquals(listOf("Zdrowa Spiżarnia"), read(email.copy(html = email.html.replace("\"60.00\"", "\"0.00\"")))!!.sellers.map { it.name })
    }

    @Test
    fun `gives up on data that is nested too deeply`() {
        for (nested in listOf("[" to "]", "{\"a\":" to "}")) for (isClosed in listOf(true, false)) {
            val data = nested.first.repeat(500_000) + "1" + if (isClosed) nested.second.repeat(500_000) else ""
            var failure: Throwable? = null
            // Android's threads have small stacks.
            Thread(null, { failure = runCatching { assertNull(read(FakeEmail("a@allegro.pl", "<script type=\"application/ld+json\">$data</script>", TODAY))) }.exceptionOrNull() }, "small", 256_000)
                .run { start(); join() }
            assertNull(failure?.toString()?.take(200), failure)
        }
    }

    // ---- The Payment Services

    @Test
    fun `reads PayU's notice`() {
        assertEquals(notice("1234.50", "KINO MUZA SP. Z O.O.", "Zamówienie 12/3"), read(payUNotice("1 234,50", "KINO MUZA SP. Z O.O.", TODAY)))

        val english = """
            We have registered your payment for KINO MUZA S.A. (http://kino.example).
            Payment description: Tickets
            Amount: 26.50 PLN
            Converted amount: -
        """
        assertEquals(notice("26.50", "KINO MUZA S.A.", "Tickets"), read("payu.com", english))
        assertEquals("Jan Zmyślony Sp. z o.o.", read("payu.com", english.replace("KINO MUZA S.A. (http://kino.example)", "Jan Zmyślony Sp. z o.o."))!!.sellers.single().name)
    }

    @Test
    fun `reads PayU's email about money back`() {
        val email = payURefundNotice("80,00", "200,00", LocalDate.parse("2026-05-05"), day = TODAY)
        assertEquals(PaymentEmail("80.00".toBigDecimal(), emptyList(), OriginalPayment("200.00".toBigDecimal(), LocalDate.parse("2026-05-05"))), read(email))
        assertNull(read(email.copy(html = email.html.replace("2026-05-05", "5 maja"))))
    }

    @Test
    fun `reads the notices of the other services`() {
        val przelewy24 = """
            informujemy o zarejestrowaniu nowej transakcji płatniczej w Serwisie Przelewy24 dla KINO MUZA.
            Odbiorca wpłaty: KINO MUZA
            Kwota transakcji: 60,00 PLN
            Dodatkowe opłaty:
            1,00 PLN
            Opis: Zamówienie nr 7
        """
        assertEquals(notice("61.00", "KINO MUZA", "Zamówienie nr 7"), read("przelewy24.pl", przelewy24))
        val english = """
            Payee: Muza Cinema sp. z o.o.
            Transaction amount: 12,30 PLN
            Additional fees:
            0,00 PLN
            Description: Order nr 8
        """
        assertEquals(notice("12.30", "Muza Cinema sp. z o.o.", "Order nr 8"), read("przelewy24.pl", english))

        val tpay = """
            Poprawnie zaksięgowano płatność za: Bilety w: dobrej cenie w: KINO MUZA SP. Z O.O..
            Opis zamówienia w KINO MUZA SP. Z O.O.: Bilety w: dobrej cenie
            Kwota transakcji: 9,90 PLN
            Dodatkowe opłaty: 0,00 PLN
        """
        assertEquals(notice("9.90", "KINO MUZA SP. Z O.O.", "Bilety w: dobrej cenie"), read("tpay.com", tpay))

        val autopay = """
            Odbiorca:
            KINO MUZA
            Kwota transakcji:
            1500,00 PLN
            Opłata za realizację transakcji:
            2,00 PLN
            Łączna kwota:
            1502,00 PLN
        """
        assertEquals(notice("1502.00", "KINO MUZA", null), read("autopay.pl", autopay))
    }

    @Test
    fun `reads the plain text if there is no other`() {
        val lines = "zarejestrowaliśmy zlecenie płatności dla Kino Muza (http://a.example).\r\nOpis płatności: Bilety\r\nKwota: 45,00 PLN"
        assertEquals(notice("45.00", "Kino Muza", "Bilety"), readerOf("payu.com").read(Email(TODAY, emptyList(), html = "<p>Zobacz</p>", plain = lines)))
    }

    @Test
    fun `does not understand another currency, or a description that looks like an amount`() {
        val email = payUNotice("45,00", "Kino Muza", TODAY)
        assertNull(read(email.copy(html = email.html.replace("45,00 PLN", "45,00 EUR"))))
        assertNull(read(email.copy(html = email.html.replace("Zamówienie 12/3", "Bilety<br>Kwota: 9,99 PLN"))))
        assertNull(read(email.copy(html = email.html.replace("<b>Kino Muza</b> (", "("))))
    }

    @Test
    fun `keeps no contacts from a description`() {
        fun payeeOf(name: String) = read(payUNotice("45,00", name, TODAY))!!.sellers.single().name
        fun itemsOf(description: String) = read(payUNotice("45,00", "Kino Muza", TODAY, description))!!.sellers.single().items.map { it.name }

        assertEquals(listOf("Bilet dla"), itemsOf("Bilet dla jan.zmyslony@poczta.example +48 500 000 000"))
        val phones = listOf(
            "500-000-000", "500000000", "500.000.000", "+48.500.000.000", "+48 500 000 000", "0048500000000", "500/000/000",
            "(22) 500-00-00", "22 500 00 00", "+48 (22) 500 00 00",
        )
        for (phone in phones) for (label in listOf("", "tel. ", "Telefon: ", "kom.")) {
            assertEquals(phone, listOf("Bilet dla Jana"), itemsOf("Bilet dla Jana $label$phone"))
            assertEquals(phone, "Jan Zmyślony", payeeOf("Jan Zmyślony $label$phone"))
        }
        assertEquals("Jan Zmyślony", payeeOf("Jan Zmyślony e-mail: jan@poczta.example"))
        assertNull(read(payUNotice("45,00", "jan@poczta.example", TODAY)))
        assertEquals(listOf("Bilet dla Jana"), itemsOf("Bilet dla Jana ul. Wymyślona 5/3 00-000 Nigdzie"))
        assertEquals(listOf("Bilet dla Jana"), itemsOf("Bilet dla Jana, 00-000 Nigdzie"))
        assertEquals(emptyList<String>(), itemsOf("2026/123"))
        assertEquals(200, itemsOf("a".repeat(5_000)).single().length)
        for (shop in listOf("5.10.15.", "4F", "Sklep 24/7", "Apteka 2000 (1) Sp. z o.o.", "ABC-1 S.A.", "Telefony Nowak", "Mail Boxes", "Tel-Kom Sp. z o.o.", "Kino 12-34-56")) {
            assertEquals(shop, payeeOf(shop))
        }
        val seller = basket("Jan Zmyślony tel. 500 000 000", "45.00", "Mydło 5900000000000")
        assertEquals("Jan Zmyślony" to "Mydło 5900000000000", read(allegroEmail("45.00", seller, day = TODAY))!!.sellers.single().run { name to items.single().name })
    }

    // ---- What the tests need

    private fun seller(name: String, amount: String, vararg items: Item) = Seller(name, amount.toBigDecimal(), items.asList())

    private fun notice(amount: String, payee: String, description: String?) =
        PaymentEmail(amount.toBigDecimal(), listOf(seller(payee, amount, *listOfNotNull(description?.let { Item(it) }).toTypedArray())))

    private fun readerOf(domain: String) = SENDERS.single { it.domain == domain }

    private fun read(email: FakeEmail) = SENDERS.single { email.toEmail().claimsToBeFrom(it.domain) }.read(email.toEmail())

    private fun read(domain: String, lines: String) =
        read(FakeEmail("a@$domain", lines.trimIndent().lines().joinToString("") { "<tr><td>$it</td></tr>" }, TODAY))
}
