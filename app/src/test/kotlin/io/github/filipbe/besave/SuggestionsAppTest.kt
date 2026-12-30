package io.github.filipbe.besave

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.orders.shopEmail
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.Instant

/** What a User sees of Suggestions, with a stand-in for the model. */
@Config(qualifiers = "w411dp-h3000dp")
class SuggestionsAppTest : WholeAppTest() {

    // @id:banks/suggestions/accepts-with-one-tap
    @Test
    fun `accepts a Suggestion in the list, for the next payments too`() {
        otherUserAdds(payment("45.00", "Pizzeria Da Grasso"), payment("30.00", "Pizzeria Da Grasso"))
        decisionModel.knows("grasso" to "Restauracje")
        openTransactions()

        tap("Accept: Restauracje")
        assertEquals(List(2) { Triple("Pizzeria Da Grasso", "restauracje", "Anna") }, expensesOnOtherPhone().map { Triple(it.merchant, it.categoryId, it.savedBy) })
        otherUserAdds(payment("20.00", "Pizzeria Da Grasso"))
        openAgain()
        assertEquals(3, model.ledger.expenses.size)
    }

    // @id:banks/suggestions/offers-the-likely-ones
    @Test
    fun `offers the three likely Categories first, and picks none of them`() {
        otherUserAdds(payment("45.00", "Muza"))
        decisionModel.likely = { _, options ->
            when (options.size) {
                2 -> mapOf(options.last() to 0.99)
                3 -> mapOf(options.first() to 0.99)
                else -> listOf("Wyjścia", "Hobby", "Restauracje", "Leki").zip(listOf(0.5, 0.3, 0.1, 0.05)).associate { (name, chance) -> options.first { it.startsWith(name) } to chance }
            }
        }
        openTransactions()
        see("Perhaps: Wyjścia")
        screen.onNodeWithText("Accept: Wyjścia").assertDoesNotExist()

        tap("Muza")
        for (name in listOf("Wyjścia", "Hobby", "Restauracje")) screen.onNodeWithText(name).assertIsNotSelected()
        screen.onNodeWithText("Leki").assertDoesNotExist()
        tap("Save")
        see("Pick a Category")
        tap("Hobby")
        screen.onNodeWithText("Hobby").assertIsSelected()
        tap("Save")
        assertEquals("hobby", expensesOnOtherPhone().single().categoryId)
    }

    // @id:banks/suggestions/accepts-all-sure-ones
    @Test
    fun `accepts all sure ones at once, after showing them`() {
        val sure = listOf("Alfa", "Barka", "Cukiernia", "Dywany", "Euforia", "Fala", "Grzyby", "Huta", "Iskra", "Jagoda", "Kalina", "Lawenda")
        val unsure = listOf("Morela", "Narcyz", "Oliwka")
        otherUserAdds(*(sure + unsure + "Alfa").map { payment("10.00", it) }.toTypedArray())
        decisionModel.knows(*sure.map { it.lowercase() to "Prezenty" }.toTypedArray())
        openTransactions()

        tap("Accept 12 Suggestions")
        see("Accept these 12 Suggestions?")
        assertEquals(1, count("2 Bank Transactions"))
        assertEquals(11, count("1 Bank Transaction"))
        assertEquals("In the list and in the question", List(12) { 2 } + List(3) { 1 }, (sure + unsure).map(::count))
        tap("Cancel")
        assertTrue(expensesOnOtherPhone().isEmpty())

        tap("Accept 12 Suggestions")
        tap("Accept")
        assertEquals(13, expensesOnOtherPhone().count { it.categoryId == "prezenty" })
        assertEquals(unsure.toSet(), ledgerOnOtherPhone().toReview.values.map { it.name }.toSet())
        see("To review (3)")
    }

    // @id:banks/suggestions/accepts-all-sure-ones
    @Test
    fun `accepts only those that the question showed, without what changed since`() {
        val (alfa, barka) = listOf("Alfa", "Barka").map { payment("10.00", it) }
        otherUserAdds(alfa, barka, payment("10.00", "Cukiernia"), payment("10.00", "Dywany"))
        decisionModel.knows("" to "Prezenty")
        openTransactions()
        tap("Accept 4 Suggestions")

        // While the User reads, another phone imports more and decides one of them.
        otherUserAdds(payment("20.00", "Euforia"), payment("30.00", "Fala"), payment("40.00", "Barka"))
        otherUserAdds(decidedByBen(alfa))
        model.sync()
        see("Accept 5 Suggestions")
        see("Accept these 2 Suggestions?")
        assertEquals("In the list behind the question and in it", listOf(2, 2, 1, 1), listOf("Cukiernia", "Dywany", "Euforia", "Barka").map(::count))

        tap("Accept")
        assertEquals(setOf("Cukiernia", "Dywany"), expensesOnOtherPhone().filter { it.savedBy == "Anna" }.map { it.merchant }.toSet())
        assertEquals(setOf("Euforia", "Fala", "Barka"), ledgerOnOtherPhone().toReview.values.map { it.name }.toSet())
        see("Accept 3 Suggestions")
    }

    @Test
    fun `closes the question once none of what it showed is left`() {
        val payments = listOf("Alfa", "Barka").map { payment("10.00", it) }
        otherUserAdds(*payments.toTypedArray())
        decisionModel.knows("" to "Prezenty")
        openTransactions()
        tap("Accept 2 Suggestions")

        otherUserAdds(*payments.map { decidedByBen(it) }.toTypedArray())
        otherUserAdds(payment("20.00", "Euforia"), payment("30.00", "Fala"))
        model.sync()
        see("Accept 2 Suggestions")
        screen.onNodeWithText("Accept").assertDoesNotExist()
        assertTrue(expensesOnOtherPhone().all { it.savedBy == "Ben" })
    }

    // @id:banks/suggestions/open-question
    @Test
    fun `leaves out what the Review still has to ask about`() {
        otherUserAdds(ledgerOf().let { it + it.addMerchant(listOf("Żabka"), "Żabka", "zakupy-spozywcze", "Ben", NOON) })
        otherUserAdds(payment("1.00", "ZABKA POLSKA"), payment("2.00", "Shopee"), payment("3.00", "Alfa"), payment("4.00", "Barka"))
        decisionModel.knows("" to "Prezenty", services = setOf("shopee"))
        openTransactions()
        see("Perhaps: Prezenty")
        see("Perhaps: Always ask me")
        assertEquals(2, count("Accept: Prezenty"))

        tap("Accept 2 Suggestions")
        tap("Accept")
        assertEquals(setOf("Alfa", "Barka"), expensesOnOtherPhone().map { it.merchant }.toSet())
    }

    // @id:banks/suggestions/payment-without-a-name
    @Test
    fun `asks for a Merchant if the payment has no name, however sure the Category is`() {
        otherUserAdds(payment("200.00", "").copy(merchantCategoryCode = "5541"))
        decisionModel.knows("" to "Paliwo")
        openTransactions()
        screen.onNodeWithText("Accept: Paliwo").assertDoesNotExist()
        screen.onNodeWithText("Accept 1 Suggestion").assertDoesNotExist()

        tap("Perhaps: Paliwo")
        tap("Paliwo")
        tap("Save")
        see("Pick a Merchant")
        assertTrue(expensesOnOtherPhone().isEmpty())
        addMerchant("Orlen")
        tap("Save")
        assertEquals("Orlen" to "paliwo", expensesOnOtherPhone().single().let { it.merchant to it.categoryId })
    }

    // @id:banks/suggestions/payment-without-a-name
    @Test
    fun `asks for a Payer if the money has no name, however sure the Category is`() {
        otherUserAdds(bankTransaction("3.00", direction = Direction.In, day = yesterday, description = "Odsetki"))
        decisionModel.knows("odsetki" to "Odsetki")
        openTransactions()
        screen.onNodeWithText("Accept: Odsetki").assertDoesNotExist()
        screen.onNodeWithText("Accept 1 Suggestion").assertDoesNotExist()

        tap("Perhaps: Odsetki")
        tap("Odsetki")
        tap("Save")
        see("Pick a Payer")
        assertTrue(incomesOnOtherPhone().isEmpty())
        addPayer("Bank")
        tap("Save")
        assertEquals("Bank" to "odsetki", incomesOnOtherPhone().single().let { it.payer to it.categoryId })
    }

    // @id:merchants/managing-merchants/needs-an-answer
    @Test
    fun `still asks who a similar name is if an Own Transfer that it suggests is an Expense`() {
        otherUserAdds(expense("50.00", today, "paliwo").copy(merchant = "Orlen"), payment("20.00", "Orlen Paczka"))
        decisionModel.knows(own = setOf("orlen"))
        openTransactions()
        tap("Orlen Paczka")
        screen.onNodeWithText("Own Transfer").assertIsSelected()

        tap("Expense")
        screen.onNodeWithText("Someone else").assertIsNotSelected()
        pickCategory("Inne")
        tap("Save")
        see("Pick a Merchant")
        assertEquals(1, ledgerOnOtherPhone().toReview.size)
    }

    // @id:transactions/manual-entry/takes-the-merchants-category
    @Test
    fun `prefers the Category of a known Merchant, and what the User picks, to a sure Suggestion`() {
        otherUserAdds(expense("50.00", today, "paliwo").copy(merchant = "Orlen"), payment("20.00", "Alfa"))
        decisionModel.knows("" to "Prezenty")
        openTransactions()
        tap("Alfa")
        see("Category: Prezenty")
        tap("Merchant: Alfa")
        tap("Orlen")
        see("Category: Paliwo")
        tap("Category: Paliwo")
        tap("Hobby")
        tap("Merchant: Orlen")
        tap("Add “Alfa”")
        see("Category: Hobby")
    }

    // @id:banks/suggestions/proposes-to-always-ask
    @Test
    fun `proposes to always ask about a marketplace`() {
        otherUserAdds(payment("20.00", "Shopee"), payment("30.00", "Bazarek"))
        decisionModel.knows("" to "Prezenty", services = setOf("shopee", "bazarek"))
        openTransactions()

        tap("Shopee")
        screen.onNode(hasText("Always ask me") and isToggleable()).assertIsOn()
        tap("Save")
        assertTrue(ledgerOnOtherPhone().alwaysAsks("Shopee"))
        assertEquals(2, ledgerOnOtherPhone().toReview.size)

        tap("Bazarek")
        screen.onNode(hasText("Always ask me") and isToggleable()).assertIsOn().performClick()
        screen.onNode(hasText("Always ask me") and isToggleable()).assertIsOff()
        tap("Prezenty")
        tap("Save")
        assertEquals("prezenty", expensesOnOtherPhone().single().categoryId)
    }

    // @id:banks/suggestions/unsure-refund
    @Test
    fun `suggests a Refund, with its Expense picked in the Review`() {
        otherUserAdds(expense("200.00", today.minusDays(9)).copy(merchant = "Zalando"), payment("80.00", "Zalando", Direction.In))
        openTransactions(withModel = false)

        val suggestion = "Refund for the payment of 200.00 PLN on ${today.minusDays(9).format()}"
        see("Perhaps: $suggestion")
        screen.onNodeWithText("Accept: $suggestion").assertDoesNotExist()
        tap("Zalando")
        tap("Save")
        assertEquals("80.00", "${refundsOnOtherPhone().single().amountPLN}")
    }

    // @id:banks/suggestions/works-without
    @Test
    fun `reviews as before if the model does not work here`() {
        otherUserAdds(payment("20.00", "Kiosk"))
        decisionModel.failure = IOException("No llama.cpp for this processor")
        openTransactions()

        tap("Kiosk")
        screen.onNodeWithText("Likely Categories").assertDoesNotExist()
        pickCategory("Prezenty")
        tap("Save")
        assertEquals("prezenty", expensesOnOtherPhone().single().categoryId)
    }

    // @id:banks/suggestions/uses-the-kind-of-shop
    @Test
    fun `goes by the kind of shop that the bank reports`() {
        otherUserAdds(payment("20.00", "JAN KOWALSKI 0231").copy(merchantCategoryCode = "5912"))
        decisionModel.knows("apteki" to "Leki", "kowalski" to "Prezenty")
        openTransactions()

        see("Accept: Leki")
    }

    @Test
    fun `deletes what it worked out when the User signs out`() {
        otherUserAdds(payment("20.00", "Kiosk"))
        decisionModel.knows("kiosk" to "Prezenty")
        openTransactions()
        assertTrue(File(phoneFolder, "suggestions.json").exists())

        signOut()
        tap("Sign out")
        assertFalse(File(phoneFolder, "suggestions.json").exists())
        assertFalse(decisionModel.isLoaded)
    }

    /** The other User has decided, but this phone has not synced since. */
    @Test
    fun `the later one of two decisions wins if a Suggestion is accepted offline`() {
        val kiosk = payment("20.00", "Kiosk")
        otherUserAdds(kiosk)
        decisionModel.knows("kiosk" to "Prezenty")
        openTransactions()
        otherUserAdds(decidedByBen(kiosk))

        tap("Accept: Prezenty")
        assertEquals("prezenty" to "Anna", expensesOnOtherPhone().single().let { it.categoryId to it.savedBy })
    }

    // @id:banks/suggestions/shop-email
    @Test
    fun `shows what a new shop sells, to others only once the User keeps it`() {
        otherUserAdds(payment("129.00", "ABC SP. Z O.O."))
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", today.minusDays(2))
        decisionModel.knows("buty" to "Ubrania i obuwie")
        val knows = decisionModel.likely
        decisionModel.likely = { state, options ->
            if (options.any { it.startsWith("Tak: konkretny") }) mapOf(options.first { it.startsWith(if ("Buty" in state) "Tak" else "Nie") } to 0.9) else knows(state, options)
        }
        haveModel()
        open()
        openSettings()
        tap("Connect Gmail")
        goBack()
        tap("Transactions")
        see("Perhaps: Ubrania i obuwie")

        tap("ABC SP. Z O.O.")
        see("Only in your Gmail: Buty trekkingowe")
        tap("129.00 PLN")
        see("Buty trekkingowe")
        assertFalse("Buty" in ledgerOnOtherPhone().toString())

        tap("Yes, keep it for everyone")
        assertEquals("Buty trekkingowe", ledgerOnOtherPhone().orders.values.single().sellers.single().items.single().name)
        screen.onNodeWithText("Yes, keep it for everyone").assertDoesNotExist()
        see("Buty trekkingowe")
        goBack()
        screen.onNodeWithText("Only in your Gmail", substring = true).assertDoesNotExist()
        see("Buty trekkingowe")
        tap("Ubrania i obuwie")
        tap("Save")
        assertEquals("ubrania-i-obuwie", expensesOnOtherPhone().single().categoryId)
    }

    @Test
    fun `forgets what emails say when Gmail is disconnected`() {
        otherUserAdds(payment("129.00", "ABC SP. Z O.O."))
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", today.minusDays(2))
        decisionModel.likely = { _, options -> mapOf(options.first() to 0.95) }
        haveModel()
        open()
        openSettings()
        tap("Connect Gmail")
        assertTrue("Buty" in File(phoneFolder, "shop-products.json").readText())

        tap("Disconnect Gmail")
        assertFalse(File(phoneFolder, "shop-products.json").exists())
        assertFalse(decisionModel.isLoaded)
    }

    private fun payment(amount: String, name: String, direction: Direction = Direction.Out): BankTransaction =
        bankTransaction(amount, name, direction, day = today.minusDays(2))

    private fun decidedByBen(payment: BankTransaction) =
        expense("${payment.amount}", payment.date, "hobby", by = "Ben", savedAt = Instant.now(), id = payment.id).copy(addedAt = payment.addedAt, replaces = payment.version)

    private fun openTransactions(withModel: Boolean = true) {
        if (withModel) haveModel()
        open()
        tap("Transactions")
        screen.waitForIdle()
    }

    private fun count(text: String) = screen.onAllNodesWithText(text).fetchSemanticsNodes().size
}
