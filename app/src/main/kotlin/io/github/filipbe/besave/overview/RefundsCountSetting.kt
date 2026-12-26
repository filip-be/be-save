package io.github.filipbe.besave.overview

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

private const val KEY = "refundsCount"

/** When Refunds count, remembered on this phone. */
class RefundsCountSetting(context: Context) {
    private val preferences = context.getSharedPreferences("overview", Context.MODE_PRIVATE)

    var value by mutableStateOf(RefundsCount.valueOf(preferences.getString(KEY, null) ?: RefundsCount.WithPurchase.name))
        private set

    fun change(to: RefundsCount) {
        value = to
        preferences.edit { putString(KEY, to.name) }
    }
}
