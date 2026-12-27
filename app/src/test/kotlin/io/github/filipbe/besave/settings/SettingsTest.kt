package io.github.filipbe.besave.settings

import android.app.LocaleManager
import android.app.UiModeManager
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.WholeAppTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Robolectric only records the language and night mode that BeSave asks Android for, so the tests check what was asked. */
@Config(qualifiers = "w411dp-h891dp")
class SettingsTest : WholeAppTest() {
    private val language get() = screen.activity.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
    private val nightMode get() = shadowOf(screen.activity.getSystemService(UiModeManager::class.java)).applicationNightMode

    // @id:settings/language-and-theme/follows-the-phone-at-first
    @Test
    @Config(qualifiers = "pl-w411dp-h891dp")
    fun `follows the phone at first`() {
        open()
        openSettings(menu = "Więcej", settings = "Ustawienia")

        see("Język")
        for (setting in 0..1) screen.onAllNodesWithText("Systemowy")[setting].assertIsSelected()
        assertEquals("", language)
    }

    // @id:settings/language-and-theme/switches-language
    @Test
    fun `switches the language, and back to the phone's`() {
        open()
        openSettings()

        for ((choice, tag) in listOf("Polski" to "pl", "English" to "en")) {
            tap(choice)
            screen.onNodeWithText(choice).assertIsSelected()
            assertEquals(tag, language)
        }
        screen.onAllNodesWithText("System")[0].performClick()
        screen.waitForIdle()
        assertEquals("", language)
    }

    // @id:settings/language-and-theme/switches-theme
    @Test
    fun `switches the theme, and back to the phone's`() {
        open()
        openSettings()

        for ((choice, mode) in listOf("Dark" to UiModeManager.MODE_NIGHT_YES, "Light" to UiModeManager.MODE_NIGHT_NO)) {
            tap(choice)
            screen.onNodeWithText(choice).assertIsSelected()
            assertEquals(mode, nightMode)
        }
        tap("System")
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, nightMode)
    }

    // @id:settings/language-and-theme/remembers-the-choices
    @Test
    fun `remembers the choices`() {
        open()
        openSettings()
        tap("Polski")
        tap("Dark")

        openAgain()
        openSettings()
        screen.onNodeWithText("Polski").assertIsSelected()
        screen.onNodeWithText("Dark").assertIsSelected()
    }

    private fun openSettings(menu: String = "More", settings: String = "Settings") {
        screen.onNodeWithContentDescription(menu).performClick()
        tap(settings)
    }
}
