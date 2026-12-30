package io.github.filipbe.besave

import android.net.ConnectivityManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.access.signin.SignInExpiredException
import io.github.filipbe.besave.categories.INCOME_GROUP_ID
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.format
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app as a User sees it. */
@Config(qualifiers = "w411dp-h3000dp")
class BeSaveAppTest : WholeAppTest() {
    // ---- Manual entry

    // @id:transactions/manual-entry/adds-an-expense-quickly
    @Test
    fun `adds an Expense with only an amount and a known Merchant`() {
        otherUserAdds(expense("50.00", yesterday, "zakupy-spozywcze").copy(merchant = "Biedronka"))
        open()

        tap("Add Expense")
        fill("Amount in PLN", "42,50")
        pickMerchant("Biedronka")
        tap("Save")

        tap("Transactions")
        see("Zakupy spożywcze")
        see("${today.format()} · Biedronka")
        tap("42.50 PLN")
        seePart("Anna added it on")
        assertEquals(List(2) { "Biedronka" to "zakupy-spozywcze" }, expensesOnOtherPhone().map { it.merchant to it.categoryId })
    }

    // @id:transactions/manual-entry/records-details
    @Test
    fun `adds an Expense with all details`() {
        open()

        tap("Add Expense")
        fill("Amount in PLN", "120")
        addMerchant("Orlen")
        pickCategory("Paliwo")
        pickDate(today, yesterday)
        fill("Note (optional)", "Trip to the lake")
        tap("Save")

        tap("Transactions")
        see("${yesterday.format()} · Orlen")
        tap("120.00 PLN")
        for (detail in listOf("Paliwo", yesterday.format(), "Orlen", "Trip to the lake")) see(detail)
    }

    // @id:transactions/manual-entry/suggests-known-merchants
    @Test
    fun `picks a Merchant that is already in the Ledger`() {
        otherUserAdds(expense("50.00", yesterday, "zakupy-spozywcze").copy(merchant = "Biedronka"))
        open()

        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        tap("Merchant")
        see("Allegro")
        fill("Search or add", "bied")
        screen.onNodeWithText("Allegro").assertDoesNotExist()
        tap("Biedronka")
        see("Merchant: Biedronka")
        screen.onNodeWithText("Search or add").assertDoesNotExist()
        tap("Save")

        assertEquals(listOf("Biedronka", "Biedronka"), expensesOnOtherPhone().map { it.merchant })
    }

    // @id:transactions/manual-entry/adds-a-new-merchant
    @Test
    fun `adds a Merchant while adding an Expense`() {
        open()
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        addMerchant("Warzywniak")
        pickCategory("Zakupy spożywcze")
        tap("Save")

        assertEquals("Warzywniak", expensesOnOtherPhone().single().merchant)
        tap("Merchants")
        tap("Warzywniak")
        see("Category: Zakupy spożywcze")
    }

    // @id:transactions/manual-entry/takes-the-merchants-category
    @Test
    fun `picks the Category of the Merchant, unless the User has picked one`() {
        otherUserAdds(expense("50.00", yesterday, "paliwo").copy(merchant = "Orlen"), expense("50.00", yesterday, "bilety").copy(merchant = "MPK"))
        open()
        tap("Add Expense")
        pickMerchant("Orlen")
        see("Category: Paliwo")

        // What the form filled in goes with the Merchant, and what the User picked stays.
        tap("Merchant: Orlen")
        tap("MPK")
        see("Category: Bilety")
        tap("Category: Bilety")
        tap("Prezenty")
        tap("Merchant: MPK")
        tap("Orlen")
        see("Category: Prezenty")
    }

    // @id:transactions/manual-entry/needs-a-merchant
    @Test
    fun `asks for a Merchant when an Expense from before is edited`() {
        otherUserAdds(expense("50.00", yesterday))
        open()
        tap("Transactions")
        tap("50.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "55")
        tap("Save")
        see("Pick a Merchant")
        assertEquals("50.00", expensesOnOtherPhone().single().amountPLN.toString())

        addMerchant("Reserved")
        tap("Save")
        assertEquals("55.00" to "Reserved", expensesOnOtherPhone().single().let { it.amountPLN.toString() to it.merchant })
    }

    // @id:transactions/manual-entry/edits-another-users-expense
    // @id:transactions/history/shows-who-changed-what
    @Test
    fun `edits an Expense another User added, and the History tells`() {
        val addedAt = Instant.now().minus(1, ChronoUnit.DAYS)
        otherUserAdds(expense("50.00", yesterday, by = "Ben", savedAt = addedAt).copy(merchant = "Reserved"))
        open()

        tap("Transactions")
        tap("50.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "55")
        tap("Save")

        see("55.00 PLN")
        see("Ben added it on ${addedAt.format()}")
        see("50.00 PLN")
        seePart("Anna changed it on ${Instant.now().format().substringBeforeLast(",")}")
        see("Amount: 50.00 PLN → 55.00 PLN")
    }

    // @id:transactions/manual-entry/deletes-an-expense
    @Test
    fun `deletes an Expense with its Refund after a warning`() {
        val expense = expense("50.00", yesterday)
        otherUserAdds(expense, refund("20.00", of = expense, date = today))
        open()

        tap("Transactions")
        tap("50.00 PLN")
        tap("Delete")
        see("Its Refund will be deleted with it. It cannot be restored.")
        screen.onAllNodesWithText("Delete")[1].performClick()

        see("No Transactions yet")
        tap("Overview")
        see("Nothing was recorded in this Period")
        assertTrue(expensesOnOtherPhone().isEmpty())
    }

    // @id:transactions/manual-entry/refuses-wrong-amounts
    // @id:transactions/manual-entry/refuses-future-dates
    // @id:transactions/manual-entry/needs-a-merchant
    @Test
    fun `says what is wrong and saves nothing`() {
        open()
        tap("Add Expense")
        tap("Save")
        see("Pick a Category")
        fill("Amount in PLN", "5")
        pickCategory("Paliwo")
        tap("Save")
        see("Pick a Merchant")
        addMerchant("Orlen")
        screen.onNodeWithText("Pick a Merchant").assertDoesNotExist()

        for ((amount, problem) in mapOf(
            "0" to "The amount has to be above zero",
            "-5" to "The amount has to be above zero",
            "1.234" to "The amount can have at most two decimals",
        )) {
            fill("Amount in PLN", amount)
            tap("Save")
            see(problem)
        }

        fill("Amount in PLN", "5")
        pickDate(today, today.plusDays(1))
        tap("Save")
        see("The date cannot be in the future")

        screen.onNodeWithContentDescription("Back").performClick()
        tap("Transactions")
        see("No Transactions yet")
    }

    @Test
    fun `saves an Expense once, however fast the User taps`() {
        open()
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        addMerchant("Orlen")
        pickCategory("Paliwo")

        val save = screen.onNodeWithText("Save").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        screen.runOnUiThread { repeat(2) { assertTrue(save()) } }

        see("Total")
        assertEquals(1, expensesOnOtherPhone().size)
    }

    // ---- Refunds

    // @id:transactions/refunds/refunds-part-of-an-expense
    // @id:transactions/refunds/refuses-more-than-the-expense
    // @id:transactions/refunds/refunds-an-expense-in-steps
    @Test
    fun `refunds an Expense in steps`() {
        otherUserAdds(expense("300.00", today.minusMonths(1), "ubrania-i-obuwie"))
        open()

        tap("Transactions")
        tap("300.00 PLN")
        tap("Add Refund")
        fill("Amount in PLN", "100")
        tap("Save")
        see("100.00 PLN of 300.00 PLN came back")
        see("Refund: Ubrania i obuwie")
        see(today.format())

        tap("Add Refund")
        fill("Amount in PLN", "200.01")
        tap("Save")
        see("At most 200.00 PLN can still be refunded")
        fill("Amount in PLN", "200")
        tap("Save")
        see("All of it came back")
    }

    // @id:transactions/refunds/refuses-date-before-the-expense
    @Test
    fun `refuses a Refund dated before its Expense`() {
        otherUserAdds(expense("50.00", yesterday))
        open()

        tap("Transactions")
        tap("50.00 PLN")
        tap("Add Refund")
        fill("Amount in PLN", "10")
        pickDate(today, today.minusDays(2))
        tap("Save")

        see("The date is before the Expense, which is from ${yesterday.format()}")
        assertTrue(refundsOnOtherPhone().isEmpty())
    }

    // @id:transactions/refunds/refuses-expense-below-its-refunds
    // @id:transactions/refunds/refuses-expense-after-its-refunds
    @Test
    fun `refuses an Expense that contradicts its Refunds`() {
        val expense = expense("300.00", today.minusDays(7))
        otherUserAdds(expense, refund("100.00", of = expense, date = yesterday))
        open()

        tap("Transactions")
        tap("300.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "99.99")
        pickDate(today.minusDays(7), today)
        tap("Save")

        see("100.00 PLN of it was already refunded")
        see("Money for it already came back on ${yesterday.format()}")
        assertEquals("300.00", expensesOnOtherPhone().single().amountPLN.toString())
    }

    // ---- Income

    // @id:transactions/income/adds-an-income
    // @id:transactions/income/offers-only-matching-categories
    @Test
    fun `adds an Income with a Payer`() {
        open()

        tap("Add Expense")
        tap("Category")
        see("Paliwo")
        screen.onNodeWithText("Wynagrodzenie").assertDoesNotExist()
        tap("Paliwo")

        tap("Income")
        tap("Category")
        screen.onNodeWithText("Paliwo").assertDoesNotExist()
        tap("Wynagrodzenie")
        fill("Amount in PLN", "5000")
        addPayer("Pracodawca")
        tap("Save")

        tap("Transactions")
        see("${today.format()} · Pracodawca")
        tap("+5,000.00 PLN")
        see("Wynagrodzenie")
        seePart("Anna added it on")
        assertEquals("5000.00", incomesOnOtherPhone().single().amountPLN.toString())
    }

    // @id:transactions/income/takes-the-payers-category
    @Test
    fun `picks a known Payer, and their Category unless the User has picked one`() {
        otherUserAdds(income("5000.00", yesterday, payer = "Pracodawca"), income("3.00", yesterday, "odsetki", payer = "Bank"))
        open()
        tap("Add Expense")
        tap("Income")
        fill("Amount in PLN", "5200")
        tap("Payer")
        fill("Search or add", "prac")
        screen.onNodeWithText("Bank").assertDoesNotExist()
        tap("Pracodawca")
        see("Category: Wynagrodzenie")

        // What the form filled in goes with the Payer, and what the User picked stays.
        tap("Payer: Pracodawca")
        tap("Bank")
        see("Category: Odsetki")
        tap("Category: Odsetki")
        tap("Inne przychody")
        tap("Payer: Bank")
        tap("Pracodawca")
        see("Category: Inne przychody")
        tap("Save")
        tap("Only this one")
        assertEquals("Pracodawca" to "inne-przychody", incomesOnOtherPhone().single { it.date == today }.let { it.payer to it.categoryId })
    }

    // @id:transactions/income/needs-a-payer
    @Test
    fun `asks for a Payer when an Income from before is edited`() {
        otherUserAdds(income("5000.00", yesterday))
        open()
        tap("Transactions")
        tap("+5,000.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "5200")
        tap("Save")
        see("Pick a Payer")
        assertEquals("5000.00", incomesOnOtherPhone().single().amountPLN.toString())

        addPayer("Pracodawca")
        tap("Save")
        assertEquals("5200.00" to "Pracodawca", incomesOnOtherPhone().single().let { it.amountPLN.toString() to it.payer })
    }

    // @id:transactions/income/edits-and-deletes
    @Test
    fun `corrects and deletes an Income another User added`() {
        otherUserAdds(income("5000.00", today, payer = "Pracodawca", by = "Ben"))
        open()

        tap("Transactions")
        tap("+5,000.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "5200")
        tap("Save")
        see("Amount: 5,000.00 PLN → 5,200.00 PLN")

        tap("Delete")
        see("Delete this Income?")
        screen.onAllNodesWithText("Delete")[1].performClick()
        see("No Transactions yet")
        tap("Overview")
        see("Nothing was recorded in this Period")
        assertTrue(incomesOnOtherPhone().isEmpty())
    }

    // @id:transactions/income/needs-a-payer
    // @id:transactions/income/refuses-wrong-input
    @Test
    fun `says what is wrong with an Income and saves nothing`() {
        open()
        tap("Add Expense")
        tap("Income")
        tap("Save")
        see("Pick a Category")
        see("Pick a Payer")
        pickCategory("Odsetki")
        addPayer("Bank")
        screen.onNodeWithText("Pick a Payer").assertDoesNotExist()

        for ((amount, problem) in mapOf(
            "0" to "The amount has to be above zero",
            "1.234" to "The amount can have at most two decimals",
        )) {
            fill("Amount in PLN", amount)
            tap("Save")
            see(problem)
        }

        fill("Amount in PLN", "5")
        pickDate(today, today.plusDays(1))
        tap("Save")
        see("The date cannot be in the future")

        screen.onNodeWithContentDescription("Back").performClick()
        tap("Transactions")
        see("No Transactions yet")
    }

    // ---- Categories

    // @id:categories/managing-categories/income-stays-apart
    @Test
    fun `offers no move between Income and Expenses`() {
        open()
        tap("Categories")

        tap("Paliwo")
        screen.onAllNodesWithText("Dom").assertCountEquals(2) // The heading and the choice.
        screen.onAllNodesWithText("Przychody").assertCountEquals(1) // Only the heading.
        tap("Cancel")

        tap("Wynagrodzenie")
        screen.onAllNodesWithText("Przychody").assertCountEquals(2)
        screen.onAllNodesWithText("Transport").assertCountEquals(1)
    }

    // @id:categories/managing-categories/adds-a-category
    @Test
    fun `adds a Category to a new group and picks it`() {
        open()

        tap("Categories")
        tap("Add a Category Group")
        fill("Name", "Zwierzęta")
        tap("Save")
        tap("Add a Category to Zwierzęta")
        fill("Name", "Weterynarz")
        tap("Save")

        tap("Overview")
        tap("Add Expense")
        fill("Amount in PLN", "80")
        addMerchant("Lecznica")
        pickCategory("Weterynarz")
        tap("Save")
        see("Zwierzęta")
    }

    // @id:categories/managing-categories/refuses-empty-and-taken-names
    @Test
    fun `refuses names that are empty or taken`() {
        open()
        tap("Categories")
        tap("Add a Category to Transport")

        for ((name, problem) in mapOf(
            "" to "A Category needs a name",
            "Paliwo" to "\"Transport\" already has \"Paliwo\"",
            "paliwo" to "\"Transport\" already has \"Paliwo\"",
        )) {
            fill("Name", name)
            tap("Save")
            see(problem)
        }
        tap("Cancel")
        screen.onAllNodesWithText("paliwo", ignoreCase = true).assertCountEquals(1)
    }

    // @id:categories/managing-categories/adds-while-picking
    @Test
    fun `adds a Category while adding an Expense, and keeps it without the Expense`() {
        open()
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        pickNewCategory("Rower", group = "Transport")
        see("42.50")
        screen.onNodeWithContentDescription("Back").performClick()

        tap("Categories")
        see("Rower")
        assertTrue(expensesOnOtherPhone().isEmpty())
    }

    // @id:categories/managing-categories/adds-while-picking
    @Test
    fun `adds a Category while editing an Expense`() {
        open()
        addExpense("42.50")
        tap("Paliwo")
        tap("Edit")
        fill("Amount in PLN", "43.00")
        tap("Category: Paliwo")
        addCategoryTo("Transport", "Rower")
        see("Category: Rower")
        tap("Save")

        val expense = ledgerOnOtherPhone().run { expenses.values.single().let { it.amountPLN.toString() to categories.getValue(it.categoryId!!).name } }
        assertEquals("43.00" to "Rower", expense)
    }

    // @id:categories/managing-categories/adds-while-picking
    @Test
    fun `adds a Category while adding an Income`() {
        open()
        tap("Add Expense")
        tap("Income")
        fill("Amount in PLN", "500")
        addPayer("Pracodawca")
        pickNewCategory("Premia", group = "Przychody")
        tap("Save")

        val category = ledgerOnOtherPhone().run { categories.getValue(incomes.values.single().categoryId) }
        assertEquals("Premia" to INCOME_GROUP_ID, category.name to category.groupId)
    }

    @Test
    fun `changes nothing when adding a Category while picking is cancelled or refused`() {
        open()
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        tap("Category")
        addCategoryTo("Transport", "Paliwo")
        see("\"Transport\" already has \"Paliwo\"")
        tap("Cancel")
        val before = model.ledger
        tap("Bilety")

        see("Category: Bilety")
        see("42.50")
        assertEquals(before, model.ledger)
    }

    // @id:categories/managing-categories/retired-category-keeps-its-past
    // @id:categories/managing-categories/brings-back-a-retired-category
    @Test
    fun `retires a Category and brings it back`() {
        otherUserAdds(expense("50.00", yesterday, "bilety"))
        open()

        tap("Categories")
        tap("Bilety")
        tap("Retire")
        see("Bilety (retired)")
        tap("Transactions")
        see("Bilety")
        tap("Add Expense")
        tap("Category")
        see("Paliwo")
        screen.onNodeWithText("Bilety").assertDoesNotExist()
        tap("Paliwo")
        screen.onNodeWithContentDescription("Back").performClick()

        tap("Categories")
        tap("Bilety (retired)")
        tap("Bring back")
        tap("Transactions")
        tap("Add Expense")
        pickCategory("Bilety")
    }

    // ---- Overview

    // @id:overview/period-overview/opens-on-current-month
    // @id:overview/period-overview/opens-group-down-to-transactions
    @Test
    fun `opens on this month and leads down to the Transactions`() {
        otherUserAdds(expense("60.00", today, "restauracje"), expense("9.00", today.minusMonths(1), "restauracje"))
        open()

        see("Total")
        tap("Jedzenie")
        tap("Restauracje")
        see(today.format())
        screen.onAllNodesWithText("60.00 PLN").assertCountEquals(4) // The total, group, Category and Expense.
    }

    // @id:overview/period-overview/opens-on-current-month
    @Test
    fun `moves on with the calendar until the User picks a Period`() {
        otherUserAdds(expense("60.00", today))
        open()
        see("Osobiste")

        calendar = today.plusMonths(1)
        leaveFor(Duration.ofSeconds(1))
        see("Nothing was recorded in this Period")

        screen.onNodeWithContentDescription("Earlier").performClick()
        calendar = today.plusMonths(2)
        leaveFor(Duration.ofSeconds(1))
        see("Osobiste")
    }

    // @id:overview/period-overview/shows-a-year-with-months
    // @id:overview/period-overview/shows-an-empty-period
    @Test
    fun `shows bars for a year and says when a Period is empty`() {
        otherUserAdds(expense("60.00", today))
        open()

        tap("Year")
        see(today.year.toString())
        screen.onAllNodesWithText("0.00 PLN").assertCountEquals(11)

        screen.onNodeWithContentDescription("Earlier").performClick()
        see("Nothing was recorded in this Period")
    }

    // @id:overview/period-overview/switches-when-refunds-count
    // @id:overview/period-overview/remembers-when-refunds-count
    @Test
    fun `remembers when Refunds count`() {
        val expense = expense("50.00", today.minusMonths(1))
        otherUserAdds(expense, refund("20.00", of = expense, date = today))
        open()
        see("0.00 PLN")

        tap("When it came back")
        screen.onAllNodesWithText("-20.00 PLN").assertCountEquals(2)

        openAgain()
        screen.onAllNodesWithText("-20.00 PLN").assertCountEquals(2)
    }

    // @id:overview/period-overview/shows-income-and-what-is-left
    @Test
    fun `shows Income and what is left, down to the Transaction`() {
        otherUserAdds(expense("460.00", today), income("1000.00", today, payer = "Pracodawca"))
        open()

        screen.onAllNodesWithText("460.00 PLN").assertCountEquals(2) // The total and the group.
        see("Left after spending")
        see("540.00 PLN")
        see("1,000.00 PLN")

        tap("Przychody")
        tap("Wynagrodzenie")
        tap("+1,000.00 PLN")
        see("Pracodawca")
    }

    // ---- Syncing

    // @id:ledger/syncing/offline-change-syncs-when-connection-returns
    @Test
    fun `syncs when the connection returns`() {
        open()
        remote.failure = NoConnectionException(Exception())
        addExpense("42.50")
        see("1 change is waiting to sync")
        see("No connection")

        remote.failure = null
        val connectivity = screen.activity.getSystemService(ConnectivityManager::class.java)
        screen.runOnUiThread {
            shadowOf(connectivity).networkCallbacks.forEach { it.onAvailable(connectivity.activeNetwork!!) }
        }

        screen.onNodeWithText("1 change is waiting to sync").assertDoesNotExist()
        assertEquals(1, expensesOnOtherPhone().size)
    }

    // @id:ledger/syncing/outdated-app-asks-for-update
    @Test
    fun `asks for an update when another User has a newer app`() {
        open()
        runBlocking {
            remote.write("transactions-2020-01.json", """{"formatVersion":99}""", replaces = null)
        }

        addExpense("42.50")

        see("Update BeSave to keep syncing. Until then, your changes wait on this phone.")
        see("1 change is waiting to sync")
    }

    // ---- Sign-in

    @Test
    fun `gets the Ledger after signing in`() {
        signIn.user = null
        open()

        tap("Sign in with Google")

        see("Overview")
    }

    @Test
    fun `shows a stranger nothing but the refusal`() {
        remote.failure = AccessRefusedException()
        open()

        see("You have no access to BeSave.")
        screen.onNodeWithText("Overview").assertDoesNotExist()
    }

    @Test
    fun `can try again when the first download fails`() {
        remote.failure = IOException("no connection")
        open()
        see("Syncing didn't work: no connection")

        remote.failure = null
        tap("Try again")

        see("Overview")
    }

    @Test
    @Config(qualifiers = "pl")
    fun `speaks Polish on a Polish phone`() {
        signIn.user = null
        open()

        see("Zaloguj się przez Google")
    }

    // @id:access/sign-in/expired-sign-in-keeps-ledger-usable
    @Test
    fun `keeps the Ledger usable when the sign-in expires`() {
        open()
        remote.failure = SignInExpiredException(Exception())
        addExpense("42.50")

        see("42.50 PLN")
        see("Your sign-in has expired. Sign in again to sync.")
        signIn.failure = IOException("no connection")
        tap("Sign in with Google")
        see("42.50 PLN")

        signIn.failure = null
        remote.failure = null
        tap("Sign in with Google")
        assertEquals(1, expensesOnOtherPhone().size)
    }

    // @id:access/sign-in/signing-out-removes-ledger
    @Test
    fun `removes the Ledger when signing out`() {
        otherUserAdds(expense("50.00"))
        open()

        signOut()
        see("The transaction ledger will be removed from this phone. You get it back when you sign in again.")
        screen.onNodeWithText("Sign out").performClick()

        see("Sign in with Google")
        assertEquals(emptyList<File>(), phoneFolder.walk().filter { it.isFile }.toList())
    }

    @Test
    fun `hides the Ledger at once when signing out during a slow sync`() {
        open()
        val answer = CompletableDeferred<Unit>()
        remote.delay = answer
        addExpense("42.50")

        signOut()
        screen.onNodeWithText("Sign out").performClick()
        seeNothingFromTheLedger()

        answer.complete(Unit)
        see("Sign in with Google")
        assertEquals(emptyList<File>(), phoneFolder.walk().filter { it.isFile }.toList())
    }

    // @id:access/sign-in/signing-out-warns-about-unsynced-changes
    @Test
    fun `warns about changes that signing out would lose`() {
        open()
        remote.failure = IOException("no connection")
        addExpense("42.50")

        signOut()
        see("1 change has not synced yet and will be lost.")
        tap("Cancel")

        see("42.50 PLN")
    }

    // ---- App lock

    // @id:access/app-lock/locked-when-started
    // @id:access/app-lock/stays-locked-when-check-fails
    @Test
    fun `stays locked until the check passes`() {
        otherUserAdds(expense("50.00", today))
        check.passes = false
        open()
        see("BeSave is locked")
        seeNothingFromTheLedger()

        tap("Unlock")
        see("BeSave is locked")
        seeNothingFromTheLedger()
        assertEquals("Asked at the start and again", 2, check.asked)

        check.passes = true
        tap("Unlock")
        see("Total")
    }

    // @id:access/app-lock/needs-a-screen-lock
    @Test
    fun `needs a screen lock`() {
        check.screenLock = false
        open()

        see("Your phone has no screen lock. Set one up to protect the transaction ledger.")
        see("Set up a screen lock")
        seeNothingFromTheLedger()
    }

    // @id:access/app-lock/depends-on-time-out-of-sight
    @Test
    fun `keeps a half-filled form while it is locked`() {
        open()
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        check.passes = false

        leaveFor(Duration.ofSeconds(299))
        see("42.50")
        leaveFor(Duration.ofSeconds(300))
        see("BeSave is locked")

        check.passes = true
        tap("Unlock")
        see("42.50")
    }
}
