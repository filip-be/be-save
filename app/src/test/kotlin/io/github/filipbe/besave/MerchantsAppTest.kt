package io.github.filipbe.besave

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.merchants.merchantNameOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.format
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Merchants as a User sees them. */
@Config(qualifiers = "w411dp-h3000dp")
class MerchantsAppTest : WholeAppTest() {

    // @id:merchants/managing-merchants/joins-a-similar-name
    @Test
    fun `asks whether a new name is a known Merchant`() {
        otherUserAdds(reviewed("Żabka", "zakupy-spozywcze"))
        otherUserAdds(bankTransaction("7.00", "ZABKA POLSKA", day = yesterday), bankTransaction("8.00", "ZABKA POLSKA", day = yesterday))
        open()

        tap("Transactions")
        tap("ZABKA POLSKA")
        see("Is “ZABKA POLSKA” one of these Merchants?")
        seeNoMerchantField()
        tap("Żabka")
        see("Category: Zakupy spożywcze")
        seeNoMerchantField()
        tap("Save")

        assertEquals(List(3) { "Żabka" to "zakupy-spozywcze" }, expensesAt())
        assertEquals("zakupy-spozywcze", next("Zabka Polska")?.categoryId)
        assertTrue(ledgerOnOtherPhone().toReview.isEmpty())
    }

    // @id:merchants/managing-merchants/keeps-a-similar-name-apart
    @Test
    fun `does not ask again about a similar name that is someone else`() {
        otherUserAdds(reviewed("Orlen", "paliwo"))
        otherUserAdds(bankTransaction("7.00", "Orlen Paczka", day = yesterday))
        open()

        tap("Transactions")
        tap("7.00 PLN")
        tap("Someone else")
        see("Merchant: Orlen Paczka")
        pickCategory("Inne")
        tap("Save")

        tap("Merchants")
        for (merchant in listOf("Orlen", "Orlen Paczka")) see(merchant)
        assertEquals("inne", next("Orlen Paczka")?.categoryId)
    }

    // @id:merchants/managing-merchants/picks-someone-else
    @Test
    fun `picks a known Merchant for a similar name that is someone else`() {
        openOrlenPaczka()
        tap("Someone else")
        tap("Merchant: Orlen Paczka")
        tap("InPost")
        see("Category: Prezenty")
        // Back to the new name, and to the known one again.
        tap("Merchant: InPost")
        tap("Add “Orlen Paczka”")
        tap("Merchant: Orlen Paczka")
        tap("InPost")
        tap("Save")

        assertEquals("InPost" to "prezenty", next("Orlen Paczka")?.let { it.merchant to it.categoryId })
        assertEquals(2, expensesAt().count { it == "InPost" to "prezenty" })
    }

    // @id:merchants/managing-merchants/picks-someone-else
    @Test
    fun `adds a Merchant for a similar name that is someone else`() {
        openOrlenPaczka()
        tap("Someone else")
        tap("Merchant: Orlen Paczka")
        addMerchantToList("Paczki")
        pickCategory("Inne")
        tap("Save")

        assertEquals("Paczki" to "inne", next("Orlen Paczka")?.let { it.merchant to it.categoryId })
        assertTrue("Paczki" to "inne" in expensesAt())
    }

    // @id:merchants/managing-merchants/needs-an-answer
    @Test
    fun `does not save before the User says whether a new name is a known Merchant`() {
        openOrlenPaczka()
        pickCategory("Inne")
        tap("Save")
        see("Pick a Merchant")
        assertEquals(1, ledgerOnOtherPhone().toReview.size)

        // What the User picked stays, whatever the answer is.
        tap("Orlen")
        screen.onNodeWithText("Pick a Merchant").assertDoesNotExist()
        see("Category: Inne")
        tap("Someone else")
        see("Merchant: Orlen Paczka")
        tap("Orlen")
        seeNoMerchantField()
    }

    // @id:merchants/managing-merchants/once-or-from-now-on
    @Test
    fun `asks before it saves another Category, and saves nothing without an answer`() {
        otherUserAdds(reviewed("Decathlon", "hobby"))
        open()
        tap("Transactions")
        tap("10.00 PLN")
        moveTo("Prezenty", from = "Hobby")
        see("Does “Prezenty” go for the next ones with “Decathlon” too, or only for this one?")
        ShadowDialog.getLatestDialog().cancel()
        see("Category: Prezenty")
        assertEquals(1, model.ledger.expenseVersions.size)

        tap("Save")
        tap("Only this one")
        assertEquals(listOf("Decathlon" to "prezenty"), expensesAt())
        assertEquals("hobby", next("Decathlon")?.categoryId)

        moveTo("Ubrania i obuwie", from = "Prezenty")
        tap("From now on")
        assertEquals(listOf("Decathlon" to "ubrania-i-obuwie"), expensesAt())
        assertEquals("ubrania-i-obuwie", next("Decathlon")?.categoryId)
    }

    // @id:merchants/managing-merchants/picks-another
    @Test
    fun `gives a name to another Merchant when an Expense gets one from now on`() {
        otherUserAdds(reviewed("JAN KOWALSKI", "zakupy-spozywcze"))
        open()
        tap("Transactions")
        tap("10.00 PLN")
        tap("Edit")
        tap("Merchant: JAN KOWALSKI")
        addMerchantToList("Warzywniak")
        tap("Save")
        seePart("“Warzywniak · Zakupy spożywcze”")
        tap("From now on")

        assertEquals("Warzywniak", next("JAN KOWALSKI")?.merchant)
        see("Merchant: JAN KOWALSKI → Warzywniak")
    }

    // @id:merchants/managing-merchants/renames
    @Test
    fun `renames a Merchant in the list`() {
        otherUserAdds(expense("10.00", yesterday).copy(merchant = "JMP S.A. BIEDRONKA"), expense("10.00", yesterday).copy(merchant = "Lidl"))
        open()
        openMerchant("JMP S.A. BIEDRONKA")
        for ((name, problem) in listOf(" " to "A Merchant needs a name", "LIDL" to "There already is a Merchant “Lidl”. Join them instead.")) {
            fill("Name", name)
            tap("Save")
            see(problem)
        }
        fill("Name", "Biedronka")
        tap("Save")

        see("Biedronka")
        tap("Transactions")
        see("${yesterday.format()} · Biedronka")
        assertEquals("Biedronka", next("JMP S.A. BIEDRONKA")?.merchant)
    }

    // @id:merchants/managing-merchants/joins-by-hand
    // @id:merchants/managing-merchants/takes-a-name-out
    @Test
    fun `joins two Merchants, and takes the name out again`() {
        otherUserAdds(reviewed("Lidl", "zakupy-spozywcze"))
        otherUserAdds(reviewed("LIDL SP. Z O.O.", "inne"))
        open()
        openMerchant("LIDL SP. Z O.O.")
        tap("Join with another Merchant")
        tap("Lidl")
        see("Join “LIDL SP. Z O.O.” with “Lidl”?")
        tap("Join")

        screen.onNodeWithText("LIDL SP. Z O.O.").assertDoesNotExist()
        assertEquals("Lidl" to "zakupy-spozywcze", next("LIDL SP. Z O.O.")?.let { it.merchant to it.categoryId })
        assertEquals(setOf("Lidl" to "zakupy-spozywcze", "Lidl" to "inne"), expensesAt().toSet())

        tap("Lidl")
        screen.onAllNodesWithText("Take out")[1].performClick()
        see("Take out “LIDL SP. Z O.O.”?")
        tap("Take out")
        screen.onNodeWithText("LIDL SP. Z O.O.").assertDoesNotExist()
        assertNull(next("LIDL SP. Z O.O."))
        assertEquals("Lidl", next("Lidl")?.merchant)
    }

    // @id:merchants/managing-merchants/always-asks
    // @id:merchants/managing-merchants/known-services-always-ask
    @Test
    fun `switches Always ask me on and off`() {
        otherUserAdds(reviewed("Empik", "hobby"))
        otherUserAdds(bankTransaction("7.00", "Allegro", day = yesterday))
        open()
        openMerchant("Empik")
        tap("Always ask me")
        screen.onNodeWithText("Category: Hobby").assertDoesNotExist()
        tap("Save")
        assertNull(next("Empik"))

        openMerchant("Allegro")
        screen.onNodeWithText("Category").assertDoesNotExist()
        tap("Always ask me")
        pickCategory("Hobby")
        tap("Save")
        assertEquals("hobby", next("Allegro")?.categoryId)
    }

    // @id:merchants/managing-merchants/older-expenses
    @Test
    fun `lists Merchants from before there were any`() {
        otherUserAdds(expense("10.00", yesterday, "kosmetyki").copy(merchant = "Rossmann"))
        open()
        openMerchant("Rossmann")
        see("Category: Kosmetyki")
        tap("Save")

        assertTrue(model.ledger.merchantVersions.isEmpty())
        assertEquals("kosmetyki", next("Rossmann")?.categoryId)
    }

    // @id:merchants/managing-merchants/always-asks
    // @id:banks/reviewing/decides-payment-services-one-by-one
    @Test
    fun `switches Always ask me on in the first Review`() {
        val payments = listOf("7.00", "8.00").map { bankTransaction(it, "Empik", day = yesterday) }
        otherUserAdds(*payments.toTypedArray(), bankTransaction("9.00", "EMPIK GO", day = yesterday), bankTransaction("6.00", "Alegro", day = yesterday))
        open()
        tap("Transactions")
        tap("Empik")
        tap("EMPIK GO (1)")
        tap("Always ask me")
        screen.onNodeWithText("Category").assertDoesNotExist()
        tap("Merchant: Empik")
        addMerchantToList("Salony Empik")
        tap("Save")

        tap("9.00 PLN")
        pickCategory("Hobby")
        tap("Save")
        assertEquals(listOf("Salony Empik" to "hobby"), expensesAt())
        assertEquals(3, ledgerOnOtherPhone().toReview.size)
        openMerchant("Salony Empik")
        for (name in listOf("Empik", "EMPIK GO")) see(name)
    }

    private fun openOrlenPaczka() {
        otherUserAdds(reviewed("Orlen", "paliwo"))
        otherUserAdds(reviewed("InPost", "prezenty"))
        otherUserAdds(bankTransaction("7.00", "Orlen Paczka", day = yesterday))
        open()
        tap("Transactions")
        tap("Orlen Paczka")
    }

    /** The question is then the only place for the Merchant. */
    private fun seeNoMerchantField() {
        screen.onNodeWithText("Merchant").assertDoesNotExist()
        screen.onNodeWithText("Merchant:", substring = true).assertDoesNotExist()
    }

    private fun moveTo(category: String, from: String) {
        tap("Edit")
        tap("Category: $from")
        tap(category)
        tap("Save")
    }

    private fun openMerchant(name: String) {
        tap("Merchants")
        tap(name)
        screen.onNodeWithContentDescription("Back").assertExists()
    }

    /** A payment of 10.00 PLN that another User has decided about. */
    private fun reviewed(name: String, categoryId: String): Ledger {
        val payment = bankTransaction("10.00", name, day = yesterday)
        val ledger = ledgerOnOtherPhone() + ledgerWith(listOf(payment))
        return ledger + ledger.decide(payment, expense("10.00", yesterday, categoryId, by = "Ben").copy(merchant = name), Instant.now().minusSeconds(60))
    }

    private fun next(name: String) = ledgerOnOtherPhone().recognise(bankTransaction("5.00", name)) as Expense?

    private fun expensesAt() = ledgerOnOtherPhone().run { expenses.values.map { merchantNameOf(it) to it.categoryId } }
}
