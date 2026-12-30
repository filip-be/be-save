package io.github.filipbe.besave

import android.graphics.Bitmap
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.Basket
import io.github.filipbe.besave.orders.allegroEmail
import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the screenshots in docs/ with made-up data. Skipped unless asked for, see the root README.md. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DocsScreenshots : WholeAppTest() {
    private val phoneZone = TimeZone.getDefault()

    @Before
    fun prepare() {
        assumeTrue(System.getenv("DOCS_SCREENSHOTS") != null)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        calendar = TODAY
    }

    @After
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    @Test
    fun overview() {
        otherUserAdds(*decemberTransactions, *earlierTransactions, salary)
        open()
        tap("Year")
        shoot("overview/period-overview-year")

        tap("Month")
        tap("Jedzenie")
        tap("Restauracje")
        shoot("overview/period-overview")
    }

    @Test
    fun transactions() {
        otherUserAdds(*decemberTransactions)
        open()
        tap("Transactions")
        shoot("transactions/manual-entry-list")

        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        tap("Merchant")
        shoot("transactions/manual-entry-merchant")
        tap("Biedronka")
        shoot("transactions/manual-entry")
        tap("Category: Zakupy spożywcze")
        shoot("transactions/manual-entry-category")
    }

    @Test
    fun refundsAndHistory() {
        otherUserAdds(*decemberTransactions, *changedByAnna)
        open()
        tap("Transactions")
        tap("240.00 PLN")
        shoot("transactions/refunds")
        screen.onNodeWithContentDescription("Back").performClick()

        tap("60.00 PLN")
        shoot("transactions/history")
    }

    @Test
    fun splitting() {
        val soap = part("71.50", "kosmetyki", "Mydlarnia")
        val order = shopping("112.40", 24, "inne", "Allegro").dividedInto(soap, part("40.90", "zakupy-spozywcze", "Kokos i spółka"))
        otherUserAdds(*decemberTransactions, order, refund("20.00", of = order, part = soap))
        open()
        tap("Transactions")
        tap("86.45 PLN")
        tap("Edit")
        tap("Divide into Parts")
        fill("Part 1 in PLN", "60")
        shoot("transactions/splitting-form")
        repeat(2) { screen.onNodeWithContentDescription("Back").performClick() }

        tap("112.40 PLN")
        shoot("transactions/splitting")
    }

    @Test
    fun income() {
        otherUserAdds(*decemberTransactions, salary)
        open()
        tap("Add Expense")
        tap("Income")
        fill("Amount in PLN", "3450.00")
        tap("Payer")
        tap("Pracodawca")
        shoot("transactions/income")
    }

    @Test
    fun bankAccounts() {
        val shared = FakeAccount("Konto wspólne", "PL10000000000000000000000417", currency = "PLN")
        banks.accounts["ING"] = listOf(shared, FakeAccount("Konto oszczędnościowe", "PL10000000000000000000000852", currency = "PLN"))
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday, savings)))
        open()
        model.banks.register("made-up")
        model.logInToBank("ING") { openPage = it }
        screen.waitForIdle()
        model.bankRedirect = banks.logInOn(openPage!!)
        screen.waitForIdle()
        tap(shared.name)
        fill("Name in BeSave", "Dom")
        shoot("banks/bank-accounts-choose")

        tap("Import")
        BankConnections(phoneFolder).run {
            open()
            // The end would otherwise be another day in every screenshot.
            change { access -> access.copy(connections = access.connections.map { it.copy(endsAt = Instant.parse("2099-06-22T12:00:00Z")) }) }
        }
        openAgain()
        screen.onNodeWithContentDescription("More").performClick()
        tap("Bank Accounts")
        shoot("banks/bank-accounts")
    }

    @Test
    fun registration() {
        open()
        screen.onNodeWithContentDescription("More").performClick()
        tap("Bank Accounts")
        tap("Connect a bank")
        shoot("banks/bank-accounts-registration")
    }

    @Test
    fun importingAndReviewing() {
        val hotel = bankTransaction(
            "120.00", "HOTEL BERLIN", day = TODAY.withDayOfMonth(20), currency = "EUR", amountPLN = "510.00",
            bankAccount = everyday, description = "Płatność kartą 20.12.2026 Berlin DE",
        )
        val decision = expense("510.00", hotel.date, "wakacje-i-podroze", id = hotel.id)
            .copy(addedAt = hotel.addedAt, replaces = hotel.version, merchant = "Hotel Berlin", savedAt = NOON)
        val waiting = listOf("45.00" to 23, "18.50" to 16, "45.00" to 9).map { (amount, day) -> waiting(amount, "KINO MUZA", day) } +
            waiting("26.00", "KINO MUZA BAR", 16) + listOf(22, 15).map { waiting("12.40", "PIEKARNIA U ANI", it) }
        val moneyBack = bankTransaction("80.00", "RESERVED", Direction.In, day = TODAY.withDayOfMonth(22), bankAccount = everyday)
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday, savings)))
        otherUserAdds(*decemberTransactions, hotel, decision, moneyBack, *waiting.toTypedArray())
        open()
        tap("Transactions")
        shoot("banks/reviewing-list")

        tap("KINO MUZA")
        tap("KINO MUZA BAR (1)")
        pickCategory("Wyjścia")
        shoot("banks/reviewing")
        tap("18.50 PLN")
        shoot("banks/reviewing-separately")
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithContentDescription("Back").performClick()

        tap("510.00 PLN")
        shoot("banks/importing")
    }

    @Test
    fun suggestions() {
        val payments = listOf("45.00" to 23, "18.50" to 16, "45.00" to 9).map { (amount, day) -> waiting(amount, "KINO MUZA", day) } +
            listOf(22, 15).map { waiting("12.40", "PIEKARNIA U ANI", it) } + waiting("64.00", "ZIELONY ZAKĄTEK", 20)
        val moneyBack = bankTransaction("150.00", "RESERVED", Direction.In, day = TODAY.withDayOfMonth(22), bankAccount = everyday)
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday, savings)))
        otherUserAdds(*decemberTransactions, moneyBack, *payments.toTypedArray())
        haveModel()
        decisionModel.knows("kino" to "Wyjścia", "piekarnia" to "Zakupy spożywcze")
        val knows = decisionModel.likely
        decisionModel.likely = { state, options ->
            fun option(name: String) = options.find { it.startsWith(name) }
            if ("zakątek" !in state || option("Prezenty") == null) knows(state, options)
            else mapOf(option("Prezenty")!! to 0.5, option("Hobby")!! to 0.3, option("Wyposażenie")!! to 0.1)
        }
        open()
        tap("Transactions")
        shoot("banks/suggestions")

        tap("ZIELONY ZAKĄTEK")
        shoot("banks/suggestions-likely")
    }

    @Test
    fun merchants() {
        val names = listOf("BIEDRONKA 1234", "BIEDRONKA 77 WARSZAWA").map { bankTransaction("20.00", it, bankAccount = everyday) }
        val shop = expense("20.00", names[0].date, "zakupy-spozywcze").copy(merchant = "Biedronka")
        val reviewed = names.fold(ledgerOf(*decemberTransactions, *names.toTypedArray())) { ledger, payment ->
            ledger + ledger.decide(payment, shop, NOON)
        }
        val similar = bankTransaction("24.90", "BIEDRONKA 5 POZNAŃ", day = TODAY.withDayOfMonth(23), bankAccount = everyday, description = "Płatność kartą 23.12.2026 Poznań PL")
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday, savings)))
        otherUserAdds(reviewed)
        otherUserAdds(similar)
        open()
        tap("Merchants")
        shoot("merchants/managing-merchants-list")

        tap("Biedronka")
        shoot("merchants/managing-merchants")
        screen.onNodeWithContentDescription("Back").performClick()

        tap("Transactions")
        tap("BIEDRONKA 5 POZNAŃ")
        shoot("merchants/managing-merchants-similar")
        tap("Biedronka")
        shoot("merchants/managing-merchants-same")
        tap("Someone else")
        shoot("merchants/managing-merchants-someone-else")
    }

    @Test
    fun orders() {
        val pantry = "Zdrowa Spiżarnia"
        val payments = listOf("64.80" to 22, "31.20" to 17, "112.40" to 15).map { (amount, day) -> waiting(amount, "ALLEGRO", day) }
        val nameless = bankTransaction("38.00", day = TODAY.withDayOfMonth(20), bankAccount = everyday, description = "Płatność BLIK")
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday)))
        otherUserAdds(starterLedger.addMerchant(listOf("Mydlarnia"), "Mydlarnia", "kosmetyki", "Anna", NOON))
        otherUserAdds(*decemberTransactions, nameless, *payments.toTypedArray())
        gmail.emails += allegroEmail("64.80", Basket(pantry, "64.80", listOf(Triple("Kasza gryczana 1 kg", 4, "9.70"), Triple("Olej lniany 500 ml", 1, "26.00"))), day = payments[0].date)
        gmail.emails += allegroEmail("31.20", Basket(pantry, "31.20", listOf(Triple("Herbata miętowa", 3, "10.40"))), day = payments[1].date)
        gmail.emails += allegroEmail(
            "112.40",
            Basket("Mydlarnia", "71.50", listOf(Triple("Szampon rumiankowy 300 ml", 2, "24.00"), Triple("Mydło w kostce", 5, "4.70"))),
            Basket(pantry, "40.90", listOf(Triple("Ryż basmati 5 kg", 1, "40.90"))),
            day = payments[2].date,
        )
        gmail.emails += allegroEmail("38.00", Basket("Mydlarnia", "38.00", listOf(Triple("Krem do rąk", 2, "19.00"))), day = nameless.date)
        open()
        openSettings()
        tap("Connect Gmail")
        goBack()
        tap("Transactions")
        tap("Płatność BLIK")
        shoot("orders/finding-orders-doubt")
        goBack()

        tap(pantry)
        pickCategory("Zakupy spożywcze")
        shoot("orders/finding-orders")
        tap("Save")
        tap("112.40 PLN")
        shoot("orders/finding-orders-expense")
    }

    @Test
    fun missingNames() {
        val (cinema, blik, blikToo) = listOf("KINO MUZA" to 23, "" to 21, "" to 14).map { (name, day) ->
            bankTransaction("${day * 3}.00", name, day = TODAY.withDayOfMonth(day), bankAccount = everyday, description = "Płatność BLIK".takeIf { name.isEmpty() }.orEmpty())
        }
        val earlier = bankTransaction("80.00", "ZALANDO SE", day = TODAY.minusDays(30), bankAccount = everyday)
        otherUserAdds(Ledger(bankAccountVersions = setOf(everyday)))
        otherUserAdds(*decemberTransactions, cinema, blik, blikToo, earlier)
        val account = ConnectedAccount(
            everyday.id, "uid", name = "", number = null, chosen = true, readSince = TODAY,
            detailsIds = listOf(blik, blikToo).associate { it.id to "details" },
        )
        BankConnections(phoneFolder).run {
            val never = Instant.parse("2099-06-22T12:00:00Z")
            change { it.copy("made-up", connections = listOf(BankConnection("Alior Bank", "session", NOON, never, listOf(account))), importedAt = Instant.now()) }
        }
        open()
        tap("Transactions")
        shoot("banks/missing-names")
    }

    @Test
    fun categories() {
        open()
        tap("Categories")
        shoot("categories/managing-categories")
    }

    @Test
    fun settings() {
        open()
        screen.onNodeWithContentDescription("More").performClick()
        tap("Settings")
        shoot("settings/language-and-theme")
    }

    @Test
    fun trialLog() {
        TrialLog.open(screen.activity)
        TrialLog.switch(on = true)
        open()
        openSettings()
        screen.onNodeWithText("Read it first").performScrollTo()
        shoot("settings/trial-log")
        TrialLog.switch(on = false)
    }

    @Test
    fun syncing() {
        otherUserAdds(*decemberTransactions)
        open()
        remote.failure = NoConnectionException(Exception())
        tap("Add Expense")
        fill("Amount in PLN", "42.50")
        pickMerchant("Orlen")
        tap("Save")
        tap("Transactions")
        shoot("ledger/syncing")
    }

    @Test
    fun signIn() {
        signIn.user = null
        open()
        shoot("access/sign-in")
    }

    @Test
    fun appLock() {
        check.passes = false
        open()
        shoot("access/app-lock")
    }

    private fun waiting(amount: String, name: String, day: Int) = bankTransaction(
        amount, name, day = TODAY.withDayOfMonth(day), bankAccount = everyday, description = "Płatność kartą $day.12.2026 Poznań PL",
    )

    private val everyday = bankAccount("Codzienne", "10000000000000000000000123")
    private val savings = bankAccount("Oszczędności", "10000000000000000000000456")

    private val jacket = shopping("240.00", 5, "ubrania-i-obuwie", "Reserved", by = "Ben")
    private val dinner = shopping("55.00", 19, "restauracje", "Pizzeria", by = "Ben")

    private val salary = income("3400.00", TODAY.withDayOfMonth(10), payer = "Pracodawca")

    private val decemberTransactions = arrayOf(
        shopping("1850.00", 1, "czynsz", "Wynajem Zmyślony"),
        shopping("89.00", 3, "internet-i-telefon", "Telefony Zmyślone"),
        jacket,
        refund("90.00", of = jacket, date = TODAY.withDayOfMonth(12)),
        shopping("212.35", 8, "paliwo", "Orlen"),
        shopping("164.20", 13, "zakupy-spozywcze", "Lidl"),
        dinner,
        shopping("38.00", 21, "restauracje", "Kawiarnia"),
        shopping("129.99", 22, "prezenty", "Empik", by = "Ben"),
        shopping("86.45", 23, "zakupy-spozywcze", "Biedronka"),
    )

    private val changedByAnna = arrayOf(
        dinner.copy(
            version = "changed",
            replaces = dinner.version,
            amountPLN = "60.00".toBigDecimal(),
            note = "with a tip",
            savedBy = "Anna",
            savedAt = NOON,
        ),
    )

    private val earlierTransactions = (1L..11).flatMap {
        val date = TODAY.minusMonths(it)
        listOf(expense("${1900 + it * 137 % 600}.00", date, "czynsz"), income("3400.00", date, payer = "Pracodawca"))
    }.toTypedArray()

    private fun shopping(amount: String, day: Int, categoryId: String, merchant: String, by: String = "Anna"): Expense {
        val date = TODAY.withDayOfMonth(day)
        return expense(amount, date, categoryId, by, savedAt = date.atTime(17, 30).toInstant(ZoneOffset.UTC)).copy(merchant = merchant)
    }

    /** Draws the phone's screen to docs/[name].png. Small dialogs end up in a corner, so leave them out. */
    private fun shoot(name: String) {
        screen.waitForIdle()
        File("../docs/$name.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
