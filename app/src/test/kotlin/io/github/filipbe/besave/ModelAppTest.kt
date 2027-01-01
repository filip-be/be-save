package io.github.filipbe.besave

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.categories.CategoryDraft
import io.github.filipbe.besave.categories.addCategory
import io.github.filipbe.besave.categories.description
import io.github.filipbe.besave.categories.starterLedger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.IOException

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

    // @id:categories/managing-categories/drafts-what-belongs
    @Test
    fun `drafts what belongs in a Category on a phone that can write`() {
        textWriter.writes = { prompt -> if ("budżecie: Kot" in prompt) "karma, żwirek" else throw IOException("No more today") }
        open()
        tap("Categories")
        tap("Add a Category to Rozrywka")
        screen.onNodeWithText("Write a draft").assertDoesNotExist()
        fill("Name", "Ko")
        tap("Write a draft")
        see("This phone could not write a draft now.")
        fill("Name", "Kot")
        tap("Write a draft")
        see("karma, żwirek")
        screen.onNodeWithText("Write a draft").assertDoesNotExist()
        fill("What belongs here", "karma, żwirek", "karma, żwirek, weterynarz")
        tap("Save")
        assertEquals("karma, żwirek, weterynarz", textOnOtherPhone("Kot"))
    }

    // @id:categories/managing-categories/drafts-what-belongs
    @Test
    fun `offers no draft on a phone that cannot write, but the text can be changed there`() {
        otherUserAdds(starterLedger + addCategory(CategoryDraft("Kot", starterLedger.groups.getValue("rozrywka"), "karma"), "Ben", NOON))
        open()
        tap("Categories")
        tap("Kot")
        fill("What belongs here", "karma", "")
        screen.onNodeWithText("Write a draft").assertDoesNotExist()
        fill("What belongs here", "", "żwirek")
        tap("Save")
        assertEquals("żwirek", textOnOtherPhone("Kot"))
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
