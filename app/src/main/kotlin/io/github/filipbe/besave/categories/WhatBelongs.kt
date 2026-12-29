package io.github.filipbe.besave.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Long enough to go on typing the name. */
private val PAUSE = 1.seconds

/** Finds kinds of shops that may belong in a new Category, more of them with each list. Finds none if this phone cannot tell. */
val LocalKindsOfShops = staticCompositionLocalOf<(category: String) -> Flow<List<String>>> { { emptyFlow() } }

@Composable
fun WhatBelongsField(text: TextFieldState) = OutlinedTextField(
    state = text,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.what_belongs)) },
    placeholder = { Text(stringResource(R.string.what_belongs_example)) },
)

/** Kinds of shops that may belong in a new Category called [name]. A tap adds one to [whatBelongs]. */
@Composable
fun KindsOfShopsFor(name: String, whatBelongs: TextFieldState) {
    val find = LocalKindsOfShops.current
    var kinds by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(name.trim()) {
        kinds = emptyList()
        if (name.isBlank()) return@LaunchedEffect
        delay(PAUSE)
        find(name.trim()).collect { kinds = it }
    }

    val offered = kinds - partsOf(whatBelongs.text).toSet()
    if (offered.isEmpty()) return
    Text(stringResource(R.string.tap_what_belongs), style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (kind in offered) {
            SuggestionChip({ whatBelongs.setTextAndPlaceCursorAtEnd((partsOf(whatBelongs.text) + kind).joinToString()) }, label = { Text(kind) })
        }
    }
}

private fun partsOf(text: CharSequence) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
