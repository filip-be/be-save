package io.github.filipbe.besave

import android.graphics.Bitmap
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.transactions.Expense
import java.io.File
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
        tap("Category")
        shoot("transactions/manual-entry-category")
        tap("Zakupy spożywcze")
        shoot("transactions/manual-entry")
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
    fun income() {
        otherUserAdds(*decemberTransactions, salary)
        open()
        tap("Add Expense")
        tap("Income")
        fill("Amount in PLN", "180.00")
        pickCategory("Inne przychody")
        shoot("transactions/income")
    }

    @Test
    fun categories() {
        open()
        tap("Categories")
        shoot("categories/managing-categories")
    }

    @Test
    fun syncing() {
        otherUserAdds(*decemberTransactions)
        open()
        remote.failure = NoConnectionException(Exception())
        addExpense("42.50")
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

    private val jacket = shopping("240.00", 5, "ubrania", "Reserved", by = "Ben")
    private val dinner = shopping("55.00", 19, "restauracje", "Pizzeria", by = "Ben")

    private val salary = income("3400.00", TODAY.withDayOfMonth(10), payer = "Pracodawca")

    private val decemberTransactions = arrayOf(
        shopping("1850.00", 1, "czynsz"),
        shopping("89.00", 3, "internet-i-telefon"),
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
        listOf(expense("${1900 + it * 137 % 600}.00", date, "czynsz"), income("3400.00", date))
    }.toTypedArray()

    private fun shopping(amount: String, day: Int, categoryId: String, merchant: String = "", by: String = "Anna"): Expense {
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
