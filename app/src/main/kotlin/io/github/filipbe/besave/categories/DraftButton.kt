package io.github.filipbe.besave.categories

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.filipbe.besave.R
import java.io.IOException
import kotlinx.coroutines.launch

/** Writes drafts for the User, if this phone can. */
val LocalTextWriter = staticCompositionLocalOf<TextWriter?> { null }

/** Drafts [whatBelongs] in the Category called [name]. It never replaces what is already there. */
@Composable
fun DraftButton(name: String, whatBelongs: TextFieldState) {
    val writer = LocalTextWriter.current ?: return
    val isAvailable by produceState(false, writer) { value = writer.isAvailable() }
    var writing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (!isAvailable || name.isBlank() || whatBelongs.text.isNotBlank()) return
    TextButton(
        onClick = {
            writing = true
            scope.launch {
                val draft = try {
                    writer.write(promptForWhatBelongs(name.trim()))
                } catch (_: IOException) {
                    ""
                }
                failed = draft.isBlank()
                if (whatBelongs.text.isBlank()) whatBelongs.setTextAndPlaceCursorAtEnd(draft)
                writing = false
            }
        },
        enabled = !writing,
    ) { Text(stringResource(if (writing) R.string.drafting else R.string.draft)) }
    if (failed) Text(stringResource(R.string.no_draft), color = MaterialTheme.colorScheme.error)
}
