package io.github.filipbe.besave.banks.suggesting.trial

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.filipbe.besave.R
import io.github.filipbe.besave.categories.TextWriter
import io.github.filipbe.besave.categories.promptForWhatBelongs
import java.io.IOException
import kotlinx.coroutines.launch

/** What Users may add to the starter Categories. */
private val NAMES = listOf("Kot", "Dziecko", "Ogród", "Chemia domowa", "Edukacja")

/** Lets the User judge what a phone that can write says about Categories. */
@Composable
fun DraftTrial(writer: TextWriter) {
    val isAvailable by produceState<Boolean?>(null) { value = writer.isAvailable() }
    var drafts by remember { mutableStateOf(emptyMap<String, String>()) }
    var problem by remember { mutableStateOf<IOException?>(null) }
    var writing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (isAvailable == null) return
    Heading(stringResource(R.string.model_trial_drafts))
    if (isAvailable == false) {
        Text(stringResource(R.string.model_trial_no_drafts))
        return
    }
    Button(
        onClick = {
            writing = true
            scope.launch {
                problem = null
                try {
                    for (name in NAMES) drafts += name to writer.write(promptForWhatBelongs(name))
                } catch (e: IOException) {
                    problem = e
                }
                writing = false
            }
        },
        enabled = !writing,
    ) { Text(stringResource(R.string.model_trial_draft)) }
    for ((name, draft) in drafts) Text("$name: $draft")
    problem?.let { Text(stringResource(R.string.model_trial_stopped, it.message.orEmpty()), color = MaterialTheme.colorScheme.error) }
}
