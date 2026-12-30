package io.github.filipbe.besave.settings.triallog

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.filipbe.besave.FakeAccount
import io.github.filipbe.besave.Payment
import io.github.filipbe.besave.WholeAppTest
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.basket
import io.github.filipbe.besave.orders.allegroEmail
import io.github.filipbe.besave.orders.payUNotice
import io.github.filipbe.besave.orders.shopEmail
import io.github.filipbe.besave.transactions.Direction
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

/** What a User's trial leaves in the log. Names, amounts and everything else are made up. */
@Config(qualifiers = "w411dp-h3000dp")
class TrialLogTest : WholeAppTest() {
    private val paidOn = today.minusDays(2)
    private val moments = Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{3}""")

    /** An event and `fact=value` pairs, as the doc says. */
    private val line = Regex("""${moments.pattern} [a-z][a-z-]*( [a-z0-9-]+=[A-Za-z0-9._:<-]+)*""")

    @Before
    fun startApp() = TrialLog.open(screen.activity)

    @After
    fun stop() = TrialLog.switch(on = false)

    // @id:settings/trial-log/off-by-default
    @Test
    fun `records nothing until the User asks for it`() {
        otherUserAdds(payment("20.00", "Kiosk"), payment("30.00", "Alfa"))
        openTransactions("kiosk" to "Prezenty", "alfa" to "Hobby")
        tap("Accept: Prezenty")
        assertNull(log())

        openSettings()
        switch().assertIsOff()
        screen.onNodeWithText("Share the log").assertDoesNotExist()
        switch().performScrollTo().performClick()
        switch().assertIsOn()
        assertEquals("started", events().single())
        assertTrue(lines("started").single().contains(Regex(""" version=\S+ build=debug phone=\S+ android=\d+ memory-mb=\d+ free-mb=\d+$""")))

        goBack()
        tap("Accept: Hobby")
        assertDecided("suggested=expense sure=yes", "first=hobby:0.950", "answer=same via=one-tap")
    }

    // @id:settings/trial-log/records-decisions
    @Test
    fun `compares what the User saves with what BeSave suggested`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("45.00", "Kino Muza"), payment("30.00", "Kino Muza"), payment("12.00", "Piekarnia"), payment("9.00", "Zakątek"), payment("8.00", "Kram"), payment("7.00", "Oszczędności"), payment("6.00", "Bez niczego"))
        answer { state, name ->
            when {
                "kino" in state -> mapOf("Wyjścia" to 0.95)
                "piekarnia" in state -> mapOf("Zakupy" to 0.93)
                else -> mapOf("Prezenty" to 0.5, "Hobby" to 0.3, "Leki" to 0.1)
            }.filterKeys(name::startsWith).values.firstOrNull()
        }
        openTransactions()

        tap("Accept: Wyjścia")
        assertDecided("merchant=1 payments=2 decided=2 way=out suggested=expense sure=yes basis=name kind=0.990 first=wyjscia:0.950", "is-service=0.010 saved=expense:wyjscia answer=same via=one-tap")
        assertTrue(lines("accepted").single().endsWith("accepted listed=1 accepted=1"))

        for ((name, category, answer) in listOf(Triple("Zakątek", "Hobby", "second"), Triple("Kram", "Leki", "third"), Triple("Bez niczego", "Ubrania i obuwie", "other-category"))) {
            tap(name)
            if (category == "Ubrania i obuwie") pickCategory(category) else tap(category)
            tap("Save")
            assertDecided("payments=1 decided=1 way=out suggested=expense sure=no basis=name kind=0.990 first=prezenty:0.500 second=hobby:0.300 third=leki:0.100", "saved=expense:${category.lowercase().replace(" ", "-")} answer=$answer via=review")
        }
        tap("Oszczędności")
        tap("Own Transfer")
        tap("Save")
        assertDecided("suggested=expense sure=no", "saved=own-transfer answer=other-kind via=review")
    }

    // @id:settings/trial-log/records-decisions
    @Test
    fun `tells several accepted at once, one decided by itself and always asking apart`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("45.00", "Alfa"), payment("30.00", "Barka"), payment("1.00", "Cukier"), payment("2.00", "Cukier"), payment("3.00", "Shopee"))
        decisionModel.knows("alfa" to "Prezenty", "barka" to "Prezenty", "cukier" to "Hobby", "shopee" to "Hobby", services = setOf("shopee"))
        openTransactions()

        tap("Cukier")
        tap("1.00 PLN")
        pickCategory("Prezenty")
        tap("Save")
        assertDecided("payments=2 decided=1", "saved=expense:prezenty answer=other-category via=one-by-one")
        goBack()
        tap("Shopee")
        tap("Save")
        assertDecided("suggested=always-ask sure=no rule=always-ask", "is-service=0.975 saved=always-ask answer=same via=review")
        goToList()

        tap("Accept 3 Suggestions")
        tap("Accept")
        assertTrue(lines("accepted").single().endsWith("accepted listed=3 accepted=3"))
        assertEquals(2, lines("decided").count { it.endsWith("saved=expense:prezenty answer=same via=accept-many") })
    }

    // @id:settings/trial-log/records-decisions
    @Test
    fun `remembers a Suggestion that went away because the User added a Category`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("45.00", "Kram"))
        openTransactions("kram" to "Prezenty")
        tap("Kram")
        // Nobody has asked the model about the new list yet.
        decisionModel.failure = IOException("busy")
        addAndPick("Pszczelarstwo")
        tap("Save")

        assertDecided("suggested=expense sure=yes", "first=prezenty:0.950", "gone=yes saved=expense:own-1 answer=other-category via=review")
        assertFalse("Pszczelarstwo" in log()!!)
    }

    // @id:settings/trial-log/says-why-not-sure
    @Test
    fun `says which rule kept a Suggestion from being sure`() {
        TrialLog.switch(on = true)
        otherUserAdds(starterLedger.addMerchant(listOf("Żabka"), "Żabka", "zakupy-spozywcze", "Ben", Instant.now()))
        val shoes = expense("200.00", today.minusDays(9)).copy(merchant = "Zalando")
        otherUserAdds(payment("20.00", "ZABKA POLSKA"), shoes, payment("80.00", "Zalando", Direction.In), payment("50.00", "Loteria", Direction.In))
        otherUserAdds(payment("70.00", "").copy(merchantCategoryCode = "5541"))
        decisionModel.knows("zabka" to "Zakupy", "loteria" to "Inne przychody", "paliw" to "Paliwo")
        openTransactions()

        tap("ZABKA POLSKA")
        tap("Żabka")
        tap("Save")
        assertDecided("sure=no rule=name-in-doubt basis=name kind=0.950 first=zakupy-spozywcze:0.950", "answer=same")
        tap("Zalando")
        tap("Save")
        assertDecided("way=in suggested=refund sure=no basis=same-merchant saved=refund answer=same")
        tap("Loteria")
        tap("Inne przychody")
        tap("Save")
        assertDecided("way=in suggested=income sure=no rule=fits-nowhere-else", "answer=same")
        tap("70.00 PLN")
        tap("Paliwo")
        addMerchant("Stacja Kleofasa")
        tap("Save")
        assertDecided("payment=", "suggested=expense sure=no rule=no-name basis=name", "first=paliwo:0.950", "answer=same via=review")
        assertFalse("Kleofasa" in log()!!)
    }

    // @id:settings/trial-log/records-corrections
    @Test
    fun `records what the User corrects later, and who had decided it`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("45.00", "Kiosk"), payment("30.00", "Kiosk"))
        openTransactions("kiosk" to "Prezenty")
        tap("Accept: Prezenty")
        otherUserAdds(payment("20.00", "Kiosk"))
        openAgain()
        tap("Transactions")

        tap("20.00 PLN")
        tap("Edit")
        tap("Category: Prezenty")
        tap("Hobby")
        tap("Save")
        tap("Prezenty (2)")
        tap("From now on")
        val merchant = Regex("merchant=\\d+").find(lines("decided").single())!!.value
        assertEquals(
            setOf("payment=1 payments=1 by=besave", "payments=2 by=user").map { "corrected $merchant $it from=expense:prezenty to=expense:hobby" }.toSet(),
            lines("corrected").map { it.substringAfter(' ') }.toSet(),
        )
        assertTrue(lines("merchant-changed").single().endsWith("$merchant from=expense:prezenty to=expense:hobby"))
    }

    // @id:settings/trial-log/records-how-long
    @Test
    fun `records how long everything takes`() {
        TrialLog.switch(on = true)
        gmail.emails += payUNotice("45,00", "Mydlarnia", paidOn)
        haveModel()
        open()
        connectGmail()
        connectBank(FakeAccount("Codzienne", "PL1").apply { payments += Payment("45.00", "PayU", reference = "1", bookedOn = paidOn) })
        model.refresh()
        screen.waitForIdle()

        for (work in listOf("sync", "import", "find-orders", "suggest", "question")) {
            val (began, ended) = listOf("began", "ended").map { event -> lines("$event work=$work ").map { Regex(" n=(\\d+)").find(it)!!.groupValues[1] } }
            assertTrue(work, began.isNotEmpty())
            assertEquals(work, began.toSet(), ended.toSet())
        }
        for (work in listOf("read-account", "search-gmail", "read-email")) assertTrue(work, lines("ended work=$work ms=").isNotEmpty())
        assertTrue(lines("ended work=question").all { it.contains(Regex(" ms=\\d+ options=\\d+ chars=\\d+$")) })
        assertTrue(lines("waiting").last().endsWith("waiting payments=1 of=1 reviews=1 suggested=1 sure=0"))
    }

    // @id:settings/trial-log/tells-what-was-unfinished
    @Test
    fun `shows what was going on when Android ended the app, and why it did`() {
        TrialLog.switch(on = true)
        open()
        remote.delay = CompletableDeferred()
        model.sync()
        screen.waitForIdle()
        assertTrue(lines("").last().contains("began work=sync"))

        TrialLog.crashed(IllegalStateException("Kleofas owes 20.00", IOException("Remote files answered 500")))
        assertTrue(lines("crashed").single().contains(Regex("crashed failed=IllegalStateException<IOException:500 place=TrialLogTest.kt:\\d+$")))

        val killed = ApplicationExitInfoBuilder.newBuilder().setReason(ApplicationExitInfo.REASON_LOW_MEMORY).setStatus(9).setTimestamp(System.currentTimeMillis())
            .setRss(1_300_000).setDescription("private").build()
        shadowOf(screen.activity.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(killed)
        TrialLog.open(screen.activity)
        val last = log()!!.trim().split("\n\n")
        assertEquals("The gap before each start", 2, last.size)
        val (started, exit) = last[1].lines()
        assertTrue(started, " started version=" in started)
        assertTrue(exit, exit.contains(Regex(" last-exit at=\\S+ reason=low-memory status=9 importance=\\d+ used-mb=1269$")))
        assertTrue("It goes on", TrialLog.isOn)
    }

    // @id:settings/trial-log/records-connections
    @Test
    fun `records what became of the banks and Gmail`() {
        TrialLog.switch(on = true)
        open()
        openSettings()
        gmail.failure = NoConnectionException(IOException("anna@gmail.example"))
        tap("Connect Gmail")
        assertEnds("gmail state=not-connected problem=not-connected failed=NoConnectionException<IOException")
        gmail.failure = null
        tap("Connect Gmail")
        assertEnds("gmail state=connected")
        gmail.allowed = false
        goBack()
        openSettings()
        assertEnds("gmail state=ended")
        goBack()

        val account = FakeAccount("Codzienne", "PL1")
        connectBank(account)
        assertEnds("bank-login has-code=yes cancelled=no")
        assertEnds("banks connections=1 over=0 accounts=1 imported=1 days-left=179")
        banks.errors["ING"] = "ASPSP_ERROR"
        model.refresh()
        assertEnds("banks connections=1 over=0 accounts=1 imported=1 days-left=179 problem=not-imported failed=BankException:400:ASPSP_ERROR")
        banks.errors.clear()
        banks.sessions.clear()
        model.refresh()
        assertTrue(lines("ended work=read-account").last().endsWith("failed=SessionEndedException:401:CLOSED_SESSION"))
        assertEnds("banks connections=1 over=1 accounts=1 imported=1 days-left=0")

        model.logInToBank("ING") { openPage = it }
        val state = banks.logInOn(openPage!!).state
        model.finishBankLogin(model.banks.access.login!!, BankRedirect(state, code = null, error = "server_error", errorDescription = "Pan Kowalski")) {}
        assertEnds("bank-login has-code=no cancelled=no error=server-error")
        assertEnds("problem=not-connected failed=LoginRefusedException")
    }

    // @id:settings/trial-log/records-connections
    @Test
    fun `records why syncing and the download of the model failed`() {
        TrialLog.switch(on = true)
        open()
        remote.failure = IOException("Remote files answered 500 InternalError")
        model.sync()
        assertTrue(lines("ended work=sync").last().endsWith("failed=IOException:500:InternalError"))
        model.downloadModel()
        assertEnds("model ready=no loaded-mb=0 failed=NoWifiException")
    }

    // @id:settings/trial-log/records-emails
    @Test
    fun `records what the emails about each payment said`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("20.00", "PayU"), payment("30.00", "Allegro"), payment("40.00", "Allegro"), payment("50.00", ""), payment("60.00", "Tpay"), payment("129.00", "Buty sp. z o.o."))
        gmail.emails += payUNotice("20,00", "Mydlarnia", paidOn)
        gmail.emails += payUNotice("50,00", "Mydlarnia", paidOn)
        gmail.emails += allegroEmail("30.00", basket("Mydlarnia", "30.00"), day = paidOn).copy(html = "<p>30,00 zł</p>")
        gmail.emails += allegroEmail("40.00", basket("Mydlarnia", "40.00"), day = paidOn)
        gmail.emails += allegroEmail("40.00", basket("Ziołowo", "40.00"), day = paidOn)
        gmail.emails += shopEmail("129,00", "Trapery", paidOn)
        haveModel()
        decisionModel.likely = { _, options -> mapOf(options.first() to 0.9) }
        open()
        connectGmail()

        val emails = lines("emails").map { it.substringAfter("emails ").replace(Regex("payment=\\d+ "), "") }
        val expected = listOf(
            "service=payu found=1 read=1 unreadable=0 seller=found",
            "service=allegro found=1 read=1 unreadable=1 seller=unreadable",
            "service=allegro found=2 read=2 unreadable=0 seller=in-doubt",
            "service=any found=1 seller=in-doubt",
            "service=tpay found=0 read=0 unreadable=0 seller=missing",
            "service=shops found=1",
        )
        assertTrue("$emails", emails.containsAll(expected))
        assertTrue(lines("products").any { it.contains(Regex("products payment=\\d+ emails=1 products=\\d$")) })
    }

    // @id:settings/trial-log/shares-only-when-asked
    @Test
    fun `lets the User read the log and share it`() {
        TrialLog.switch(on = true)
        open()
        openSettings()
        tap("Read it first")
        assertEquals(Intent.ACTION_VIEW, openedIntent().action)
        tap("Share the log")
        val shared = openedIntent()
        assertEquals(Intent.ACTION_SEND to "text/plain", shared.action to shared.type)
        val file = shared.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("content" to "besave-trial-log.txt", file.scheme to file.lastPathSegment)
        assertEquals(log(), screen.activity.contentResolver.openInputStream(file)!!.reader().readText())
        assertNull(shadowOf(screen.activity).nextStartedActivity)
    }

    // @id:settings/trial-log/deletes-it
    @Test
    fun `deletes the log when it is switched off and when the User signs out`() {
        val files = listOf(File(screen.activity.filesDir, "trial-log/besave-trial-log.txt"), File(screen.activity.filesDir, "trial-log-numbers.json"))
        otherUserAdds(payment("20.00", "Kiosk"), payment("30.00", "Alfa"))
        TrialLog.switch(on = true)
        openTransactions("" to "Prezenty")
        for (end in listOf(::switchOff, ::signOutForGood)) {
            screen.onAllNodes(hasText("Accept: Prezenty"))[0].performClick()
            log()
            assertTrue(files.all { it.exists() })
            end()
            assertNull(log())
            assertTrue(files.none { it.exists() })
            if (end == ::switchOff) {
                TrialLog.switch(on = true)
                goBack()
            }
        }
    }

    // @id:settings/trial-log/never-disturbs
    @Test
    fun `goes on as if nothing was wrong if the log cannot be written`() {
        TrialLog.switch(on = true)
        log()
        File(screen.activity.filesDir, "trial-log").run {
            deleteRecursively()
            writeText("Something else is in its place")
        }
        otherUserAdds(payment("20.00", "Kiosk"))
        openTransactions("kiosk" to "Prezenty")
        tap("Accept: Prezenty")
        assertEquals("prezenty", expensesOnOtherPhone().single().categoryId)
        assertNull(log())
        File(screen.activity.filesDir, "trial-log").delete()
    }

    // @id:settings/trial-log/never-disturbs
    @Test
    fun `stops when the log is large, with the questions first`() {
        TrialLog.switch(on = true)
        otherUserAdds(payment("20.00", "Kiosk"))
        log()
        val file = File(screen.activity.filesDir, "trial-log/besave-trial-log.txt")
        fun fillHalf() = file.appendText("x".repeat(LARGEST_LOG.toInt() / 2) + "\n")

        fillHalf()
        openTransactions("kiosk" to "Prezenty")
        assertTrue(decisionModel.asked.isNotEmpty())
        assertEquals(setOf("sync", "suggest"), lines("ended").map { Regex("work=(\\S+)").find(it)!!.groupValues[1] }.toSet())

        fillHalf()
        val size = file.length()
        tap("Accept: Prezenty")
        assertEquals("prezenty", expensesOnOtherPhone().single().categoryId)
        log()
        assertEquals(size, file.length())
    }

    /** Everything that a User can do in a trial, with names and amounts that would stand out. */
    // @id:settings/trial-log/says-nothing-personal
    @Test
    fun `says nothing personal`() {
        TrialLog.switch(on = true)
        val everyday = FakeAccount("Konto Zenobiusza", "PL61109010140000071219812874")
        val payments = listOf(
            Payment("7391.46", "PIEROGARNIA U GRAZYNY", reference = "ref-a", kindOfShop = "5812"),
            Payment("7392.46", "PIEROGARNIA U GRAZYNY", reference = "ref-b", kindOfShop = "5812"),
            Payment("8204.17", "ZEGARMISTRZ KLEOFAS", reference = "ref-c", text = listOf("Naprawa zegarka Omega")),
            Payment("9135.28", "PayU", reference = "ref-d", text = listOf("XX77AABBCC")),
            Payment("6420.39", "ALLEGRO", reference = "ref-e"),
            Payment("5317.51", null, reference = "ref-f", text = listOf("Przelew od wujka Teofila")),
            Payment("4608.62", "SKARPETKOWO", reference = "ref-g"),
            Payment("3719.73", "SKARPETKOWO", reference = "ref-h", incoming = true),
            Payment("8821.84", "Wujek Teofil", reference = "ref-i", incoming = true, otherAccount = "PL27114020040000300201355387"),
            Payment("9912.95", "Bazar Rozmaitosci", reference = "ref-j"),
        )
        everyday.payments += payments.map { it.copy(bookedOn = paidOn) }
        gmail.emails += payUNotice("9135,28", "Lutnia Bonifacego", paidOn, description = "Struny do lutni")
        gmail.emails += allegroEmail("6420.39", basket("Miodosytnia", "6420.39", "Dwójniak"), day = paidOn)
        gmail.emails += shopEmail("4608,62", "Skarpety w lamparty", paidOn, from = "Skarpetkowo <sklep@skarpetkowo.example>")
        haveModel()
        decisionModel.knows("pierogarnia" to "Restauracje", "kleofas" to "Prezenty", "lutni" to "Hobby", "wujek" to "Inne przychody", "bazar" to "Hobby", services = setOf("bazar"))
        open()
        connectGmail()
        connectBank(everyday)
        goToList()

        tap("Accept: Restauracje")
        tap("ZEGARMISTRZ KLEOFAS")
        addAndPick("Zegarki dziadka")
        tap("Save")
        tap("Bazar Rozmaitosci")
        tap("Save")
        for (name in listOf("Lutnia Bonifacego", "Miodosytnia", "SKARPETKOWO")) {
            screen.onAllNodes(hasText(name))[0].performClick()
            screen.onAllNodes(hasText("Category", substring = true))[0].performClick()
            tap("Zegarki dziadka")
            tap("Save")
        }
        tap("SKARPETKOWO")
        tap("Save")
        tap("Wujek Teofil")
        tap("Inne przychody")
        tap("Save")
        tap("Przelew od wujka Teofila")
        tap("Already in the transaction ledger")
        tap("Dismiss")
        screen.onNodeWithText("204.17 PLN", substring = true).performClick()
        tap("Edit")
        tap("Category: Zegarki dziadka")
        tap("Prezenty")
        tap("Save")
        tap("Only this one")

        // And everything that goes wrong, with messages that say too much.
        val telling = IOException("Kleofas <kleofas@zegarki.example> owes 8204.17, see https://zegarki.example/?token=tajne")
        gmail.failure = telling
        remote.failure = telling
        decisionModel.failure = telling
        model.sync()
        model.checkGmail()
        gmail.failure = null
        remote.failure = null
        banks.errors["ING"] = "ASPSP_ERROR"
        model.refresh()
        model.logInToBank("ING") { openPage = it }
        val state = banks.logInOn(openPage!!).state
        model.finishBankLogin(model.banks.access.login!!, BankRedirect(state, code = null, error = "Kleofas", errorDescription = "Zenobiusz nie ma konta")) {}
        screen.waitForIdle()

        val log = log()!!
        val events = events().toSet()
        assertEquals("The history says something about everything", emptySet<String>(), setOf(
            "started", "began", "ended", "banks", "bank-login", "gmail", "emails", "products", "waiting", "accepted", "decided", "corrected",
        ) - events)
        for (line in log.lines().filter { it.isNotBlank() }) assertTrue(line, this.line.matches(line))

        val names = "pierog grazyn zegar kleofas omega lutni bonifac miodos dwójniak skarpet lampart wuj teofil bazar rozmait zenobiusz dziad konto przelew ing token tajne example sklep gmail.com anna debug-user http @ ref- session hash xx77"
        for (name in names.split(' ') - "ing") assertFalse(name, log.contains(name, ignoreCase = true))
        val digits = payments.flatMap { listOf(it.amount, it.amount.replace('.', ','), it.amount.substringBefore('.')) } + listOf("6110", "2711", "203.0.113")
        val withoutMoments = log.replace(moments, "")
        for (number in digits) assertFalse(number, number in withoutMoments)
        val ids = model.ledger.datedVersions.flatMap { listOf(it.id, it.version) } + model.ledger.merchantVersions.map { it.id } + model.ledger.categories.keys.filter { it.length == 36 }
        for (id in ids) assertFalse(id, id in log)
    }

    private fun payment(amount: String, name: String, direction: Direction = Direction.Out) = bankTransaction(amount, name, direction, day = paidOn)

    /** How likely the model finds an option that begins with a name, or null for the rest. What is not about a Category is an Expense in a shop. */
    private fun answer(chance: (state: String, option: String) -> Double?) {
        decisionModel.likely = { state, options ->
            when (options.size) {
                2 -> mapOf(options.last() to 0.99)
                3 -> mapOf(options.first() to 0.99)
                else -> options.mapNotNull { option -> chance(state, option)?.let { option to it } }.toMap()
            }
        }
    }

    private fun openTransactions(vararg knows: Pair<String, String>) {
        if (knows.isNotEmpty()) decisionModel.knows(*knows)
        haveModel()
        open()
        goToList()
    }

    /** Instead of the Category that BeSave is sure about. */
    private fun addAndPick(category: String) {
        tap("Category: Prezenty")
        addCategoryTo("Rozrywka", category)
        see("Category: $category")
    }

    private fun goToList() {
        tap("Transactions")
        screen.waitForIdle()
    }

    private fun connectGmail() {
        openSettings()
        tap("Connect Gmail")
        goBack()
    }

    private fun connectBank(account: FakeAccount) {
        banks.accounts["ING"] = listOf(account)
        model.banks.register("my-application")
        model.startOn(today.minusMonths(1))
        screen.onNodeWithContentDescription("More").performClick()
        tap("Bank Accounts")
        tap("Connect a bank")
        tap("ING")
        model.bankRedirect = banks.logInOn(openPage!!)
        screen.waitForIdle()
        tap(account.name)
        tap("Import")
        goBack()
    }

    private fun switch() = screen.onNode(isToggleable() and hasText("Record a trial log"))

    private fun switchOff() {
        openSettings()
        switch().performScrollTo().performClick()
        screen.waitForIdle()
    }

    private fun signOutForGood() {
        signOut()
        tap("Sign out")
    }

    private fun openedIntent(): Intent {
        screen.waitUntil { shadowOf(screen.activity).peekNextStartedActivity() != null }
        return shadowOf(screen.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
    }

    /** All that was recorded so far. */
    private fun log(): String? = runBlocking { TrialLog.file() }?.readText()

    private fun lines(about: String): List<String> = log().orEmpty().lines().filter { it.substringAfter(' ').startsWith(about) && it.isNotEmpty() }

    private fun events() = lines("").map { it.split(' ')[1] }

    private fun assertDecided(vararg parts: String) {
        val decided = lines("decided").last()
        for (part in parts) assertTrue("$part is not in $decided", part in decided)
    }

    private fun assertEnds(line: String) = screen.waitForIdle().also { assertTrue("$line\nis not in\n${log()}", lines("").any { it.endsWith(line) }) }
}
