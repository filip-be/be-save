package io.github.filipbe.besave

import android.content.ClipboardManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.filipbe.besave.banks.BANK_REDIRECT
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.startOn
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.format
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Serves `docs/`. */
private const val PAGES = "https://filip-be.github.io/be-save"

private const val NOT_RETURNED = "The last login to ING did not return:"

/** Banks as a User sees them. */
@Config(qualifiers = "w411dp-h3000dp")
class BanksAppTest : WholeAppTest() {
    private val everyday = FakeAccount("Konto osobiste", "PL10000000000000000000000001")
    private val holidays = FakeAccount("Konto wakacyjne", "PL10000000000000000000000002")

    init {
        banks.accounts["ING"] = listOf(everyday, holidays)
    }

    // ---- Bank accounts

    // @id:banks/bank-accounts/copies-what-to-register
    @Test
    fun `copies what to enter in each field of the registration form`() {
        open()
        openBankAccounts()
        tap("Connect a bank")

        val fields = mapOf(
            "Allowed redirect URLs (one per line)" to BANK_REDIRECT,
            "Application name" to "BeSave",
            "Application description" to "BeSave",
            "Privacy URL of the application" to "$PAGES/privacy.html",
            "Terms URL of the application" to "$PAGES/terms.html",
        )
        for ((field, content) in fields) {
            clipboard.clearPrimaryClip()
            screen.onNodeWithContentDescription("Copy for “$field”").performScrollTo().performClick()
            screen.waitUntil { copied() == content }
            if (content.startsWith(PAGES)) assertTrue(File("../docs${content.removePrefix(PAGES)}").exists())
        }
    }

    // @id:banks/bank-accounts/connects-chosen-accounts
    @Test
    fun `registers, connects a bank and imports only from the chosen account`() {
        pay(everyday, "45.00", "Kino Muza")
        pay(holidays, "900.00", "Hotel")
        open()

        openBankAccounts()
        tap("Connect a bank")
        see(BANK_REDIRECT)
        tap("Copy the certificate")
        screen.waitUntil { copied() == "certificate" }
        fill("Application id", "my-application")
        tap("Save")
        tap("ING")
        comeBackFromTheBank()

        tap("Konto osobiste")
        fill("Name in BeSave", "Codzienne")
        see("Date: ${today.withDayOfYear(1).format()}")
        tap("Import")

        see("Codzienne")
        screen.onNodeWithText("Konto wakacyjne").assertDoesNotExist()
        assertEquals(listOf("Codzienne"), ledgerOnOtherPhone().bankAccounts.values.map { it.name })
        assertEquals(listOf("Kino Muza"), ledgerOnOtherPhone().toReview.values.map { it.name })
    }

    // @id:banks/bank-accounts/asks-once-for-the-starting-date
    @Test
    fun `asks for the Starting Date only once, and lets every User change it`() {
        open()
        connect(everyday to "Codzienne")
        assertEquals(today.withDayOfYear(1), ledgerOnOtherPhone().startingDate?.day)

        tap("Choose accounts")
        see("Konto wakacyjne")
        screen.onAllNodesWithText("Date:", substring = true).assertCountEquals(0)
        goBack()

        pay(everyday, "45.00", "Kino Muza")
        everyday.payments += Payment("30.00", "Teatr", "old", bookedOn = today.withDayOfYear(1).minusDays(20))
        pickDate(from = today.withDayOfYear(1), to = today.withDayOfYear(1).minusDays(20))
        assertEquals(setOf("Kino Muza", "Teatr"), ledgerOnOtherPhone().toReview.values.map { it.name }.toSet())

        pickDate(from = today.withDayOfYear(1).minusDays(20), to = today)
        assertEquals(today, ledgerOnOtherPhone().startingDate?.day)
        assertEquals(2, ledgerOnOtherPhone().toReview.size)
    }

    // @id:banks/bank-accounts/refused-login-connects-nothing
    @Test
    fun `says that a cancelled login connected nothing, and tries again`() {
        open()
        register()
        logInTo("ING")
        model.bankRedirect = banks.logInOn(openPage!!).copy(code = null, error = "access_denied", errorDescription = "Cancelled by user")

        see("ING was not connected.")
        assertTrue(banks.sessions.isEmpty())

        logInTo("ING")
        comeBackFromTheBank()
        see("Konto osobiste")
    }

    @Test
    fun `says why the login was refused, in one short line`() {
        open()
        register()
        logInTo("ING")
        val back = banks.logInOn(openPage!!).copy(code = null, error = "server_error")
        model.bankRedirect = back.copy(errorDescription = "Try\nagain " + "x".repeat(500))
        see("ING was not connected: Try again " + "x".repeat(190))

        for (cancelled in listOf("Denied data sharing consent", null)) {
            logInTo("ING")
            model.bankRedirect = banks.logInOn(openPage!!).copy(code = null, error = "access_denied", errorDescription = cancelled)
            see("ING was not connected.")
        }
        logInTo("ING")
        model.bankRedirect = banks.logInOn(openPage!!).copy(code = null, error = "access_denied", errorDescription = "Service closed")
        see("ING was not connected: Service closed")
    }

    // @id:banks/bank-accounts/unlinked-accounts-connect-nothing
    @Test
    fun `asks to link accounts first, and connects nothing`() {
        unlinkAll()
        open()
        register()
        logInTo("ING")
        comeBackFromTheBank()

        seePart("None of the accounts is linked to your application.")
        assertTrue(model.banks.access.connections.isEmpty())
    }

    // @id:banks/bank-accounts/unlinked-accounts-connect-nothing
    @Test
    fun `keeps the Bank Connection when a renewal finds no accounts`() {
        open()
        connect(everyday to "Codzienne")
        val before = model.banks.access.connections
        unlinkAll()
        tap("Log in again")
        comeBackFromTheBank()

        seePart("None of the accounts is linked to your application.")
        assertEquals(before, model.banks.access.connections)
    }

    @Test
    fun `says that the bank has closed the accounts`() {
        banks.accounts["ING"] = listOf(everyday.apply { closed = true })
        open()
        register()
        logInTo("ING")
        comeBackFromTheBank()

        see("ING was not connected: The bank has blocked or closed all accounts that you chose there.")
    }

    // @id:banks/bank-accounts/separates-currencies
    @Test
    fun `keeps the currencies of one account apart`() {
        val iban = "PL10000000000000000000000009"
        val (zloty, euro) = listOf("PLN", "EUR").map { FakeAccount("Konto w $it", iban, it, hash = it) }
        banks.accounts["Revolut"] = listOf(zloty, euro)
        banks.rates["EUR"] = mapOf(yesterday to "4.25")
        zloty.payments += Payment("45.00", "Kino Muza", "1", bookedOn = today)
        euro.payments += Payment("20.00", "Hotel", "2", currency = "EUR", bookedOn = today)
        open()
        register()
        logInTo("Revolut")
        comeBackFromTheBank()
        see("${iban.drop(2)} · PLN")
        see("${iban.drop(2)} · EUR")
        for (account in listOf(zloty, euro)) {
            tap(account.name)
            fill("Name in BeSave", account.name, "Revolut ${account.currency}")
        }
        tap("Import")

        val names = model.ledger.bankAccounts.mapValues { it.value.name }
        val payments = model.ledger.toReview.values.map { names[it.bankAccountId] to it.name }
        assertEquals(setOf("Revolut PLN", "Revolut EUR"), names.values.toSet())
        assertEquals(listOf("Revolut EUR" to "Hotel", "Revolut PLN" to "Kino Muza"), payments.sortedBy { it.second })
    }

    @Test
    fun `ignores a way back that this phone did not ask for`() {
        open()
        register()
        logInTo("ING")
        tap("Connect a bank")

        model.bankRedirect = BankRedirect("another state", code = "ING")
        screen.waitForIdle()
        model.bankRedirect = BankRedirect("another state", code = null, error = "server_error", errorDescription = "Pay here")
        screen.waitForIdle()

        see("ING")
        screen.onAllNodesWithText("Pay here", substring = true).assertCountEquals(0)
        assertTrue(banks.sessions.isEmpty())
        comeBackFromTheBank()
        see("Konto osobiste")
    }

    @Test
    fun `finishes a login after Android closed the app`() {
        open()
        register()
        logInTo("ING")

        openAgain()
        comeBackFromTheBank()

        see("Konto osobiste")
    }

    // @id:banks/bank-accounts/renames-an-account
    @Test
    fun `renames a Bank Account that another User connected`() {
        val account = bankAccount("Codzienne", by = "Ben")
        val payment = bankTransaction("45.00", day = yesterday, bankAccount = account)
        val fuel = bankTransaction("180.00", "Orlen", day = yesterday, bankAccount = account)
        otherUserAdds(Ledger(bankAccountVersions = setOf(account)))
        otherUserAdds(payment, fuel, expense("180.00", yesterday, "paliwo", id = fuel.id, savedAt = Instant.now()))
        open()

        openBankAccounts()
        tap("Codzienne")
        fill("Name", "Wspólne")
        tap("Save")
        goBack()

        tap("Transactions")
        for (row in listOf("${yesterday.format()} · Wspólne", "${yesterday.format()} · Orlen · Wspólne")) see(row)
        screen.onAllNodesWithText("Codzienne", substring = true).assertCountEquals(0)
        assertEquals("Wspólne", ledgerOnOtherPhone().bankAccounts.values.single().name)
    }

    // @id:banks/bank-accounts/pauses-imports
    @Test
    fun `imports what was missed after a pause`() {
        open()
        connect(everyday to "Codzienne", holidays to "Wakacje")
        screen.onNodeWithContentDescription("Import from Codzienne").performClick()

        pay(everyday, "45.00", "Kino Muza")
        pay(holidays, "900.00", "Hotel")
        refresh()
        assertEquals(listOf("Hotel"), model.ledger.toReview.values.map { it.name })

        screen.onNodeWithContentDescription("Import from Codzienne").performClick()
        screen.waitForIdle()
        assertEquals(setOf("Hotel", "Kino Muza"), model.ledger.toReview.values.map { it.name }.toSet())
    }

    // @id:banks/bank-accounts/shared-account-appears-once
    @Test
    fun `finds the name that another User gave a shared account`() {
        pay(everyday, "45.00", "Kino Muza")
        open()
        connect(everyday to "Dom")
        signOutForGood()

        // Another User on another phone.
        phoneFolder.deleteRecursively()
        openAgain()
        tap("Sign in with Google")
        register()
        logInTo("ING")
        comeBackFromTheBank()
        tap("Konto osobiste")
        see("Dom")
        tap("Import")

        assertEquals(listOf("Dom"), ledgerOnOtherPhone().bankAccounts.values.map { it.name })
        assertEquals(1, ledgerOnOtherPhone().bankAccountVersions.size)
        assertEquals(1, ledgerOnOtherPhone().bankTransactions.size)
    }

    // @id:banks/bank-accounts/asks-to-renew
    @Test
    fun `asks to renew a connection that ends soon or has ended`() {
        open()
        connect(everyday to "Codzienne")
        screen.onNodeWithText("Log in to ING").assertDoesNotExist()

        for (end in listOf(Duration.ofDays(5), Duration.ofDays(-1))) {
            val endsAt = Instant.now() + end
            BankConnections(phoneFolder).run {
                open()
                change { access -> access.copy(connections = access.connections.map { it.copy(endsAt = endsAt) }) }
            }
            openAgain()
            tap("Overview")
            val endsOn = endsAt.atZone(ZoneId.systemDefault()).toLocalDate().format()
            see(
                if (end.isNegative) {
                    "The connection to ING has ended. Log in to the bank again to keep importing."
                } else {
                    "The connection to ING ends on $endsOn. Log in to the bank again to keep importing."
                }
            )

            pay(everyday, "45.00", "Kino after $end")
            tap("Log in to ING")
            comeBackFromTheBank()

            screen.onNodeWithText("Log in to ING").assertDoesNotExist()
            assertTrue(model.ledger.toReview.values.any { it.name == "Kino after $end" })
            assertEquals(listOf("Codzienne"), model.ledger.bankAccounts.values.map { it.name })
        }
    }

    @Test
    fun `asks to renew when the bank ended the session`() {
        open()
        connect(everyday to "Codzienne")
        banks.sessions.clear()

        refresh()

        see("The connection to ING has ended. Log in to the bank again to keep importing.")
    }

    // @id:banks/bank-accounts/renewal-returns-only-some
    @Test
    fun `names what a renewal did not return, until the User pauses it`() {
        renewWithout(holidays)
        tap("Pause imports")

        screen.onAllNodesWithText(NOT_RETURNED, substring = true).assertCountEquals(0)
        screen.onNodeWithText("Log in to ING").assertDoesNotExist()
        assertEquals(setOf("Codzienne", "Wakacje"), model.ledger.bankAccounts.values.map { it.name }.toSet())
    }

    // @id:banks/bank-accounts/renewal-returns-only-some
    @Test
    fun `names what a renewal did not return, until the bank returns it`() {
        renewWithout(holidays)
        holidays.linked = true
        pay(holidays, "900.00", "Hotel")
        tap("Log in to ING")
        comeBackFromTheBank()

        screen.onAllNodesWithText(NOT_RETURNED, substring = true).assertCountEquals(0)
        assertEquals(1, model.banks.access.connections.size)
        assertEquals(setOf("Kino Muza", "Hotel"), model.ledger.toReview.values.map { it.name }.toSet())
    }

    // @id:banks/bank-accounts/renews-under-a-new-name
    @Test
    fun `asks to pick a bank again that has a new name`() {
        open()
        connect(everyday to "Codzienne")
        val before = model.banks.access.connections.single().accounts.first { it.name == everyday.name }
        banks.accounts["ING Bank"] = banks.accounts.remove("ING")!!

        tap("Log in again")
        seePart("It is no longer in the list of banks")
        tap("Pick the bank again")
        tap("ING Bank")
        pay(everyday, "45.00", "Kino Muza")
        comeBackFromTheBank()

        val connection = model.banks.access.connections.single()
        assertEquals("ING Bank", connection.bank)
        assertEquals(before.importedOn, connection.accounts.first { it.id == before.id }.importedOn)
        assertTrue(connection.accounts.first { it.id == before.id }.chosen)
        assertEquals(listOf("Codzienne"), model.ledger.bankAccounts.values.map { it.name })
        assertEquals(listOf("Kino Muza"), model.ledger.toReview.values.map { it.name })
    }

    // @id:banks/bank-accounts/signing-out-ends-connections
    @Test
    fun `ends the Bank Connections when signing out`() {
        pay(everyday, "45.00", "Kino Muza")
        open()
        connect(everyday to "Codzienne")
        assertEquals(1, banks.sessions.size)

        signOutForGood()
        see("Sign in with Google")

        assertTrue(banks.sessions.isEmpty())
        val left = phoneFolder.walk().filter { it.isFile }.associate { it.name to it.readText() }
        assertEquals(mapOf("bank-connections.json" to """{"applicationId":"my-application"}"""), left)

        tap("Sign in with Google")
        pay(everyday, "30.00", "Teatr")
        refresh()
        assertEquals(listOf("Kino Muza"), model.ledger.toReview.values.map { it.name })
        assertEquals(listOf("Codzienne"), ledgerOnOtherPhone().bankAccounts.values.map { it.name })
    }

    @Test
    fun `forgets the Bank Connections when signing out without a connection`() {
        open()
        connect(everyday to "Codzienne")
        banks.close()

        signOutForGood()

        see("Sign in with Google")
        assertTrue(model.banks.access.connections.isEmpty())
    }

    @Test
    fun `brings nothing back when signing out during an import`() {
        pay(everyday, "45.00", "Kino Muza")
        open()
        connect(everyday to "Codzienne")
        val answer = CompletableDeferred<Unit>()
        remote.delay = answer
        pay(everyday, "30.00", "Teatr")
        model.refresh()

        signOutForGood()
        answer.complete(Unit)

        see("Sign in with Google")
        assertEquals(listOf("bank-connections.json"), phoneFolder.walk().filter { it.isFile }.map(File::getName).toList())
        assertTrue(model.banks.access.connections.isEmpty())
    }

    // ---- Importing

    @Test
    fun `imports when the app opens, but not again within six hours unless the User asks`() {
        open()
        connect(everyday to "Codzienne")
        pay(everyday, "45.00", "Kino Muza")

        openAgain()
        assertTrue(model.ledger.toReview.isEmpty())

        BankConnections(phoneFolder).run {
            open()
            change { it.copy(importedAt = Instant.now() - Duration.ofHours(6)) }
        }
        openAgain()
        assertEquals(1, model.ledger.toReview.size)

        pay(everyday, "30.00", "Teatr")
        refresh()
        assertEquals(2, model.ledger.toReview.size)
    }

    // @id:banks/importing/bank-allows-no-more
    @Test
    fun `waits six hours after the bank allowed no more, unless the User asks`() {
        open()
        connect(everyday to "Codzienne")
        pay(everyday, "45.00", "Kino Muza")
        banks.errors["ING"] = "ASPSP_RATE_LIMIT_EXCEEDED"
        refresh()
        seePart("ING: The bank allows no more imports for now. BeSave tries again later.")

        banks.errors.clear()
        val imports = banks.imports
        openAgain()
        assertEquals(imports, banks.imports)

        refresh()
        assertEquals(1, model.ledger.toReview.size)
        screen.onAllNodesWithText("allows no more", substring = true).assertCountEquals(0)
    }

    @Test
    fun `sends the User to the bank when it wants something`() {
        open()
        connect(everyday to "Codzienne")
        banks.errors["ING"] = "ASPSP_PSU_ACTION_REQUIRED"
        refresh()
        seePart("ING: The bank needs something from you first.")
    }

    @Test
    fun `does not import before the Ledger has synced`() {
        open()
        connect(everyday to "Codzienne")
        pay(everyday, "45.00", "Kino Muza")
        remote.failure = NoConnectionException(Exception())

        refresh()

        assertTrue(model.ledger.toReview.isEmpty())
    }

    // @id:banks/importing/older-may-be-missing
    @Test
    fun `offers a new login when older payments may be missing`() {
        val longAgo = today.withDayOfYear(1).minusDays(100)
        everyday.payments += Payment("45.00", "Kino Muza", "1", bookedOn = longAgo)
        open()
        connect(everyday to "Codzienne")
        openAgainHoursAfterTheLogin()
        banks.leaveOutOlder += "ING"
        model.startOn(longAgo.minusDays(10))
        seePart("ING may have left out payments older than 90 days")
        assertTrue(model.ledger.toReview.isEmpty())

        banks.leaveOutOlder.clear()
        tap("Log in to ING")
        comeBackFromTheBank()
        screen.onAllNodesWithText("may have left out", substring = true).assertCountEquals(0)
        assertEquals(1, model.ledger.toReview.size)
    }

    // @id:banks/importing/one-bank-fails
    @Test
    fun `says which bank failed`() {
        banks.accounts["Alior"] = listOf(FakeAccount("Konto wspólne", "PL10000000000000000000000003").also { pay(it, "45.00", "Kino Muza") })
        open()
        connect(everyday to "Codzienne")
        banks.errors["ING"] = "ASPSP_ERROR"
        connect(banks.accounts.getValue("Alior").single() to "Wspólne", bank = "Alior")

        see("Some banks could not be imported. BeSave will try again next time.\nING: Enable Banking answered 400 ASPSP_ERROR")
        assertEquals(listOf("Kino Muza"), model.ledger.toReview.values.map { it.name })

        banks.errors.clear()
        refresh()
        screen.onAllNodesWithText("Some banks", substring = true).assertCountEquals(0)
    }

    // @id:banks/importing/converts-other-currencies
    @Test
    fun `shows the original amount`() {
        otherUserAdds(bankTransaction("20.00", "Hotel", currency = "EUR", amountPLN = "85.00", day = yesterday))
        open()
        tap("Transactions")
        tap("Hotel")
        tap("85.00 PLN")
        see("20.00 EUR")
        goBack()
        pickCategory("Wakacje i podróże")
        tap("Save")

        tap("Wakacje i podróże")
        see("85.00 PLN")
        see("20.00 EUR")
    }

    // @id:banks/importing/currency-without-a-rate
    @Test
    fun `takes a typed amount for a currency without a rate`() {
        otherUserAdds(bankTransaction("20.00", "Hotel", currency = "XYZ", amountPLN = null, day = yesterday))
        open()
        tap("Transactions")
        tap("20.00 XYZ")
        pickCategory("Wakacje i podróże")
        tap("Save")
        see("Enter an amount, such as 42.50")
        fill("Amount in PLN", "31.40")
        tap("Save")

        assertEquals("31.40", expensesOnOtherPhone().single().amountPLN.toString())
    }

    // ---- Missing names

    // @id:banks/missing-names/gets-names
    @Test
    fun `gets the missing names of one month`() {
        val (november, december) = twoMonths
        otherUserAdds(expense("50.00", november, "paliwo").copy(merchant = "Orlen"))
        everyday.payments += nameless("180.00", "Orlen", november)
        everyday.payments += nameless("45.00", "Kino Muza", november)
        everyday.payments += nameless("30.00", "Teatr", december)
        openNameless()
        assertEquals("Importing asks for no names", 0, banks.detailsAsked)
        tap("Get 2 missing names")

        assertEquals(mapOf("45.00" to "Kino Muza", "30.00" to ""), waitingOnOtherPhone())
        assertEquals("paliwo", expensesOnOtherPhone().single { it.amountPLN.toString() == "180.00" }.categoryId)
        screen.onNodeWithText("Get 2 missing names").assertDoesNotExist()
        see("Get 1 missing name")
        tap("180.00 PLN")
        see("The bank told the name when asked")
        see("BeSave recognised it")
    }

    // @id:banks/missing-names/goes-on-after-an-interruption
    @Test
    fun `keeps the names it got before the connection broke, and goes on later`() {
        val (november) = twoMonths
        for (name in listOf("Kino Muza", "Teatr")) everyday.payments += nameless("45.00", name, november)
        openNameless()
        banks.detailsUntilBreak = 1
        tap("Get 2 missing names")

        seePart("Getting names from ING didn't work")
        assertEquals(1, ledgerOnOtherPhone().toReview.values.count { it.name.isEmpty() })
        banks.detailsUntilBreak = Int.MAX_VALUE
        tap("Get 1 missing name")
        assertEquals(setOf("Kino Muza", "Teatr"), ledgerOnOtherPhone().toReview.values.map { it.name }.toSet())
        assertEquals(3, banks.detailsAsked)
        screen.onAllNodesWithText("Getting names", substring = true).assertCountEquals(0)
    }

    // @id:banks/missing-names/new-login-helps
    @Test
    fun `goes on after a new login, with what the bank calls the payments then`() {
        val (november) = twoMonths
        everyday.payments += nameless("45.00", "Kino Muza", november)
        openNameless()
        banks.tellNoDetails += "ING"
        tap("Get 1 missing name")
        see("ING refused to tell the missing names. A new login may help.")
        screen.onNodeWithText("Get 1 missing name").assertDoesNotExist()

        banks.tellNoDetails.clear()
        tap("Log in to ING to get 1 missing name")
        comeBackFromTheBank()

        assertEquals(mapOf("45.00" to "Kino Muza"), waitingOnOtherPhone())
        screen.onAllNodesWithText("refused", substring = true).assertCountEquals(0)
    }

    // @id:banks/missing-names/bank-never-tells
    @Test
    fun `stops offering names that the bank never tells`() {
        val (november) = twoMonths
        everyday.payments += nameless("45.00", "Kino Muza", november)
        openNameless()
        banks.tellNoDetails += "ING"
        tap("Get 1 missing name")
        tap("Log in to ING to get 1 missing name")
        comeBackFromTheBank()

        see("ING refused again, so its missing names stay missing. The bank's own app may show them.")
        goBack()
        tap("Transactions")
        see("45.00 PLN")
        screen.onAllNodesWithText("missing name", substring = true).assertCountEquals(1) // Only what the banner says.
    }

    // @id:banks/missing-names/login-is-too-old
    @Test
    fun `offers a login again if the last one was hours ago`() {
        val (november) = twoMonths
        everyday.payments += nameless("45.00", "Kino Muza", november)
        openNameless()
        banks.tellNoDetails += "ING"
        tap("Get 1 missing name")
        openBankAccounts()
        tap("Log in again")
        comeBackFromTheBank()

        openAgainHoursAfterTheLogin()
        tap("Transactions")
        tap("Get 1 missing name")
        see("ING refused to tell the missing names. A new login may help.")

        banks.tellNoDetails.clear()
        tap("Log in to ING to get 1 missing name")
        comeBackFromTheBank()
        assertEquals(mapOf("45.00" to "Kino Muza"), waitingOnOtherPhone())
    }

    // @id:banks/missing-names/bank-does-not-know
    @Test
    fun `does not ask again for a name that the bank does not know`() {
        everyday.payments += nameless("45.00", "", yesterday)
        openNameless()
        tap("Get 1 missing name")
        assertEquals(1, banks.detailsAsked)

        refresh()

        assertEquals(mapOf("45.00" to ""), waitingOnOtherPhone())
        screen.onAllNodesWithText("missing name", substring = true).assertCountEquals(0)
    }

    // @id:banks/missing-names/one-not-found
    @Test
    fun `gets the other names if the bank cannot find one of the payments`() {
        val (november, december) = twoMonths
        everyday.payments += nameless("45.00", "Kino Muza", november)
        everyday.payments += nameless("180.00", "Orlen", november)
        everyday.payments += nameless("30.00", "Teatr", december)
        banks.notFound += "ref Kino Muza"
        openNameless()
        tap("Get 2 missing names")
        see("ING refused to tell the missing names. A new login may help.")
        screen.onAllNodesWithText("Log in to ING to get", substring = true).onLast().performScrollTo().performClick()
        comeBackFromTheBank()

        assertEquals(mapOf("45.00" to "", "180.00" to "Orlen", "30.00" to ""), waitingOnOtherPhone())
        goBack()
        tap("Transactions")
        see("Get 1 missing name")
        screen.onAllNodesWithText("refused", substring = true).assertCountEquals(0)
    }

    // ---- Reviewing

    // @id:banks/reviewing/becomes-an-expense
    // @id:banks/importing/names-the-bank
    @Test
    fun `makes an Expense of a payment to a new Merchant`() {
        val account = bankAccount("Codzienne")
        otherUserAdds(Ledger(bankAccountVersions = setOf(account)))
        otherUserAdds(bankTransaction("45.00", "Kino Muza", day = yesterday, bankAccount = account, description = "Zakup kartą"))
        open()

        tap("Transactions")
        see("To review (1)")
        tap("Kino Muza")
        tap("45.00 PLN")
        see("Zakup kartą")
        goBack()
        pickCategory("Wyjścia")
        tap("Save")

        screen.onAllNodesWithText("To review", substring = true).assertCountEquals(0)
        see("${yesterday.format()} · Kino Muza · Codzienne")
        tap("Wyjścia")
        for (detail in listOf("45.00 PLN", "Codzienne · ING", "Imported from ING, which booked it on ${yesterday.format()}", "Zakup kartą", "Kind: To review → Expense")) see(detail)
        assertEquals("45.00", expensesOnOtherPhone().single().amountPLN.toString())
    }

    // @id:categories/managing-categories/adds-while-picking
    @Test
    fun `adds a Category during a Review`() {
        otherUserAdds(bankTransaction("45.00", "Kino Muza", day = yesterday))
        open()
        tap("Transactions")
        tap("Kino Muza")
        pickNewCategory("Kino", group = "Rozrywka")
        tap("Save")

        val expense = ledgerOnOtherPhone().run { expenses.values.single().let { it.amountPLN.toString() to categories.getValue(it.categoryId!!).name } }
        assertEquals("45.00" to "Kino", expense)
    }

    // @id:banks/reviewing/incoming-money
    @Test
    fun `makes a Refund of money that came back`() {
        otherUserAdds(jacket.copy(date = yesterday), expense("90.00", today, "prezenty").copy(merchant = "Zalando"), moneyFromZalando)
        open()
        reviewMoneyFromZalando()

        tap("Refund")
        tap("Prezenty") // The latest one is suggested.
        tap("Ubrania i obuwie")
        tap("Save")

        tap("200.00 PLN")
        see("80.00 PLN of 200.00 PLN came back")
    }

    // @id:banks/reviewing/incoming-money
    @Test
    fun `says where to make a Refund of money from a name that BeSave does not know`() {
        otherUserAdds(jacket, bankTransaction("80.00", "ZALANDO SE", Direction.In, day = today))
        open()
        reviewMoneyFromZalando()

        seePart("Is it a Refund, or already in the transaction ledger?")
        tap("+80.00 PLN")
        tap("Refund")
        tap("Pick the Expense it belongs to")
        tap("Ubrania i obuwie")
        tap("Save")

        assertEquals(1, refundsOnOtherPhone().size)
        screen.onAllNodesWithText("To review", substring = true).assertCountEquals(0)
    }

    // @id:banks/reviewing/incoming-money
    @Test
    fun `makes an Income of money that came in`() {
        otherUserAdds(jacket, moneyFromZalando)
        open()
        reviewMoneyFromZalando()

        tap("Income")
        pickCategory("Odsetki")
        tap("Save")

        tap("Overview")
        see("Przychody")
        see("80.00 PLN")
    }

    // @id:banks/reviewing/incoming-money
    @Test
    fun `makes an Own Transfer of money that only moved`() {
        otherUserAdds(jacket, moneyFromZalando)
        open()
        reviewMoneyFromZalando()

        tap("Own Transfer")
        tap("Save")

        see("Own Transfer")
        see("+80.00 PLN")
        tap("Overview")
        screen.onNodeWithText("80.00 PLN").assertDoesNotExist()
        screen.onNodeWithText("Przychody").assertDoesNotExist()
        screen.onAllNodesWithText("200.00 PLN").assertCountEquals(2) // The total and the group.
    }

    // @id:transactions/manual-entry/needs-a-merchant
    @Test
    fun `asks for a Merchant of a payment without a name`() {
        otherUserAdds(bankTransaction("45.00", day = yesterday))
        open()
        tap("Transactions")
        tap("45.00 PLN")
        pickCategory("Wyjścia")
        tap("Save")
        see("Pick a Merchant")
        assertTrue(expensesOnOtherPhone().isEmpty())

        addMerchant("Kino Muza")
        tap("Save")
        assertEquals("Kino Muza", expensesOnOtherPhone().single().merchant)
    }

    // @id:transactions/income/needs-a-payer
    @Test
    fun `asks for a Payer of money without a name`() {
        otherUserAdds(bankTransaction("45.00", direction = Direction.In, day = yesterday))
        open()
        tap("Transactions")
        tap("+45.00 PLN")
        pickCategory("Odsetki")
        tap("Save")
        see("Pick a Payer")
        assertTrue(incomesOnOtherPhone().isEmpty())

        addPayer("Bank")
        tap("Save")
        assertEquals("Bank", incomesOnOtherPhone().single().payer)
    }

    // @id:banks/reviewing/decides-all-with-the-same-name
    @Test
    fun `shows all payments to a new Merchant and decides them at once`() {
        otherUserAdds(*threeTo("Kino Muza"))
        open()
        tap("Transactions")
        see("3 Bank Transactions · ${yesterday.format()}")
        see("6.00 PLN")
        tap("Kino Muza")
        for (amount in listOf("1.00 PLN", "2.00 PLN", "3.00 PLN")) see(amount)
        tap("Save")
        see("Pick a Category")
        pickCategory("Wyjścia")
        tap("Save")

        screen.onAllNodesWithText("To review", substring = true).assertCountEquals(0)
        assertEquals(mapOf("1.00" to "wyjscia", "2.00" to "wyjscia", "3.00" to "wyjscia"), categoriesOnOtherPhone())
        otherUserAdds(bankTransaction("4.00", "Kino Muza"))
        refresh()
        assertEquals("wyjscia", categoriesOnOtherPhone()["4.00"])
    }

    // @id:banks/reviewing/most-payments-first
    @Test
    fun `lists the Merchant with the most payments first`() {
        otherUserAdds(bankTransaction("9.00", "Teatr", day = today), *threeTo("Kino Muza"), bankTransaction("8.00", day = today))
        open()
        tap("Transactions")

        val tops = listOf("Kino Muza", "Teatr", "No name").map { screen.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
        see("1 Bank Transaction · ${today.format()}")
    }

    // @id:banks/reviewing/decides-one-separately
    @Test
    fun `decides one payment to a new Merchant separately`() {
        otherUserAdds(*threeTo("Decathlon"))
        open()
        tap("Transactions")
        tap("Decathlon")
        tap("2.00 PLN")
        see("Decides only this one.")
        pickCategory("Prezenty")
        tap("Save")
        assertEquals(mapOf("2.00" to "prezenty"), categoriesOnOtherPhone())

        screen.onNodeWithText("2.00 PLN").assertDoesNotExist()
        tap("3.00 PLN")
        tap("Already in the transaction ledger")
        tap("Dismiss")
        pickCategory("Hobby")
        tap("Save")

        assertEquals(mapOf("1.00" to "hobby", "2.00" to "prezenty"), categoriesOnOtherPhone())
        assertEquals("hobby", (ledgerOnOtherPhone().recognise(bankTransaction("5.00", "Decathlon")) as Expense).categoryId)
    }

    // @id:banks/reviewing/separate-decision-teaches-nothing
    @Test
    fun `leaves the name at the bank alone when one payment goes to another Merchant`() {
        otherUserAdds(expense("20.00", yesterday, "prezenty").copy(merchant = "Lidl"), *threeTo("Decathlon"))
        open()
        tap("Transactions")
        tap("Decathlon")
        tap("2.00 PLN")
        tap("Merchant: Decathlon")
        tap("Lidl")
        see("Category: Prezenty")
        tap("Save")

        see("Merchant: Decathlon")
        assertEquals(listOf("Lidl", "Lidl"), expensesOnOtherPhone().map { it.merchant })
        assertEquals(2, ledgerOnOtherPhone().toReview.size)
    }

    // @id:banks/reviewing/reviews-a-payer
    @Test
    fun `decides all money from a new Payer at once`() {
        otherUserAdds(*threeTo("Pracodawca", Direction.In), *threeTo("Moje konto", Direction.In))
        open()
        tap("Transactions")
        tap("Pracodawca")
        screen.onNodeWithText("Refund").assertDoesNotExist()
        screen.onNodeWithText("Always ask me").assertDoesNotExist()
        pickCategory("Wynagrodzenie")
        tap("Save")
        tap("Moje konto")
        tap("Own Transfer")
        screen.onNodeWithText("Category").assertDoesNotExist()
        tap("Save")

        assertEquals(List(3) { "Pracodawca" to "wynagrodzenie" }, incomesOnOtherPhone().map { it.payer to it.categoryId })
        assertEquals(3, ledgerOnOtherPhone().ownTransfers.size)
    }

    // @id:transactions/income/takes-the-payers-category
    @Test
    fun `picks a known Payer for a new name at the bank`() {
        otherUserAdds(income("1.00", yesterday, payer = "Pracodawca"), *threeTo("PRACA SP Z O O", Direction.In))
        open()
        tap("Transactions")
        tap("PRACA SP Z O O")
        tap("Payer: PRACA SP Z O O")
        tap("Pracodawca")
        see("Category: Wynagrodzenie")
        tap("Save")

        assertEquals(List(4) { "Pracodawca" to "wynagrodzenie" }, incomesOnOtherPhone().map { it.payer to it.categoryId })
    }

    // @id:banks/reviewing/similar-names-together
    @Test
    fun `gives a new Merchant the similar names that the User ticks`() {
        otherUserAdds(*threeTo("ZABKA Z1"), bankTransaction("7.00", "ZABKA Z2"), bankTransaction("8.00", "Zabka Polska Fundacja"))
        open()
        tap("Transactions")
        tap("ZABKA Z1")
        screen.onNodeWithText("7.00 PLN").assertDoesNotExist()
        tap("ZABKA Z2 (1)")
        see("7.00 PLN")
        tap("Merchant: ZABKA Z1")
        addMerchantToList("Żabka")
        pickCategory("Zakupy spożywcze")
        tap("Save")

        val ledger = ledgerOnOtherPhone()
        assertEquals(List(4) { "Żabka" to "zakupy-spozywcze" }, ledger.expenses.values.map { it.merchant to it.categoryId })
        assertEquals(1, ledger.merchantVersions.size)
        assertEquals(mapOf("8.00" to "Zabka Polska Fundacja"), waitingOnOtherPhone())
    }

    // @id:banks/reviewing/money-back-one-by-one
    @Test
    fun `says how many others an Income or a Refund from a Merchant decides`() {
        otherUserAdds(jacket.copy(date = yesterday), *threeTo("Zalando", Direction.In))
        open()
        tap("Transactions")
        tap("+1.00 PLN")
        tap("Income")
        see("Also decides 2 others from Zalando")
        tap("Refund")
        screen.onAllNodesWithText("Also decides", substring = true).assertCountEquals(0)
        tap("Save")
        assertEquals(2, ledgerOnOtherPhone().toReview.size)

        tap("+2.00 PLN")
        tap("Income")
        see("Also decides 1 other from Zalando")
        pickCategory("Odsetki")
        tap("Save")
        assertEquals(List(2) { "odsetki" }, incomesOnOtherPhone().map { it.categoryId })
        assertTrue(ledgerOnOtherPhone().toReview.isEmpty())
    }

    // @id:banks/reviewing/settles-what-still-waits
    @Test
    fun `makes Expenses of what waits when another User decides about its Merchant`() {
        otherUserAdds(*threeTo("Kino Muza"))
        open()
        tap("Transactions")
        tap("Kino Muza")

        otherUserAdds(expense("9.00", today, "wyjscia", by = "Ben", savedAt = Instant.now()).copy(merchant = "Kino Muza"))
        leaveFor(Duration.ofSeconds(1))

        screen.onAllNodesWithText("To review", substring = true).assertCountEquals(0)
        tap("3.00 PLN")
        see("BeSave recognised it")
        assertEquals(4, categoriesOnOtherPhone().size)
    }

    // @id:banks/reviewing/changes-others-if-asked
    @Test
    fun `asks during a Review whether to change others too`() {
        otherUserAdds(*decathlon, bankTransaction("7.00", "DECATHLON SPORT", day = yesterday))
        open()
        tap("Transactions")
        tap("7.00 PLN")
        tap("Decathlon")
        giveHobbyAndChangeOnlyUbrania(before = "Category: Ubrania i obuwie")
    }

    // @id:banks/reviewing/changes-others-if-asked
    @Test
    fun `asks after an edit whether to change others too`() {
        otherUserAdds(*decathlon, expense("7.00", yesterday, "wyjscia").copy(merchant = "Decathlon"))
        open()
        tap("Transactions")
        tap("7.00 PLN")
        tap("Edit")
        giveHobbyAndChangeOnlyUbrania(before = "Category: Wyjścia")
    }

    // @id:banks/reviewing/leaves-others-alone
    @Test
    fun `leaves the others alone if only this one is different, and asks only about a new Category`() {
        val (payment, imported, typedIn) = decathlon
        otherUserAdds(payment, imported, (typedIn as Expense).copy(categoryId = "ubrania-i-obuwie"))
        open()
        tap("Transactions")
        tap("20.00 PLN")
        tap("Edit")
        fill("Amount in PLN", "21")
        tap("Save")
        screen.onNodeWithText("Only this one?").assertDoesNotExist()

        tap("Edit")
        tap("Category: Ubrania i obuwie")
        tap("Hobby")
        tap("Save")
        see("Only this one?")
        tap("Only this one")
        assertEquals(mapOf("10.00" to "ubrania-i-obuwie", "21.00" to "hobby"), categoriesOnOtherPhone())
        assertEquals("ubrania-i-obuwie", (ledgerOnOtherPhone().recognise(bankTransaction("5.00", "Decathlon")) as Expense).categoryId)
    }

    // @id:banks/reviewing/dismisses-what-is-already-there
    @Test
    fun `dismisses a payment that was typed in earlier`() {
        open()
        connect(everyday to "Codzienne")
        otherUserAdds(expense("45.00", today, "wyjscia"))
        pay(everyday, "45.00", "Kino Muza")
        refresh()
        goBack()
        tap("Transactions")

        tap("Kino Muza")
        seePart("Is it already in the transaction ledger?")
        tap("45.00 PLN")
        tap("Already in the transaction ledger")
        see("It will not be counted, and it does not come back with the next import.")
        tap("Dismiss")
        refresh()

        screen.onAllNodesWithText("To review", substring = true).assertCountEquals(0)
        screen.onAllNodesWithText("45.00 PLN").assertCountEquals(1)
        assertTrue(ledgerOnOtherPhone().toReview.isEmpty())
    }

    // @id:banks/reviewing/changes-an-earlier-decision
    @Test
    fun `changes an imported Expense to an Own Transfer`() {
        val payment = bankTransaction("300.00", "Kantor", day = today)
        val decision = expense("300.00", today, "inne", id = payment.id, savedAt = Instant.now().minusSeconds(60))
        otherUserAdds(payment, decision.copy(addedAt = payment.addedAt, merchant = "Kantor", replaces = payment.version))
        open()
        screen.onAllNodesWithText("300.00 PLN").assertCountEquals(2) // The total and the group.

        tap("Transactions")
        tap("300.00 PLN")
        tap("Edit")
        tap("Own Transfer")
        tap("Save")
        tap("From now on")

        see("Kind: Expense → Own Transfer")
        goBack()
        screen.onAllNodesWithText("300.00 PLN").assertCountEquals(1)
        tap("Overview")
        see("Nothing was recorded in this Period")
    }

    @Test
    fun `corrects an imported Expense, and saves nothing if it stays the same`() {
        val payment = bankTransaction("300.00", "Kino Muza", day = yesterday)
        otherUserAdds(payment, expense("300.00", yesterday, "wyjscia", id = payment.id, savedAt = Instant.now().minusSeconds(60)))
        open()
        tap("Transactions")
        tap("300.00 PLN")

        tap("Edit")
        tap("Save")
        assertEquals(1, model.ledger.expenseVersions.size)

        tap("Edit")
        fill("Amount in PLN", "299")
        tap("Save")
        see("Amount: 300.00 PLN → 299.00 PLN")
        assertEquals("299.00", expensesOnOtherPhone().single().amountPLN.toString())
    }

    @Test
    fun `can still decide about a Refund whose Expense disappears meanwhile`() {
        val moneyBack = moneyFromZalando
        val refund = refund("80.00", of = jacket, date = today, savedAt = Instant.now().minusSeconds(60))
        otherUserAdds(jacket, moneyBack, refund.copy(id = moneyBack.id, addedAt = moneyBack.addedAt, replaces = moneyBack.version))
        open()
        tap("Transactions")
        tap("+80.00 PLN")
        tap("Edit")

        otherUserAdds(jacket.copy(version = newId(), replaces = jacket.version, savedAt = Instant.now(), deleted = true))
        leaveFor(Duration.ofSeconds(1))
        see("Pick the Expense it belongs to")

        tap("Own Transfer")
        tap("Save")
        assertEquals(1, model.ledger.ownTransfers.size)
    }

    @Test
    fun `keeps an Expense an Expense while it has Refunds`() {
        val payment = bankTransaction("300.00", "Zalando", day = yesterday)
        val expense: Expense = expense("300.00", yesterday, id = payment.id)
        otherUserAdds(payment, expense.copy(savedAt = Instant.now()), refund("20.00", of = expense, date = today))
        open()
        tap("Transactions")
        tap("300.00 PLN")
        tap("Edit")

        see("Money came back for it, so it stays an Expense while it has Refunds.")
        screen.onNodeWithText("Own Transfer").assertDoesNotExist()
    }

    @Test
    fun `deletes an Own Transfer`() {
        val payment = bankTransaction("300.00", "Kantor", day = yesterday)
        otherUserAdds(payment)
        open()
        tap("Transactions")
        tap("Kantor")
        tap("Own Transfer")
        tap("Save")

        tap("Own Transfer")
        tap("Delete")
        see("Delete this Own Transfer?")
        screen.onAllNodesWithText("Delete")[1].performClick()

        see("No Transactions yet")
        assertFalse(payment.id in ledgerOnOtherPhone().toReview)
    }

    // @id:banks/reviewing/any-user-reviews
    @Test
    fun `shows what another User decided about my import`() {
        open()
        connect(everyday to "Codzienne")
        pay(everyday, "45.00", "Kino Muza")
        refresh()
        val payment = ledgerOnOtherPhone().toReview.values.single()

        val decision = expense("45.00", today, "wyjscia", by = "Ben", id = payment.id, savedAt = Instant.now())
        otherUserAdds(decision.copy(addedAt = payment.addedAt, replaces = payment.version, merchant = "Kino Muza"))
        model.sync()

        assertNull(model.ledger.toReview[payment.id])
        goBack()
        tap("Transactions")
        tap("Wyjścia")
        seePart("Ben changed it on")
    }

    // ---- What a User does

    private val jacket = expense("200.00", today, "ubrania-i-obuwie").copy(merchant = "Zalando")
    private val moneyFromZalando = bankTransaction("80.00", "Zalando", Direction.In, day = today)

    private fun threeTo(name: String, direction: Direction = Direction.Out) =
        Array(3) { bankTransaction("${it + 1}.00", name, direction, day = yesterday) }

    /** An imported Expense and one typed in by hand. */
    private val decathlon = bankTransaction("10.00", "Decathlon", day = yesterday).let {
        arrayOf(
            it,
            expense("10.00", yesterday, "ubrania-i-obuwie", id = it.id).copy(merchant = "Decathlon", replaces = it.version, savedAt = Instant.now().minusSeconds(60)),
            expense("20.00", yesterday, "prezenty").copy(merchant = "Decathlon"),
        )
    }

    private fun giveHobbyAndChangeOnlyUbrania(before: String) {
        tap(before)
        tap("Hobby")
        tap("Save")
        see("Prezenty (1)")
        tap("Ubrania i obuwie (1)")
        tap("From now on")

        assertEquals(mapOf("7.00" to "hobby", "10.00" to "hobby", "20.00" to "prezenty"), categoriesOnOtherPhone())
        openAgain()
        tap("Transactions")
        tap("10.00 PLN")
        see("Category: Ubrania i obuwie → Hobby")
    }

    private fun categoriesOnOtherPhone() = expensesOnOtherPhone().associate { it.amountPLN.toString() to it.categoryId }

    private fun openAgainHoursAfterTheLogin() {
        BankConnections(phoneFolder).run {
            open()
            change { access -> access.copy(connections = access.connections.map { it.copy(loggedInAt = Instant.now() - Duration.ofHours(14)) }) }
        }
        openAgain()
    }

    /** Two months in the past, whatever today is. */
    private val twoMonths = listOf(2L, 1L).map { today.minusMonths(it).withDayOfMonth(10) }

    /** A payment whose name the bank tells only when asked. */
    private fun nameless(amount: String, name: String, day: LocalDate) =
        Payment(amount, reference = "ref $name", bookedOn = day, nameInDetails = name)

    /** Imports what the bank has, and opens the list. */
    private fun openNameless() {
        otherUserAdds(Ledger().startOn(today.minusMonths(3), "Ben", Instant.now()))
        open()
        connect(everyday to "Codzienne")
        goBack()
        tap("Transactions")
    }

    private fun waitingOnOtherPhone() = ledgerOnOtherPhone().toReview.values.associate { it.amount.toString() to it.name }

    private fun reviewMoneyFromZalando() {
        tap("Transactions")
        tap("+80.00 PLN")
    }

    private fun pay(account: FakeAccount, amount: String, name: String) {
        account.payments += Payment(amount, name, reference = "$name ${account.payments.size}", bookedOn = today)
    }

    private fun unlinkAll() = banks.accounts.values.flatten().forEach { it.linked = false }

    /** Renews a connection that has ended, and sees what is missing. */
    private fun renewWithout(account: FakeAccount) {
        open()
        connect(everyday to "Codzienne", holidays to "Wakacje")
        banks.sessions.clear()
        refresh()
        account.linked = false
        pay(everyday, "45.00", "Kino Muza")
        tap("Log in to ING")
        comeBackFromTheBank()

        seePart("$NOT_RETURNED Wakacje. ")
        screen.onAllNodesWithText("has ended", substring = true).assertCountEquals(0)
        assertEquals(listOf("Kino Muza"), model.ledger.toReview.values.map { it.name })
    }

    private val clipboard get() = screen.activity.getSystemService(ClipboardManager::class.java)

    private fun copied() = clipboard.primaryClip?.getItemAt(0)?.text

    private fun openBankAccounts() {
        screen.onNodeWithContentDescription("More").performClick()
        tap("Bank Accounts")
    }

    private fun register() {
        model.banks.register("my-application")
        openBankAccounts()
    }

    /** From the list of Bank Accounts to the bank's page. */
    private fun logInTo(bank: String) {
        openPage = null
        tap("Connect a bank")
        tap(bank)
    }

    private fun comeBackFromTheBank() {
        model.bankRedirect = banks.logInOn(openPage!!)
        screen.waitForIdle()
    }

    /** Connects a bank and stays at the list of Bank Accounts. */
    private fun connect(vararg chosen: Pair<FakeAccount, String>, bank: String = "ING") {
        if (model.banks.access.applicationId == null) register()
        logInTo(bank)
        comeBackFromTheBank()
        for ((account, name) in chosen) {
            tap(account.name)
            fill("Name in BeSave", account.name, name)
        }
        tap("Import")
    }

    private fun signOutForGood() {
        goBack()
        signOut()
        screen.onNodeWithText("Sign out").performClick()
    }

    private fun refresh() {
        model.refresh()
        screen.waitForIdle()
    }
}
