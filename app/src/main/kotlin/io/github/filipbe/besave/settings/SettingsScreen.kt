package io.github.filipbe.besave.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.overview.Choices

/** The settings of this phone, with those of [gmail] at the end. */
@Composable
fun SettingsScreen(gmail: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.language), style = MaterialTheme.typography.labelLarge)
        Choices(
            options = listOf(
                Language.SameAsPhone to stringResource(R.string.same_as_phone),
                Language.English to stringResource(R.string.language_english),
                Language.Polish to stringResource(R.string.language_polish),
            ),
            isChosen = { it == settings.language },
            onChoose = settings::change,
        )
        Text(stringResource(R.string.theme), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge)
        Choices(
            options = listOf(
                Theme.SameAsPhone to stringResource(R.string.same_as_phone),
                Theme.Light to stringResource(R.string.theme_light),
                Theme.Dark to stringResource(R.string.theme_dark),
            ),
            isChosen = { it == settings.theme },
            onChoose = settings::change,
        )
        gmail()
    }
}
