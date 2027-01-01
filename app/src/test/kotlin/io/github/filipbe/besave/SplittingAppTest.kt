package io.github.filipbe.besave

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.splitting.PartDraft
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Parts as a User sees them. */
@Config(qualifiers = "w411dp-h3000dp")
class SplittingAppTest : WholeAppTest() {
    private val soap = part("60.00", "kosmetyki")
    private val milk = part("40.00", "zakupy-spozywcze")
    private val order = expense("100.00", yesterday).copy(merchant = "Allegro").dividedInto(soap, milk)

    // @id:transactions/splitting/counts-in-each-category
    // @id:transactions/splitting/adds-up
    @Test
    fun `divides an Expense, and counts each Part in its own Category`() {
        otherUserAdds(expense("100.00", today, "kosmetyki").copy(merchant = "Allegro"))
        open()
        tap("Transactions")
        tap("100.00 PLN")
        tap("Edit")
        tap("Divide into Parts")
        see("Category: Kosmetyki")
        fill("Part 1 in PLN", "60")
        see("40.00 PLN left to divide")
        pickCategory("Zakupy spożywcze")
        fill("Part 2 in PLN", "39.99")
        tap("Save")
        see("0.01 PLN left to divide")
        fill("Part 2 in PLN", "")
        tap("Take the remaining 40.00 PLN")
        tap("Save")

        for (text in listOf("Kosmetyki, Zakupy spożywcze", "60.00 PLN", "40.00 PLN")) see(text)
        see("Category: Kosmetyki → –")
        see("Parts: – → Kosmetyki · 60.00 PLN, Zakupy spożywcze · 40.00 PLN")
        goBack()
        screen.onAllNodesWithText("100.00 PLN").assertCountEquals(1)
        tap("Overview")
        see("100.00 PLN")
        tap("Osobiste")
        tap("Kosmetyki")
        screen.onAllNodesWithText("60.00 PLN").assertCountEquals(3) // The group, the Category and the Part.
        see("${today.format()} · Allegro")
        tap("60.00 PLN")
        see("Parts")
    }

    // @id:transactions/splitting/adds-up
    @Test
    fun `asks for another amount when the Expense changes, and keeps what is only edited`() {
        otherUserAdds(order)
        open()
        openOrder()
        tap("Edit")
        fill("Amount in PLN", "90")
        see("The Parts are 10.00 PLN more than the Expense")
        tap("Save")
        see("The Parts are 10.00 PLN more than the Expense")
        fill("Part 1 in PLN", "50")
        openMerchantOfPart(1)
        addMerchantToList("Mydlarnia")
        tap("Save")

        val expense = expensesOnOtherPhone().single()
        assertEquals(listOf("50.00" to "Mydlarnia", "40.00" to ""), expense.parts.map { it.amountPLN.toString() to it.merchant })
        assertEquals(order.parts.map { it.id }, expense.parts.map { it.id })
        see("Mydlarnia")
    }

    // @id:transactions/splitting/merchant-of-a-part
    @Test
    fun `gives a Part the Merchant of the whole Expense, unless the User picks another one`() {
        otherUserAdds(expense("100.00", today, "zakupy-spozywcze").copy(merchant = "Allegro"), expense("5.00", yesterday, "kosmetyki").copy(merchant = "Mydlarnia"))
        open()
        openOrder()
        tap("Edit")
        tap("Divide into Parts")
        fill("Part 1 in PLN", "60")
        tap("Take the remaining 40.00 PLN")
        tap("Add a Part")
        fill("Part 2 in PLN", "30")
        tap("Take the remaining 10.00 PLN")

        // The third one is at Mydlarnia for a moment, and the second one stays there.
        for (part in listOf(2, 2)) {
            openMerchantOfPart(part)
            tap("Mydlarnia")
        }
        screen.onAllNodesWithText("Category: Kosmetyki").assertCountEquals(2)
        tap("Merchant: Mydlarnia")
        tap("Same as the whole Expense")
        screen.onAllNodesWithText("Category: Kosmetyki").assertCountEquals(1)
        pickCategory("Hobby")
        openMerchantOfPart(1)
        addMerchantToList("Kokos")
        tap("Save")

        val parts = expensesOnOtherPhone().single { it.parts.isNotEmpty() }.parts
        assertEquals(listOf("Kokos" to "zakupy-spozywcze", "Mydlarnia" to "kosmetyki", "" to "hobby"), parts.map { it.merchant to it.categoryId })
        assertEquals("zakupy-spozywcze", next("Kokos"))
        for (text in listOf("Kokos", "Mydlarnia")) see(text)
    }

    // @id:transactions/splitting/category-of-a-part
    @Test
    fun `gives a Part the Category of its Merchant as long as the User has picked none`() {
        otherUserAdds(expense("5.00", yesterday, "zakupy-spozywcze").copy(merchant = "Lidl"), expense("6.00", yesterday, "kosmetyki").copy(merchant = "Mydlarnia"))
        open()
        tap("Add Expense")
        fill("Amount in PLN", "100")
        pickMerchant("Lidl")
        tap("Divide into Parts")
        see("Category: Zakupy spożywcze")
        pickCategory("Prezenty")
        openMerchantOfPart(1)
        tap("Mydlarnia")
        see("Category: Kosmetyki")
        fill("Part 1 in PLN", "60")
        tap("Take the remaining 40.00 PLN")
        tap("Save")

        val parts = expensesOnOtherPhone().single { it.parts.isNotEmpty() }.parts
        assertEquals(listOf("Mydlarnia" to "kosmetyki", "" to "prezenty"), parts.map { it.merchant to it.categoryId })
    }

    @Test
    fun `saves nothing if a divided Expense is opened and not changed`() {
        otherUserAdds(order.copy(merchant = "Lidl"), expense("5.00", yesterday, "zakupy-spozywcze").copy(merchant = "Lidl"))
        open()
        openOrder()
        tap("Edit")
        tap("Save")

        see("Add Refund")
        assertEquals(2, model.ledger.expenseVersions.size)
    }

    // @id:transactions/splitting/during-a-review
    @Test
    fun `divides a payment that waits for a Review`() {
        val account = bankAccount("Codzienne")
        otherUserAdds(Ledger(bankAccountVersions = setOf(account)))
        otherUserAdds(bankTransaction("100.00", "Allegro", day = yesterday, bankAccount = account))
        open()
        tap("Transactions")
        tap("100.00 PLN")
        divide("Kosmetyki", "Zakupy spożywcze")

        see("Kosmetyki, Zakupy spożywcze")
        see("${yesterday.format()} · Allegro · Codzienne")
        ledgerOnOtherPhone().run {
            assertTrue(toReview.isEmpty())
            assertEquals(2, expenses.values.single().parts.size)
        }
    }

    // @id:transactions/splitting/only-this-payment
    @Test
    fun `divides one of several payments to a new Merchant`() {
        otherUserAdds(*listOf("100.00", "20.00", "30.00").map { bankTransaction(it, "Lidl", day = yesterday) }.toTypedArray())
        open()
        tap("Transactions")
        tap("Lidl")
        tap("100.00 PLN")
        divide("Zakupy spożywcze", "Ubrania")

        assertEquals(setOf("20.00", "30.00"), ledgerOnOtherPhone().toReview.values.map { it.amount.toString() }.toSet())
        assertEquals(listOf("zakupy-spozywcze", "ubrania"), expensesOnOtherPhone().single().parts.map { it.categoryId })
        see("Lidl")
    }

    @Test
    fun `says that a payment without an amount in PLN decides others too, unless it is divided`() {
        val payment = bankTransaction("25.00", "Lidl", day = yesterday, currency = "EUR", amountPLN = null)
        otherUserAdds(payment, bankTransaction("20.00", "Lidl", day = yesterday))
        open()
        tap("Transactions")
        tap("25.00 EUR")
        see("Also decides 1 other from Lidl")
        fill("Amount in PLN", "100")
        tap("Divide into Parts")
        screen.onNodeWithText("Also decides", substring = true).assertDoesNotExist()
        tap("Join the Parts")
        see("Also decides 1 other from Lidl")

        divide("Zakupy spożywcze", "Ubrania")
        assertEquals(listOf("20.00"), ledgerOnOtherPhone().toReview.values.map { it.amount.toString() })
        assertEquals(payment.id, expensesOnOtherPhone().single().id)
    }

    // @id:transactions/splitting/corrects-a-part
    @Test
    fun `asks about each Part of a known Merchant that gets another Category`() {
        val parts = listOf(PartDraft(amount = "60", categoryId = "kosmetyki", merchant = "Mydlarnia"), PartDraft(amount = "40", categoryId = "leki", merchant = "Apteka"))
        val draft = ExpenseDraft("100", yesterday, merchant = "Allegro", parts = parts)
        val earlier = Instant.now().minusSeconds(60)
        otherUserAdds(ledgerOf().decide(null, newExpense(draft, "Ben", earlier), earlier))
        open()
        openOrder()
        tap("Edit")
        tap("Category: Kosmetyki")
        tap("Prezenty")
        tap("Category: Leki")
        tap("Hobby")
        tap("Save")

        see("Does “Prezenty” go for the next ones with “Mydlarnia” too, or only for this one?")
        tap("From now on")
        see("Does “Hobby” go for the next ones with “Apteka” too, or only for this one?")
        assertEquals("Nothing is saved before the last answer", 1, model.ledger.expenseVersions.size)
        tap("Only this one")

        assertEquals(listOf("prezenty", "hobby"), expensesOnOtherPhone().single().parts.map { it.categoryId })
        assertEquals(listOf("prezenty", "leki"), listOf("Mydlarnia", "Apteka").map(::next))
    }

    // @id:transactions/splitting/refund-of-a-part
    // @id:transactions/splitting/refund-of-the-whole
    @Test
    fun `asks what the money came back for, and suggests the Part with the same amount`() {
        otherUserAdds(order)
        open()
        openOrder()
        tap("Add Refund")
        see("What did the money come back for?")
        fill("Amount in PLN", "40")
        tap("Save")
        assertEquals(milk.id, refundsOnOtherPhone().single().partId)
        see("Refund: Zakupy spożywcze")

        tap("Add Refund")
        fill("Amount in PLN", "60")
        tap("The whole Expense")
        tap("Save")
        assertEquals(setOf(milk.id, null), refundsOnOtherPhone().map { it.partId }.toSet())
        see("All of it came back")

        tap("+60.00 PLN")
        tap("Edit")
        tap("Zakupy spożywcze · 40.00 PLN")
        tap("Save")
        see("At most 0.00 PLN can still be refunded")
        tap("Kosmetyki · 60.00 PLN")
        tap("Save")
        see("Parts: – → Kosmetyki · 60.00 PLN")
        assertEquals(setOf(milk.id, soap.id), refundsOnOtherPhone().map { it.partId }.toSet())
    }

    // @id:transactions/splitting/keeps-refunded-parts
    @Test
    fun `keeps a Part that has a Refund`() {
        otherUserAdds(order, refund("30.00", of = order, date = today, part = milk))
        open()
        openOrder()
        tap("Edit")

        see("Remove Part 1")
        screen.onNodeWithText("Remove Part 2").assertDoesNotExist()
        screen.onNodeWithText("Join the Parts").assertDoesNotExist()
        fill("Part 1 in PLN", "70.01")
        fill("Part 2 in PLN", "29.99")
        tap("Save")
        see("30.00 PLN of it was already refunded")
        assertEquals(1, model.ledger.expenseVersions.size)
    }

    // @id:transactions/splitting/joins-again
    @Test
    fun `joins the Parts and picks one Category`() {
        otherUserAdds(order.copy(date = today))
        open()
        openOrder()
        tap("Edit")
        tap("Join the Parts")
        pickCategory("Inne")
        tap("Save")
        see("Parts: Kosmetyki · 60.00 PLN, Zakupy spożywcze · 40.00 PLN → –")

        goBack()
        tap("Overview")
        see("Inne")
        screen.onNodeWithText("Osobiste").assertDoesNotExist()
    }

    private fun openOrder() {
        tap("Transactions")
        tap("100.00 PLN")
    }

    /** Divides an Expense of 100.00 PLN that has no Category yet, and saves it. */
    private fun divide(first: String, second: String) {
        tap("Divide into Parts")
        fill("Part 1 in PLN", "60")
        tap("Take the remaining 40.00 PLN")
        for (category in listOf(first, second)) {
            screen.onAllNodesWithText("Category").onFirst().performClick()
            tap(category)
        }
        tap("Save")
    }

    private fun goBack() = screen.onNodeWithContentDescription("Back").performClick()

    /** Of the Part with this [number] among those at the Merchant of the whole Expense. */
    private fun openMerchantOfPart(number: Int) {
        screen.onAllNodesWithText("Merchant: Same as the whole Expense")[number - 1].performClick()
        screen.waitForIdle()
    }

    private fun next(name: String) = (ledgerOnOtherPhone().recognise(bankTransaction("5.00", name)) as Expense?)?.categoryId
}
