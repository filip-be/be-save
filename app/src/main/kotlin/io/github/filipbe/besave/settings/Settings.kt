package io.github.filipbe.besave.settings

import android.app.LocaleManager
import android.app.UiModeManager
import android.content.Context
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

private const val THEME = "theme"

enum class Language(val tag: String) { SameAsPhone(""), English("en"), Polish("pl") }

/** For a single app, Android takes "auto" to mean no choice of its own, so the app follows the phone. */
enum class Theme(val nightMode: Int) {
    SameAsPhone(UiModeManager.MODE_NIGHT_AUTO),
    Light(UiModeManager.MODE_NIGHT_NO),
    Dark(UiModeManager.MODE_NIGHT_YES),
}

/** What the User chose on this phone. Android applies both, by restarting the activity, and keeps them for the next start. */
class Settings(context: Context) {
    private val locales = context.getSystemService(LocaleManager::class.java)
    private val uiMode = context.getSystemService(UiModeManager::class.java)
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language by mutableStateOf(
        Language.entries.find { it.tag == locales.applicationLocales.toLanguageTags() } ?: Language.SameAsPhone
    )
        private set

    /** Remembered here as well, because Android does not tell which one it applies. */
    var theme by mutableStateOf(Theme.valueOf(preferences.getString(THEME, null) ?: Theme.SameAsPhone.name))
        private set

    fun change(to: Language) {
        language = to
        locales.applicationLocales = LocaleList.forLanguageTags(to.tag)
    }

    fun change(to: Theme) {
        theme = to
        preferences.edit { putString(THEME, to.name) }
        uiMode.setApplicationNightMode(to.nightMode)
    }
}
