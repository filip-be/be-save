package io.github.filipbe.besave

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.categories.description
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.orders.payUNotice
import io.github.filipbe.besave.orders.shopEmail
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What a User sees of the model, with a stand-in for it. */
@Config(qualifiers = "w411dp-h3000dp")
class ModelAppTest : WholeAppTest() {

    // @id:categories/managing-categories/says-what-belongs
    @Test
    fun `offers kinds of shops for a new Category, and lets the User change the text later`() {
        haveModel()
        decisionModel.likely = { state, _ -> if (state == "Kategoria wydatków: Kot") mapOf("sklepy zoologiczne" to 0.7) else mapOf("taksówki" to 0.9) }
        open()
        tap("Categories")
        tap("Add a Category to Rozrywka")
        fill("Name", "K")
        fill("Name", "Kot")
        waitForPause()
        see("Tap what belongs here")
        screen.onNodeWithText("taksówki").assertDoesNotExist()
        assertFalse(decisionModel.isLoaded)

        tap("sklepy zoologiczne")
        screen.onNodeWithText("Tap what belongs here").assertDoesNotExist()
        fill("What belongs here", "sklepy zoologiczne", "sklepy zoologiczne, żwirek")
        tap("Save")
        assertEquals("sklepy zoologiczne, żwirek", textOnOtherPhone("Kot"))

        tap("Kot")
        fill("What belongs here", "sklepy zoologiczne, żwirek", "karma")
        tap("Save")
        assertEquals("karma", textOnOtherPhone("Kot"))
    }

    // @id:categories/managing-categories/says-what-belongs
    @Test
    fun `changes the text of a starter Category, also without the model`() {
        open()
        tap("Categories")
        tap("Add a Category to Rozrywka")
        fill("Name", "Kot")
        waitForPause()
        fill("What belongs here", "karma")
        tap("Save")
        tap("Paliwo")
        fill("What belongs here", "stacje paliw", "")
        tap("Save")

        assertTrue(decisionModel.asked.isEmpty())
        assertEquals("karma" to "", textOnOtherPhone("Kot") to textOnOtherPhone("Paliwo"))
    }

    @Test
    fun `tries the model on what is decided, and changes nothing`() {
        val orlen = bankTransaction("200.00", "Orlen")
        otherUserAdds(ledgerOf(orlen).let { it + it.decide(orlen, expense("200.00", categoryId = "paliwo"), NOON) } + Ledger(bankAccountVersions = setOf(bankAccount("Codzienne", id = "account"))))
        haveModel()
        decisionModel.likely = { _, options -> mapOf(options.first { "Hobby" in it || "Wydatek" in it } to 0.95) }
        open()
        val before = ledgerOnOtherPhone()
        openSettings()
        seePart("The model is on this phone")
        see("ING: 0 of 1")

        tap("Try the model")
        screen.waitUntil { screen.onAllNodes(hasText("Questions so far: 2 of 2", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        see("Right: 1 of 1. Among the first three: 1")
        see("Orlen: Paliwo, not Hobby (95%)")
        see("Sure from 90% on: 1, of which wrong: 1")
        see("Never sure enough for one wrong answer in twenty")
        assertFalse(decisionModel.isLoaded)
        assertEquals(before, ledgerOnOtherPhone())
    }

    @Test
    fun `lets a phone that can write draft what belongs in Categories`() {
        textWriter.writes = { prompt -> if ("budżecie: Kot" in prompt) "karma, żwirek" else throw IOException("No more today") }
        open()
        openSettings()
        tap("Let Gemini Nano write")

        see("Kot: karma, żwirek")
        see("The trial stopped: No more today")
        assertTrue(ledgerOnOtherPhone().categories.values.none { it.name == "Kot" })
    }

    @Test
    fun `finds products in the email of a shop, and keeps them on this phone`() {
        otherUserAdds(bankTransaction("129.00", "ABC SP. Z O.O.", day = today.minusDays(2)))
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", today.minusDays(2))
        haveModel()
        decisionModel.likely = { state, _ -> mapOf((if ("Buty" in state) "Tak: konkretny towar" else "Nie: dostawa, suma, rabat, płatność, ilość, nagłówek lub informacja") to 0.9) }
        open()
        openSettings()
        screen.onNodeWithText("Find the products").assertDoesNotExist()
        tap("Connect Gmail")
        goBack()
        openSettings()
        tap("Find the products")

        see("• Buty trekkingowe")
        screen.onNodeWithText("• Razem").assertDoesNotExist()
        seePart("ABC SP. Z O.O., email “Twoje zamówienie”. Lines asked about: 3")
        assertFalse("Buty" in ledgerOnOtherPhone().toString())
        assertFalse(decisionModel.isLoaded)
    }

    @Test
    fun `reads no more emails for the trial than the privacy policy says`() {
        val paidOn = today.minusDays(2)
        fun pay(amount: String, name: String, emails: Int) {
            otherUserAdds(bankTransaction(amount, name, day = paidOn))
            for (index in 1..emails) gmail.emails += shopEmail(amount.replace('.', ','), "Rzecz $index", paidOn)
        }
        pay("300.00", "Zbyt wiele", emails = 4)
        for (index in 1..8) pay("10$index.00", "Sklep $index", emails = 3)
        haveModel()
        open()
        openSettings()
        tap("Connect Gmail")
        goBack()
        openSettings()
        gmail.read.clear()
        tap("Find the products")

        see("No new Merchant has exactly one fitting email of a shop.")
        assertEquals("Three for each of six payments", 18, gmail.read.size)
        assertTrue("None for the payment with four", gmail.read.none { it < 4 })
        assertTrue("at most 20 of the emails" in File("../docs/privacy.html").readText())
    }

    @Test
    fun `finds the email of a shop next to a Payment Notice`() {
        val paidOn = today.minusDays(2)
        otherUserAdds(bankTransaction("129.00", "PayU", day = paidOn))
        gmail.emails += payUNotice("129,00", "ABC SP. Z O.O.", paidOn)
        gmail.emails += shopEmail("129,00", "Buty trekkingowe", paidOn)
        haveModel()
        open()
        openSettings()
        tap("Connect Gmail")
        goBack()
        openSettings()
        tap("Find the products")

        seePart("ABC SP. Z O.O., email “Twoje zamówienie”")
    }

    // @id:banks/suggestions/downloads-without-wifi
    @Test
    fun `asks before it downloads the model without Wi-Fi, and deletes it when asked`() {
        open()
        openSettings()
        screen.onNodeWithText("Download the model", substring = true).performScrollTo().performClick()
        see("There is no Wi-Fi that costs nothing extra. Over any other connection, the download may cost you money.")
        tap("Download anyway")
        see("The download stopped: Nobody answers")
        screen.onNodeWithText("Download anyway").assertDoesNotExist()

        haveModel()
        openAgain()
        openSettings()
        tap("Delete the model")
        seePart("Download the model")
    }

    /** BeSave looks for kinds of shops once the User stops typing. */
    private fun waitForPause() {
        screen.waitForIdle()
        screen.mainClock.advanceTimeBy(2_000)
        screen.waitForIdle()
    }

    private fun textOnOtherPhone(category: String) = ledgerOnOtherPhone().categories.values.single { it.name == category }.description
}
