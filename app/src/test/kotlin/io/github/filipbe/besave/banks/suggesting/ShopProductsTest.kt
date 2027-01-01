package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.FakeGmail
import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.dismiss
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.orders.FakeEmail
import io.github.filipbe.besave.orders.FoundEmail
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.orders.orderWith
import io.github.filipbe.besave.orders.payUNotice
import io.github.filipbe.besave.orders.saysWhatWasBought
import io.github.filipbe.besave.orders.shopEmail
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** What the emails of shops say, with a made-up mailbox and a stand-in for the model. */
class ShopProductsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val phoneFolder by lazy { folder.newFolder() }
    private val phone by lazy { PhoneLedger(phoneFolder) }
    private val gmail = FakeGmail()
    private val mailbox by lazy { gmail.on(phoneFolder) }
    private val search by lazy { OrderSearch(phoneFolder, phone, mailbox) }
    private val products by lazy { ShopProducts(phoneFolder, phone, search, model) }
    private val paidOn = TODAY.minusDays(2)
    private var now = NOON
    private val model = FakeModel().apply {
        knows("buty" to "Ubrania i obuwie", "abc" to "Hobby")
        val knows = likely
        likely = { state, options -> if (state.startsWith("Wiersz")) mapOf(options.first { it.startsWith("Tak") } to if ("Buty" in state || "Sznur" in state) 0.9 else 0.1) else knows(state, options) }
    }

    @After
    fun stop() = gmail.close()

    // @id:banks/suggestions/shop-email
    @Test
    fun `goes by the products in the email of a shop, and is sure only if the name says the same`() = runTest {
        val abc = pay("129.00", "ABC SP. Z O.O.")
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", paidOn)
        val suggestions = work()

        assertEquals(mapOf(abc.id to listOf("Buty trekkingowe")), products.items().mapValues { (_, items) -> items.map { it.name } })
        assertEquals("Ubrania i obuwie" to false, suggestions.single().let { it.categories.first().name to it.isSure })
        assertTrue("Not in the Ledger", phone.ledger.orders.isEmpty())
        assertFalse(model.isLoaded)

        pay("50.00", "Buty Nowak")
        gmail.emails += shopEmail("50,00", "Buty zimowe", paidOn)
        assertEquals("Ubrania i obuwie" to true, work().first { it.waiting.name == "Buty Nowak" }.let { it.categories.first().name to it.isSure })

        val (asked, read) = model.asked.size to gmail.read.size
        work()
        assertEquals("Nothing is done twice", asked to read, model.asked.size to gmail.read.size)
        assertEquals("After the app was closed", 2, ShopProducts(phoneFolder, phone, search, model).also { it.open() }.items().size)
    }

    @Test
    fun `becomes part of the Ledger once the User keeps it, and keeps who got the money`() = runTest {
        val payment = pay("129.00", "PayU")
        gmail.emails += payUNotice("129,00", "ABC SP. Z O.O.", paidOn)
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", paidOn)
        val suggestion = work().single()
        assertEquals("ABC SP. Z O.O." to "Ubrania i obuwie", suggestion.waiting.name to suggestion.categories.first().name)
        assertFalse("Buty" in phone.ledger.toString())

        val email = search.emailsAbout(payment).filterIsInstance<FoundEmail.OfShop>().first()
        phone.change { ledgerWith(listOf(it.orderWith(products.productsIn(email, payment), email.source, payment, "Anna", now))) }
        val order = phone.ledger.orders.getValue(payment.id)
        assertEquals(Triple("ABC SP. Z O.O.", "129.00", listOf("Buty trekkingowe")), order.sellers.single().let { Triple(it.name, "${it.amountPLN}", it.items.map { item -> item.name }) })
        assertEquals("The notice and the email of the shop", 2, order.sources.size)
        assertEquals(suggestion.categories, work().single().categories)
    }

    @Test
    fun `uses none of several emails, and none that may be about a payment to someone else`() = runTest {
        pay("10.00", "Alfa")
        for (shoes in listOf("Buty", "Buty zimowe")) gmail.emails += shopEmail("10,00", shoes, paidOn)
        for (name in listOf("Barka", "Cukiernia")) pay("20.00", name)
        gmail.emails += shopEmail("20,00", "Buty", paidOn)
        pay("30.00", "Dywany")
        repeat(4) { gmail.emails += shopEmail("30,00", "Buty $it", paidOn) }
        work()

        assertTrue(products.items().isEmpty())
        assertEquals("Only those of Alfa", setOf(0, 1), gmail.read.toSet())
        assertTrue(model.asked.none { (state) -> state.startsWith("Wiersz") })
    }

    @Test
    fun `an email that arrives later makes it look again, and a payment that no longer waits is forgotten`() = runTest {
        val abc = pay("129.00", "ABC")
        gmail.emails += shopEmail("129,00", "Newsletter", paidOn)
        work()
        assertTrue(products.items().isEmpty())
        gmail.emails.clear()
        gmail.emails += FakeEmail("nobody@example.com", "nothing", paidOn)
        gmail.emails += shopEmail("129,00", "Buty", paidOn)
        work()
        assertEquals(setOf(abc.id), products.items().keys)
        gmail.emails += shopEmail("129,00", "Buty zimowe", paidOn, from = "Inny <inny@example.com>")
        work()
        assertTrue("Now there are two", products.items().isEmpty())

        phone.change { it.dismiss(abc, "Anna", now) }
        work()
        assertTrue(products.found.isEmpty())
        assertFalse(abc.id in File(phoneFolder, "shop-products.json").readText())
    }

    @Test
    fun `reads the emails of three payments to a shop at most, and those of one if it has products`() = runTest {
        for (amount in 11..15) {
            pay("$amount.00", "ABC")
            gmail.emails += shopEmail("$amount,00", "Dziękujemy", paidOn)
        }
        for (amount in 21..25) {
            pay("$amount.00", "Obuwie")
            gmail.emails += shopEmail("$amount,00", "Buty", paidOn)
        }
        work()
        assertEquals(3, gmail.read.count { it < 5 })
        assertEquals(1, gmail.read.count { it >= 5 })
    }

    @Test
    fun `goes on by the names if Gmail does not answer, and tries again the next time`() = runTest {
        pay("129.00", "ABC")
        gmail.emails += shopEmail("129,00", "Buty", paidOn)
        mailbox.connect()
        search.run(now, again = true)
        gmail.failure = NoConnectionException(Exception())
        assertEquals("Hobby" to true, suggest().single().let { it.categories.first().name to it.isSure })

        gmail.failure = null
        assertEquals("Ubrania i obuwie" to false, suggest().single().let { it.categories.first().name to it.isSure })
    }

    @Test
    fun `asks about few lines of a long email, and leaves out contacts`() = runTest {
        pay("129.00", "ABC")
        val lines = List(300) { "Sznurówki model$it, 1,00 zł" }
        gmail.emails += FakeEmail("Sklep <sklep@example.com>", "<p>Buty dla jan@example.com 129,00 zł</p>" + lines.joinToString("") { "<p>$it</p>" }, paidOn)
        work()
        assertEquals(40, model.asked.count { (state) -> state.startsWith("Wiersz") })
        assertEquals("Buty dla", products.items().values.single().first().name)
    }

    @Test
    fun `reads what an email lists for programs without the model`() = runTest {
        val payment = pay("129.00", "ABC")
        val data = """{"@type":"Order","seller":{"name":"ABC"},"price":"129.00","priceCurrency":"PLN","acceptedOffer":{"itemOffered":{"name":"Buty"},"price":"129.00","priceCurrency":"PLN"}}"""
        gmail.emails += FakeEmail("Sklep <sklep@example.com>", "<script type=\"application/ld+json\">$data</script><p>Razem 129,00 zł</p>", paidOn)
        work()
        assertTrue(model.asked.none { (state) -> state.startsWith("Wiersz") })

        val email = search.emailsAbout(payment).filterIsInstance<FoundEmail.OfShop>().first()
        phone.change { ledgerWith(listOf(it.orderWith(products.productsIn(email, payment), email.source, payment, "Anna", now))) }
        assertTrue(phone.ledger.orders.getValue(payment.id).saysWhatWasBought)
        assertTrue("Only the bank's name says so", work().single().waiting.isFromEmail)
    }

    private fun pay(amount: String, name: String): BankTransaction = bankTransaction(amount, name, day = paidOn).also { phone.add(ledgerWith(listOf(it))) }

    /** After an import: first the search, and then the model. */
    private suspend fun work(): List<Suggestion> {
        now = now.plusSeconds(60)
        if (mailbox.state == GmailState.NotConnected) mailbox.connect()
        search.run(now, again = true)
        return suggest()
    }

    private suspend fun suggest(): List<Suggestion> {
        val modelFile = ModelFile(File(phoneFolder, "model"), BASAL_MINI) { null }
        modelFile.file.parentFile!!.mkdirs()
        modelFile.file.writeText("A stand-in")
        modelFile.open()
        val suggesting = Suggesting(phoneFolder, phone, modelFile, model, products)
        suggesting.open()
        suggesting.run()
        return phone.ledger.findSuggestions(suggesting.answers, products.items()).values.toList()
    }
}
