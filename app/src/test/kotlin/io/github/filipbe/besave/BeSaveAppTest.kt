package io.github.filipbe.besave

import android.app.Activity
import android.net.ConnectivityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import io.github.filipbe.besave.access.applock.AppLock
import io.github.filipbe.besave.access.applock.UserCheck
import io.github.filipbe.besave.access.signin.SignIn
import io.github.filipbe.besave.access.signin.SignInExpiredException
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.overview.RefundsCountSetting
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.format
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app as a User sees it, with a folder in place of Azure. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h3000dp")
class BeSaveAppTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val screen = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private val yesterday = today.minusDays(1)
    private val remote by lazy { SwitchableFiles(LocalFolder(folder.newFolder())) }
    private val phoneFolder by lazy { folder.newFolder() }
    private val signIn = FakeSignIn("Anna")
    private val check = FakeUserCheck()
    private var now = Duration.ZERO
    private var calendar = today
    private val lock = AppLock { now }

    // ---- Manual entry

    // @id:transactions/manual-entry/adds-an-expense-quickly
    @Test
    fun `adds an Expense with only an amount and a Category`() {
        open()

        tap("Add Expense")
        fill("Amount in PLN", "42,50")
        tap("Zakupy spożywcze")
        tap("Save")

        tap("Transactions")
        see("Zakupy spożywcze")
        see(today.format())
        tap("42.50 PLN")
        seePart("Anna added it on")
        assertEquals(1, expensesOnOtherPhone().size)
    }

    // @id:transactions/manual-entry/records-details
    @Test
    fun `adds an Expense with all details`() {
        open()

        tap("Add Expense")
        fill("Amount in PLN", "120")
        tap("Paliwo")
        pickDate(today, yesterday)
        fill("Shop (optional)", "Orlen")
        fill("Note (optional)", "Trip to the lake")
        tap("Save")

        tap("Transactions")
        see("${yesterday.format()} · Orlen")
        tap("120.00 PLN")
        for (detail in listOf("Paliwo", yesterday.format(), "Orlen", "Trip to the lake")) see(detail)
    }

    // @id:transactions/manual-entry/edits-another-users-expense
    // @id:transactions/history/shows-who-changed-what
    @Test
    fun `edits an Expense another User added, and the History tells`() {
        val addedAt = Instant.now().minus(1, ChronoUnit.DAYS)
        otherUserAdds(expense("50.00", yesterday, by = "Ben", savedAt = addedAt))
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
    @Test
    fun `says what is wrong and saves nothing`() {
        open()
        tap("Add Expense")
        tap("Save")
        see("Pick a Category")
        tap("Paliwo")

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
        tap("Paliwo")

        val save = screen.onNodeWithText("Save").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        screen.runOnUiThread {
            save()
            save()
        }

        see("Total")
        assertEquals(1, expensesOnOtherPhone().size)
    }

    // ---- Refunds

    // @id:transactions/refunds/refunds-part-of-an-expense
    // @id:transactions/refunds/refuses-more-than-the-expense
    // @id:transactions/refunds/refunds-an-expense-in-steps
    @Test
    fun `refunds an Expense in steps`() {
        otherUserAdds(expense("300.00", today.minusMonths(1), "ubrania"))
        open()

        tap("Transactions")
        tap("300.00 PLN")
        tap("Add Refund")
        fill("Amount in PLN", "100")
        tap("Save")
        see("100.00 PLN of 300.00 PLN came back")
        see("Refund: Ubrania")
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

    // ---- Categories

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
        tap("Weterynarz")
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
        screen.onNodeWithText("Bilety").assertDoesNotExist()
        screen.onNodeWithContentDescription("Back").performClick()

        tap("Categories")
        tap("Bilety (retired)")
        tap("Bring back")
        tap("Transactions")
        tap("Add Expense")
        see("Bilety")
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
            remote.write("transactions-2020-01.json", """{"formatVersion":2}""", replaces = null)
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
        see("The Ledger will be removed from this phone. You get it back when you sign in again.")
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

        see("Your phone has no screen lock. Set one up to protect the Ledger.")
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

    // ---- What a User does and sees

    private var starts by mutableIntStateOf(0)

    private fun open() {
        screen.setContent {
            key(starts) {
                val model = remember {
                    BeSaveViewModel(signIn, PhoneLedger(phoneFolder), remote, Dispatchers.Unconfined)
                }
                BeSaveApp(
                    model = model,
                    lock = lock,
                    check = check,
                    refundsCount = remember { RefundsCountSetting(screen.activity) },
                    onSignIn = { model.signIn(screen.activity) },
                    today = { calendar },
                )
            }
        }
    }

    private fun openAgain() {
        starts++
        screen.waitForIdle()
    }

    private fun leaveFor(time: Duration) {
        screen.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        now += time
        screen.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        screen.waitForIdle()
    }

    private fun addExpense(amount: String) {
        tap("Add Expense")
        fill("Amount in PLN", amount)
        tap("Paliwo")
        tap("Save")
        tap("Transactions")
    }

    private fun signOut() {
        screen.onNodeWithContentDescription("More").performClick()
        tap("Sign out")
    }

    /** Taps the last match, because titles come before buttons and lists. */
    private fun tap(text: String) {
        val matches = screen.onAllNodesWithText(text)
        matches[matches.fetchSemanticsNodes().size - 1].performClick()
        screen.waitForIdle()
    }

    private fun fill(label: String, text: String) =
        screen.onNode(hasText(label) and hasSetTextAction()).performTextReplacement(text)

    private fun pickDate(from: LocalDate, to: LocalDate) {
        tap("Date: ${from.format()}")
        screen.onNodeWithContentDescription("Switch to text input mode").performClick()
        val digits = "%02d%02d%d".format(to.monthValue, to.dayOfMonth, to.year)
        screen.onNode(hasSetTextAction() and hasText("Date", substring = true)).performTextReplacement(digits)
        tap("OK")
        see("Date: ${to.format()}")
    }

    private fun see(text: String) {
        screen.waitForIdle()
        assertTrue("\"$text\" is not on the screen", screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty())
    }

    private fun seePart(text: String) = screen.onNodeWithText(text, substring = true).assertExists()

    private fun seeNothingFromTheLedger() {
        for (text in listOf("Overview", "Total")) screen.onNodeWithText(text).assertDoesNotExist()
        screen.onAllNodesWithText("PLN", substring = true).assertCountEquals(0)
    }

    private fun otherUserAdds(vararg transactions: Transaction) = runBlocking {
        val phone = PhoneLedger(folder.newFolder())
        phone.add(
            Ledger(
                expenseVersions = transactions.filterIsInstance<Expense>().toSet(),
                refundVersions = transactions.filterIsInstance<Refund>().toSet(),
            )
        )
        sync(phone, remote)
    }

    private fun ledgerOnOtherPhone() = runBlocking {
        val phone = PhoneLedger(folder.newFolder())
        sync(phone, remote)
        phone.ledger
    }

    private fun expensesOnOtherPhone() = ledgerOnOtherPhone().expenses.values

    private fun refundsOnOtherPhone() = ledgerOnOtherPhone().refunds.values
}

private class FakeSignIn(var user: String?) : SignIn {
    var failure: IOException? = null

    override suspend fun currentUser() = user
    override suspend fun signIn(activity: Activity): String {
        failure?.let { throw it }
        return "Anna".also { user = it }
    }

    override suspend fun signOut() {
        user = null
    }
}

private class FakeUserCheck : UserCheck {
    var screenLock = true
    var passes = true
    var asked = 0

    override fun hasScreenLock() = screenLock
    override suspend fun passes() = passes.also { asked++ }
}

/** Fails with [failure] while it is set, and answers only after [delay]. */
private class SwitchableFiles(private val files: RemoteFiles) : RemoteFiles by files {
    var failure: IOException? = null

    var delay: CompletableDeferred<Unit>? = null

    override suspend fun list(): Map<String, String> {
        delay?.await()
        failure?.let { throw it }
        return files.list()
    }
}
