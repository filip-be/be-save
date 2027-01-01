package io.github.filipbe.besave

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.Basket
import io.github.filipbe.besave.orders.FakeEmail
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.orders.allegroEmail
import io.github.filipbe.besave.orders.basket
import io.github.filipbe.besave.orders.payUNotice
import io.github.filipbe.besave.orders.payURefundNotice
import io.github.filipbe.besave.orders.shopEmail
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.format
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What Users see of Orders, with a made-up mailbox. */
@Config(qualifiers = "w411dp-h3000dp")
class OrdersAppTest : WholeAppTest() {
    private val paidOn: LocalDate = today.minusDays(2)

    // @id:orders/finding-orders/known-seller
    // @id:orders/finding-orders/another-user-sees-it
    @Test
    fun `saves a payment to a known seller, for every User`() {
        otherUserAdds(starterLedger.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", "zakupy-spozywcze", "Ben", NOON))
        otherUserAdds(payment("89.99", "Allegro"))
        gmail.emails += allegroEmail("89.99", Basket("Zdrowa Spiżarnia", "89.99", listOf(Triple("Kasza gryczana", 3, "30.00"))), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("89.99 PLN")
        see("Zakupy spożywcze")
        see("3 × Kasza gryczana")
        assertEquals("Zdrowa Spiżarnia", expensesOnOtherPhone().single().merchant)
        assertEquals("Kasza gryczana", ledgerOnOtherPhone().orders.values.single().sellers.single().items.single().name)
    }

    // @id:orders/finding-orders/new-seller
    @Test
    fun `shows what was bought with each payment to a new seller`() {
        otherUserAdds(payment("20.00", "Allegro"), payment("30.00", "Allegro"))
        gmail.emails += allegroEmail("20.00", basket("Zdrowa Spiżarnia", "20.00", "Kasza"), day = paidOn)
        gmail.emails += allegroEmail("30.00", basket("Zdrowa Spiżarnia", "30.00", "Ryż"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("Zdrowa Spiżarnia")
        see("Kasza")
        see("Ryż")
        pickCategory("Zakupy spożywcze")
        tap("Save")
        assertEquals(List(2) { "Zdrowa Spiżarnia" to "zakupy-spozywcze" }, expensesOnOtherPhone().map { it.merchant to it.categoryId })
    }

    @Test
    fun `shows what was bought however the emails spell the seller`() {
        otherUserAdds(payment("20.00", "PayU"), payment("30.00", "Allegro"))
        gmail.emails += payUNotice("20,00", "MYDLARNIA", paidOn, description = "Szampon")
        gmail.emails += allegroEmail("30.00", basket("Mydlarnia", "30.00", "Mydło"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("2 Bank Transactions · ${paidOn.format()}")
        see("Szampon")
        see("Mydło")
    }

    // @id:orders/finding-orders/several-sellers
    @Test
    fun `reviews one seller of a shared payment`() {
        otherUserAdds(starterLedger.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", "zakupy-spozywcze", "Ben", NOON))
        otherUserAdds(payment("100.00", "Allegro"))
        gmail.emails += allegroEmail("100.00", basket("Mydlarnia", "60.00", "Mydło"), basket("Zdrowa Spiżarnia", "40.00", "Kasza"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        see("60.00 PLN")
        tap("Mydlarnia")
        see("Mydło")
        screen.onNodeWithText("Kasza").assertDoesNotExist()
        // One that is opened shows and decides all of it.
        tap("60.00 PLN")
        see("Kasza")
        see("Part 2 in PLN")
        goBack()

        pickCategory("Kosmetyki")
        tap("Save")
        assertEquals(listOf("60.00" to "kosmetyki", "40.00" to "zakupy-spozywcze"), expensesOnOtherPhone().single().parts.map { "${it.amountPLN}" to it.categoryId })
    }

    // @id:transactions/splitting/category-of-a-part
    @Test
    fun `gives the Part of a known seller the Category of another Merchant that the User picks`() {
        otherUserAdds(starterLedger.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", "zakupy-spozywcze", "Ben", NOON))
        otherUserAdds(starterLedger.addMerchant(listOf("Apteka"), "Apteka", "leki", "Ben", NOON))
        otherUserAdds(payment("100.00", "Allegro"))
        gmail.emails += allegroEmail("100.00", basket("Mydlarnia", "60.00"), basket("Zdrowa Spiżarnia", "40.00"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("Mydlarnia")
        tap("60.00 PLN")
        see("Category: Zakupy spożywcze")
        tap("Merchant: Zdrowa Spiżarnia")
        tap("Apteka")
        see("Category: Leki")
    }

    @Test
    fun `offers no exception for a seller who shares a payment`() {
        otherUserAdds(starterLedger.addMerchant(listOf("Mydlarnia"), "Mydlarnia", "kosmetyki", "Ben", NOON))
        otherUserAdds(payment("100.00", "Allegro"))
        gmail.emails += allegroEmail("100.00", basket("Mydlarnia Sp. z o.o.", "60.00"), basket("Zdrowa Spiżarnia", "40.00"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("Mydlarnia Sp. z o.o.")
        tap("Mydlarnia")
        tap("Category: Kosmetyki")
        tap("Prezenty")
        tap("Save")
        see("From now on?")
        screen.onNodeWithText("Only this one").assertDoesNotExist()
        tap("From now on")
        assertEquals("prezenty", ledgerOnOtherPhone().merchantVersions.maxBy { it.savedAt }.categoryId)
        assertTrue(expensesOnOtherPhone().isEmpty())
    }

    // @id:orders/finding-orders/shop-email
    @Test
    fun `shows the email of a shop to nobody else`() {
        otherUserAdds(payment("129.00", "PayU"))
        gmail.emails += payUNotice("129,00", "ABC SP. Z O.O.", paidOn)
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", paidOn)
        openWithGmail()

        tap("Transactions")
        tap("ABC SP. Z O.O.")
        tap("129.00 PLN")
        see("Email from Buty i spółka <sklep@buty.example>")
        tap("Twoje zamówienie")
        see("Buty trekkingowe")

        val others = ledgerOnOtherPhone()
        assertEquals("ABC SP. Z O.O.", others.orders.values.single().sellers.single().name)
        assertFalse("Buty" in others.toString())
    }

    // @id:orders/finding-orders/names-only-the-item
    @Test
    fun `shows the item that was bought on OLX`() {
        otherUserAdds(payment("300.00", "PayU"))
        gmail.emails += payUNotice("300,00", "GRUPA OLX SP. Z O.O.", paidOn, description = "Rower dziecięcy")
        openWithGmail()

        tap("Transactions")
        tap("GRUPA OLX SP. Z O.O.")
        see("Rower dziecięcy")
        pickCategory("Prezenty")
        tap("Save")
        assertEquals("prezenty", expensesOnOtherPhone().single().categoryId)
    }

    // @id:orders/finding-orders/ambiguous
    @Test
    fun `lets the User pick the right one of two emails`() {
        otherUserAdds(starterLedger.addMerchant(listOf("Mydlarnia"), "Mydlarnia", "kosmetyki", "Ben", NOON))
        otherUserAdds(starterLedger.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", "zakupy-spozywcze", "Ben", NOON))
        otherUserAdds(payment("50.00", "Allegro"), payment("50.00", "Allegro"))
        for (seller in listOf("Mydlarnia", "Zdrowa Spiżarnia")) gmail.emails += allegroEmail("50.00", basket(seller, "50.00"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        see("To review (2)")
        tap("Allegro")
        see("Rzecz od Mydlarnia")
        see("Rzecz od Zdrowa Spiżarnia")
        screen.onAllNodesWithText("Yes, it was")[1].performScrollTo().performClick()
        assertEquals("Zdrowa Spiżarnia", expensesOnOtherPhone().single().merchant)

        see("To review (1)")
        tap("Allegro")
        see("Rzecz od Mydlarnia")
        screen.onNodeWithText("Rzecz od Zdrowa Spiżarnia").assertDoesNotExist()
    }

    // @id:orders/finding-orders/nameless-payment
    @Test
    fun `asks whether a payment without a name was for an Order`() {
        otherUserAdds(payment("89.99", ""))
        gmail.emails += allegroEmail("89.99", basket("Mydlarnia", "89.99", "Mydło"), day = paidOn)
        openWithGmail()

        tap("Transactions")
        tap("No name")
        see("Was it for this? An email from Allegro of ${paidOn.format()} says:")
        assertTrue(ledgerOnOtherPhone().orders.isEmpty())
        tap("Yes, it was")

        pickCategory("Kosmetyki")
        tap("Save")
        assertEquals("Mydlarnia" to "kosmetyki", expensesOnOtherPhone().single().run { merchant to categoryId })
    }

    // @id:orders/finding-orders/refund-notice
    @Test
    fun `suggests the Refund that PayU writes about, to every User`() {
        val (third, fifth) = listOf(9L, 7L).map { expense("200.00", today.minusDays(it), by = "Ben").copy(merchant = "Zalando") }
        otherUserAdds(third, fifth, payment("80.00", "PayU", Direction.In))
        gmail.emails += payURefundNotice("80,00", "200,00", fifth.date, day = today.minusDays(3))
        openWithGmail()

        tap("Transactions")
        tap("PayU")
        see("Money back from a payment of 200.00 PLN on ${fifth.date.format()}")
        see("Ubrania i obuwie")
        assertTrue(refundsOnOtherPhone().isEmpty())
        assertEquals(1, ledgerOnOtherPhone().orders.size)

        tap("Save")
        assertEquals(fifth.id to "80.00", refundsOnOtherPhone().single().run { expenseId to "$amountPLN" })
    }

    // @id:orders/finding-orders/each-users-mailbox
    @Test
    fun `finds the payments of each User in their own mailbox`() {
        val (mine, theirs) = payment("45.00", "PayU") to payment("70.00", "PayU")
        otherUserAdds(mine, theirs)
        gmail.emails += payUNotice("45,00", "Kino Muza", paidOn)
        openWithGmail()

        val theirGmail = FakeGmail()
        theirGmail.emails += payUNotice("70,00", "Teatr", paidOn)
        val theirFolder = folder.newFolder()
        val theirPhone = PhoneLedger(theirFolder)
        runBlocking {
            val mailbox = theirGmail.on(theirFolder).also { it.connect() }
            sync(theirPhone, remote)
            OrderSearch(theirFolder, theirPhone, mailbox).run(Instant.now(), again = true)
            sync(theirPhone, remote)
        }
        theirGmail.close()

        openAgain()
        tap("Transactions")
        see("Kino Muza")
        see("Teatr")
        assertEquals(setOf(mine.id, theirs.id), theirPhone.ledger.orders.keys)
    }

    // @id:orders/finding-orders/permission-ended
    @Test
    fun `asks for the permission again, and finds what it missed`() {
        openWithGmail()
        gmail.allowed = false
        otherUserAdds(payment("45.00", "PayU"))
        gmail.emails += payUNotice("45,00", "Kino Muza", paidOn)
        openAgain()

        see("Google has ended the permission to read your Gmail.")
        tap("Transactions")
        see("PayU") // The rest works as usual.
        tap("Allow again")
        see("Kino Muza")
        screen.onNodeWithText("Google has ended the permission to read your Gmail.").assertDoesNotExist()
    }

    // @id:orders/finding-orders/unreadable-email
    @Test
    fun `says that it does not understand an email`() {
        otherUserAdds(payment("89.99", "Allegro"))
        gmail.emails += FakeEmail("Allegro <a@allegro.pl>", "<p>Nowy wygląd: 89,99 zł</p>", paidOn, subject = "Zapłacono")
        openWithGmail()

        see("BeSave does not understand an email from Allegro or a Payment Service. Its payment waits for a Review, where you can read it.")
        tap("Transactions")
        tap("Allegro")
        tap("Zapłacono")
        see("Nowy wygląd: 89,99 zł")
        assertTrue(ledgerOnOtherPhone().orders.isEmpty())
    }

    // @id:orders/finding-orders/disconnects
    @Test
    fun `reads nothing more after it was disconnected, and keeps the Orders`() {
        otherUserAdds(payment("45.00", "PayU"), payment("7.00", "Nowy sklep"))
        gmail.emails += payUNotice("45,00", "Kino Muza", paidOn)
        gmail.emails += shopEmail("7,00", "Buty", paidOn)
        openWithGmail()
        assertTrue(phoneFolder.resolve("gmail-searches.json").exists())
        openSettings()
        tap("Disconnect Gmail")
        goBack()

        assertFalse(phoneFolder.resolve("gmail-searches.json").exists())
        gmail.searches.clear()
        gmail.read.clear()
        openAgain()
        tap("Transactions")
        tap("Nowy sklep")
        tap("7.00 PLN")
        screen.onNodeWithText("Twoje zamówienie").assertDoesNotExist()
        assertTrue(gmail.searches.isEmpty() && gmail.read.isEmpty())
        assertEquals(1, ledgerOnOtherPhone().orders.size)
    }

    @Test
    fun `forgets the mailbox when the User signs out`() {
        otherUserAdds(payment("7.00", "Nowy sklep"))
        openWithGmail()
        assertTrue(phoneFolder.resolve("gmail-searches.json").exists())
        signOut()
        tap("Sign out")
        assertFalse(phoneFolder.resolve("gmail-searches.json").exists())
    }

    @Test
    fun `says why it cannot search`() {
        otherUserAdds(payment("45.00", "PayU"))
        openWithGmail()
        gmail.requestsUntilRefusal = 0
        phoneFolder.resolve("gmail-searches.json").delete()
        openAgain()
        screen.onNodeWithText("BeSave could not search your Gmail: Gmail answered 403 accessNotConfigured").assertIsDisplayed()
    }

    private fun openWithGmail() {
        open()
        openSettings()
        tap("Connect Gmail")
        see("Your Gmail is connected.")
        goBack()
    }

    private fun payment(amount: String, name: String, direction: Direction = Direction.Out) = bankTransaction(amount, name, direction, day = paidOn)
}
