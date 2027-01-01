package io.github.filipbe.besave.orders

import io.github.filipbe.besave.FakeGmail
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.transactions.Direction
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val PAID_ON: LocalDate = TODAY.minusDays(2)

/** Noon in Poland on the day of a payment. */
private val NOW: Instant = PAID_ON.atTime(12, 0).atZone(POLAND).toInstant()

/** Which emails BeSave takes for which payments, in made-up mailboxes. */
class OrderSearchTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val mine by lazy { User() }
    private val theirs by lazy { User() }

    @After
    fun close() = listOf(mine, theirs).forEach { it.gmail.close() }

    /** A phone with its own mailbox. */
    private inner class User {
        val gmail = FakeGmail()
        val files: File = folder.newFolder()
        val phone = PhoneLedger(files)
        private val mailbox = gmail.on(files).also { runBlocking { it.connect() } }
        var search = OrderSearch(files, phone, mailbox)

        fun imports(vararg payments: BankTransaction) = phone.add(ledgerWith(payments.asList()))

        suspend fun look(now: Instant = NOW, again: Boolean = true) = search.run(now, again)

        fun startAgain() {
            search = OrderSearch(files, phone, mailbox).also { it.open() }
        }

        /** Who got a payment, as its Order says. */
        fun sellersOf(payment: BankTransaction) = phone.ledger.orders[payment.id]?.sellers?.map { it.name }

        suspend fun offers(payment: BankTransaction) = search.emailsAbout(payment).toList()

        suspend fun orderOffers(payment: BankTransaction) = offers(payment).filterIsInstance<FoundEmail.OfPayment>()
    }

    // ---- Without a doubt

    // @id:orders/finding-orders/payment-notice
    @Test
    fun `finds the Payment Notice of each service`() = runTest {
        val payment = bankTransaction("45.00", "WWW.PAYU.PL PAYU*KINO")
        mine.imports(payment, bankTransaction("46.00", "PayU"))
        mine.gmail.emails += payUNotice("45,00", "Kino Muza", PAID_ON)
        mine.look()

        assertEquals(listOf("Kino Muza"), mine.sellersOf(payment))
        assertEquals("Kino Muza", mine.phone.ledger.findReviews().joint.single().name)
        assertEquals(1, mine.phone.ledger.orders.size)
    }

    // @id:orders/finding-orders/payment-notice
    @Test
    fun `saves a payment through PayU at a known Merchant`() = runTest {
        mine.phone.add(starterLedger.addMerchant(listOf("Kino Muza"), "Kino Muza", "wyjscia", "Anna", NOW))
        val payment = bankTransaction("45.00", "PayU")
        mine.imports(payment)
        mine.gmail.emails += payUNotice("45,00", "KINO MUZA", PAID_ON)
        mine.look()
        assertEquals("Kino Muza" to "wyjscia", mine.phone.ledger.expenses.getValue(payment.id).run { merchant to categoryId })
    }

    // @id:orders/finding-orders/notice-names-allegro
    @Test
    fun `goes on from a notice for Allegro to its own email`() = runTest {
        val payment = bankTransaction("89.99", "PayU")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("89.99", basket("Zdrowa Spiżarnia", "89.99", "Kasza"), day = PAID_ON)
        mine.gmail.emails += payUNotice("89,99", "Allegro sp. z o.o.", PAID_ON)
        mine.look()

        assertEquals(listOf("Zdrowa Spiżarnia"), mine.sellersOf(payment))
        assertEquals("Kasza", mine.phone.ledger.orders.getValue(payment.id).sellers.single().items.single().name)
        assertEquals(2, mine.phone.ledger.orders.getValue(payment.id).sources.size)
    }

    @Test
    fun `finds an email from three days before to one day after, and no other`() = runTest {
        for ((days, isFound) in mapOf(-4L to false, -3L to true, 1L to true, 2L to false)) {
            val payment = bankTransaction("${20 + days}.00", "Allegro")
            mine.imports(payment)
            mine.gmail.emails += allegroEmail("${20 + days}.00", basket("Mydlarnia", "${20 + days}.00"), day = PAID_ON.plusDays(days))
            mine.look()
            assertEquals("$days", isFound, payment.id in mine.phone.ledger.orders)
        }
    }

    @Test
    fun `counts emails that say the same as one, and leaves out what is about another amount`() = runTest {
        val payment = bankTransaction("20.00", "Allegro")
        mine.imports(payment)
        val email = allegroEmail("20.00", basket("Mydlarnia", "20.00"), day = PAID_ON)
        mine.gmail.emails += email
        mine.gmail.emails += email.copy(messageId = "<reminder>")
        // A product costs as much there.
        mine.gmail.emails += allegroEmail("50.00", basket("Inna", "20.00"), basket("Druga", "30.00"), day = PAID_ON)
        mine.look()
        assertEquals(listOf("Mydlarnia"), mine.sellersOf(payment))
    }

    // @id:orders/finding-orders/refund-notice
    @Test
    fun `finds PayU's email about money back, also an older one`() = runTest {
        val money = bankTransaction("80.00", "PayU", Direction.In)
        val payment = bankTransaction("80.00", "PayU")
        mine.imports(money, payment)
        mine.gmail.emails += payURefundNotice("80,00", "200,00", LocalDate.parse("2026-05-05"), day = PAID_ON.minusDays(14))
        mine.gmail.emails += payUNotice("80,00", "Kino Muza", PAID_ON)
        mine.look()

        assertEquals(OriginalPayment("200.00".toBigDecimal(), LocalDate.parse("2026-05-05")), mine.phone.ledger.orders.getValue(money.id).refundOf)
        assertEquals(listOf("Kino Muza"), mine.sellersOf(payment))
    }

    // ---- In doubt

    // @id:orders/finding-orders/ambiguous
    @Test
    fun `leaves two payments of the same amount to the User`() = runTest {
        val payments = List(2) { bankTransaction("50.00", "Allegro") }
        mine.phone.add(starterLedger.addMerchant(listOf("Mydlarnia"), "Mydlarnia", "kosmetyki", "Anna", NOW))
        mine.phone.add(starterLedger.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", "zakupy-spozywcze", "Anna", NOW))
        mine.imports(*payments.toTypedArray())
        for (seller in listOf("Mydlarnia", "Zdrowa Spiżarnia")) mine.gmail.emails += allegroEmail("50.00", basket(seller, "50.00"), day = PAID_ON)
        mine.look()

        assertTrue(mine.phone.ledger.orders.isEmpty())
        assertEquals(payments.toSet(), mine.phone.ledger.toReview.values.toSet())
        for (payment in payments) assertEquals(listOf("Mydlarnia", "Zdrowa Spiżarnia"), mine.orderOffers(payment).map { it.order.sellers.single().name })

        mine.pick(mine.orderOffers(payments[0]).first(), payments[0])
        assertEquals("kosmetyki", mine.phone.ledger.expenses.getValue(payments[0].id).categoryId)
        assertEquals("Zdrowa Spiżarnia", mine.orderOffers(payments[1]).single().order.sellers.single().name)
    }

    @Test
    fun `does not guess when one email fits two payments, also if one of them is decided, nameless, through PayU or at the seller`() = runTest {
        val others = listOf(
            bankTransaction("50.00", "Allegro", day = PAID_ON.minusDays(1)),
            bankTransaction("50.00", "PayU"),
            bankTransaction("50.00", day = PAID_ON.plusDays(3)),
            bankTransaction("50.00", "MYDLARNIA WARSZAWA"),
        )
        for (other in others) for (isDecided in listOf(false, true)) {
            val user = User()
            val payment = bankTransaction("50.00", "Allegro")
            user.imports(payment, other)
            if (isDecided) user.phone.change { it.decide(other, expense("50.00"), NOW) }
            user.gmail.emails += allegroEmail("50.00", basket("Mydlarnia", "50.00"), day = PAID_ON)
            user.look()
            assertNull(user.sellersOf(payment))
            assertEquals(1, user.orderOffers(payment).size)
            user.gmail.close()
        }
        // These cannot be about the same email.
        val clear = listOf(
            bankTransaction("50.00", "Allegro", day = PAID_ON.minusDays(2)), bankTransaction("50.00", "Tpay sklep", Direction.In),
            bankTransaction("50.00", "Kino Muza"), bankTransaction("50.01", "Allegro"), bankTransaction("50.00", "Allegro", currency = "EUR"),
        )
        val payment = bankTransaction("50.00", "Allegro")
        mine.imports(payment, *clear.toTypedArray())
        mine.gmail.emails += allegroEmail("50.00", basket("Mydlarnia", "50.00"), day = PAID_ON)
        mine.look()
        assertEquals(listOf("Mydlarnia"), mine.sellersOf(payment))
    }

    @Test
    fun `knows that a payment through PayU did not go to Allegro once its notice says so`() = runTest {
        val (allegro, payU) = bankTransaction("50.00", "Allegro") to bankTransaction("50.00", "PayU")
        mine.imports(allegro, payU)
        mine.gmail.emails += allegroEmail("50.00", basket("Mydlarnia", "50.00"), day = PAID_ON)
        mine.gmail.emails += payUNotice("50,00", "Kino Muza", PAID_ON)
        mine.look()
        assertEquals(listOf("Mydlarnia") to listOf("Kino Muza"), mine.sellersOf(allegro) to mine.sellersOf(payU))
    }

    @Test
    fun `never takes an email twice`() = runTest {
        val (first, second) = bankTransaction("50.00", "Allegro") to bankTransaction("50.00", "Allegro", day = PAID_ON.plusDays(1))
        mine.gmail.emails += allegroEmail("50.00", basket("Mydlarnia", "50.00"), day = PAID_ON)
        mine.imports(first)
        mine.look()
        mine.imports(second)
        mine.look(NOW.plusSeconds(1))
        assertEquals(listOf("Mydlarnia") to null, mine.sellersOf(first) to mine.sellersOf(second))
        assertTrue(mine.offers(second).isEmpty())
    }

    @Test
    fun `does not give a copy of a used notice to the next payment, whenever the copy came`() = runTest {
        for (isLate in listOf(false, true)) for (isPicked in listOf(false, true)) {
            val user = User()
            val (first, second) = bankTransaction("45.00", if (isPicked) "" else "PayU") to bankTransaction("45.00", "PayU", day = PAID_ON.plusDays(1))
            val notice = payUNotice("45,00", "Kino Muza", PAID_ON)
            val copy = notice.copy(messageId = "<copy>")
            user.gmail.emails += notice
            if (!isLate) user.gmail.emails += copy
            user.imports(first)
            user.look()
            if (isPicked) user.pick(user.orderOffers(first).first(), first)
            assertEquals(listOf("Kino Muza"), user.sellersOf(first))

            if (isLate) user.gmail.emails += copy
            user.imports(second)
            user.look(NOW.plusSeconds(1))
            assertNull(user.sellersOf(second))
            user.gmail.close()
        }
    }

    // @id:orders/finding-orders/nameless-payment
    @Test
    fun `only offers an Order for a payment without a name`() = runTest {
        val payment = bankTransaction("89.99")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("89.99", basket("Mydlarnia", "89.99"), day = PAID_ON)
        mine.look()
        assertTrue(mine.phone.ledger.orders.isEmpty())
        assertTrue(mine.gmail.read.isEmpty()) // Only what a User looks at.

        mine.pick(mine.orderOffers(payment).single(), payment)
        assertEquals(listOf("Mydlarnia"), mine.sellersOf(payment))
        assertEquals("Mydlarnia", mine.phone.ledger.findReviews().joint.single().name)
    }

    @Test
    fun `saves nothing about a payment that a User decided during the search`() = runTest {
        val payment = bankTransaction("50.00", "Allegro")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("50.00", basket("Mydlarnia", "50.00"), day = PAID_ON)
        mine.gmail.onRead = { mine.phone.change { it.decide(payment, expense("50.00", categoryId = "prezenty"), NOW) } }
        mine.look()
        assertTrue(mine.phone.ledger.orders.isEmpty())
        assertEquals("prezenty", mine.phone.ledger.expenses.getValue(payment.id).categoryId)
    }

    // ---- Who wrote it

    // @id:orders/finding-orders/not-from-allegro
    @Test
    fun `leaves out what only claims to be from Allegro`() = runTest {
        val payment = bankTransaction("89.99", "Allegro")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("89.99", basket("Oszust", "89.99"), day = PAID_ON).copy(signedBy = null)
        mine.gmail.emails += allegroEmail("89.99", basket("Oszust", "89.99"), day = PAID_ON, from = "Allegro <a@allegro.pl.example.com>")
        mine.look()
        assertTrue(mine.phone.ledger.orders.isEmpty())
        assertEquals(0, mine.search.unreadable)
        // The second one is from someone else, and only shown as such.
        assertEquals(listOf("Allegro <a@allegro.pl.example.com>"), mine.offers(payment).map { (it as FoundEmail.OfShop).from })
    }

    // @id:orders/finding-orders/unreadable-email
    @Test
    fun `notices an email that it does not understand, until its payment is decided`() = runTest {
        val payment = bankTransaction("89.99", "Allegro")
        mine.imports(payment)
        mine.gmail.emails += FakeEmail("Allegro <a@allegro.pl>", "<p>Nowy wygląd</p><p>89,99 zł</p>", PAID_ON)
        mine.look()
        assertEquals(1, mine.search.unreadable)
        assertEquals("Nowy wygląd\n89,99 zł", (mine.offers(payment).single() as FoundEmail.OfShop).text)
        mine.startAgain()
        assertEquals(1, mine.search.unreadable)

        mine.phone.change { it.decide(payment, expense("89.99"), NOW) }
        assertEquals(0, mine.search.unreadable)

        // Another one of the same payment, such as about its delivery, does not matter.
        val next = bankTransaction("20.00", "Allegro")
        mine.imports(next)
        mine.gmail.emails += FakeEmail("Allegro <a@allegro.pl>", "<p>Paczka w drodze</p><p>20,00 zł</p>", PAID_ON)
        mine.gmail.emails += allegroEmail("20.00", basket("Mydlarnia", "20.00"), day = PAID_ON)
        mine.look()
        assertEquals(listOf("Mydlarnia") to 0, mine.sellersOf(next) to mine.search.unreadable)
    }

    // ---- Shops

    // @id:orders/finding-orders/shop-email
    @Test
    fun `keeps the email of a shop on this phone`() = runTest {
        val payment = bankTransaction("129.00", "PayU")
        mine.imports(payment)
        mine.gmail.emails += payUNotice("129,00", "ABC SP. Z O.O.", PAID_ON)
        mine.gmail.emails += shopEmail("129,00", "Buty trekkingowe", PAID_ON.plusDays(14))
        mine.look()

        val email = mine.offers(payment).single() as FoundEmail.OfShop
        assertEquals("Dziękujemy\nButy trekkingowe\nRazem: 129,00 zł", email.text)
        assertEquals("Buty i spółka <sklep@buty.example>" to "Twoje zamówienie", email.from to email.subject)
        val saved = mine.files.walk().filter { it.isFile }.joinToString { it.readText() }
        assertTrue("ABC SP. Z O.O." in saved)
        for (text in listOf("Buty", "sklep@buty.example", "Twoje zamówienie", "noreply")) assertFalse(text, text in saved)
    }

    @Test
    fun `shows the products that a shop lists for programs`() = runTest {
        val payment = bankTransaction("20.00", "Mydlarnia")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("20.00", basket("Mydlarnia", "20.00", "Mydło"), day = PAID_ON, from = "a@mydlarnia.example")
        mine.look()
        assertEquals(listOf("Mydło"), (mine.offers(payment).single() as FoundEmail.OfShop).items.map { it.name })
    }

    @Test
    fun `looks among the emails of all senders only if nothing else says what was bought`() = runTest {
        mine.phone.add(starterLedger.addMerchant(listOf("Kino Muza"), "Kino Muza", "wyjscia", "Anna", NOW))
        val payments = mapOf(
            bankTransaction("1.00", "Nowy sklep") to true,
            bankTransaction("2.00", "OLX") to true,
            bankTransaction("3.00") to true,
            bankTransaction("4.00", "Allegro") to false, // Its email says it.
            bankTransaction("5.00", "Kino Muza", Direction.In) to false,
            bankTransaction("6.00", "Nowy sklep", currency = "EUR") to false,
        )
        mine.imports(*payments.keys.toTypedArray())
        mine.gmail.emails += allegroEmail("4.00", basket("Mydlarnia", "4.00"), day = PAID_ON)
        mine.look()
        for ((payment, isLookedFor) in payments) {
            assertEquals(payment.name, isLookedFor, mine.gmail.searches.any { "from:" !in it && "\"${payment.amount}\"" in it })
        }
    }

    // ---- When

    @Test
    fun `looks again until the last day is over, and then never`() = runTest {
        val payment = bankTransaction("20.00", "Nowy sklep")
        mine.imports(payment)
        fun searches() = mine.gmail.searches.size.also { mine.gmail.searches.clear() }
        mine.look()
        assertEquals(1, searches())
        mine.look(NOW.plusSeconds(60), again = false)
        assertEquals(0, searches())
        mine.look(NOW.plusSeconds(60))
        assertEquals(1, searches())
        mine.startAgain()
        mine.look(NOW + Duration.ofHours(7), again = false)
        assertEquals(1, searches())
        mine.look(NOW) // The clock was set back.
        assertEquals(1, searches())
        mine.look(NOW + Duration.ofDays(14))
        assertEquals(1, searches())
        mine.look(NOW + Duration.ofDays(15))
        assertEquals(1, searches())
        mine.look(NOW + Duration.ofDays(99))
        assertEquals(0, searches())
    }

    @Test
    fun `finds what an old payment was for`() = runTest {
        val payment = bankTransaction("20.00", "Allegro")
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("20.00", basket("Mydlarnia", "20.00"), day = PAID_ON)
        mine.look(NOW + Duration.ofDays(300))
        assertEquals(listOf("Mydlarnia"), mine.sellersOf(payment))
    }

    @Test
    fun `reading twice adds nothing`() = runTest {
        mine.imports(bankTransaction("20.00", "Allegro"))
        mine.gmail.emails += allegroEmail("20.00", basket("Mydlarnia", "20.00"), day = PAID_ON)
        mine.look()
        val ledger = mine.phone.ledger
        mine.look(NOW + Duration.ofDays(1))
        mine.search.clear()
        mine.look(NOW + Duration.ofDays(1))
        assertEquals(ledger, mine.phone.ledger)
    }

    // ---- Two mailboxes

    // @id:orders/finding-orders/emails-in-two-mailboxes
    @Test
    fun `completes an Order from the mailboxes of two Users, whoever looks first`() = runTest {
        for (mineFirst in listOf(true, false)) {
            val (mine, theirs) = User() to User()
            val payment = bankTransaction("89.99", "PayU")
            mine.imports(payment)
            mine.gmail.emails += payUNotice("89,99", "Allegro sp. z o.o.", PAID_ON)
            theirs.gmail.emails += allegroEmail("89.99", basket("Mydlarnia", "89.99", "Mydło"), day = PAID_ON)
            val remote = LocalFolder(folder.newFolder())
            val order = if (mineFirst) listOf(mine, theirs) else listOf(theirs, mine)
            sync(mine.phone, remote)
            for (hour in 0L..1) for (user in order) {
                sync(user.phone, remote)
                user.look(NOW + Duration.ofHours(hour))
                sync(user.phone, remote)
            }
            sync(order[0].phone, remote)
            for (user in order) assertEquals(listOf("Mydlarnia"), user.sellersOf(payment))
            for (user in order) user.gmail.close()
        }
    }

    @Test
    fun `keeps the first Order that another phone has found`() = runTest {
        val payment = bankTransaction("20.00", "Allegro")
        val remote = LocalFolder(folder.newFolder())
        mine.imports(payment)
        mine.gmail.emails += allegroEmail("20.00", basket("Mydlarnia", "20.00"), day = PAID_ON)
        theirs.gmail.emails += allegroEmail("20.00", basket("Zdrowa Spiżarnia", "20.00"), day = PAID_ON)
        mine.look()
        sync(mine.phone, remote)
        sync(theirs.phone, remote)
        theirs.look()
        assertEquals(listOf("Mydlarnia"), theirs.sellersOf(payment))
    }

    private fun User.pick(email: FoundEmail.OfPayment, payment: BankTransaction) =
        phone.change { ledger: Ledger -> ledgerWith(listOf(ledger.orderFrom(email.order, setOf(email.source), payment, "Anna", NOW))) }
}
