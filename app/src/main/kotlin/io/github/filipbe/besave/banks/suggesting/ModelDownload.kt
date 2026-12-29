package io.github.filipbe.besave.banks.suggesting

import android.text.format.Formatter.formatShortFileSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import java.io.IOException

/** Lets the User get the model, and delete it again. */
@Composable
fun ModelDownload(model: ModelFile, onDownload: (mayCost: Boolean) -> Unit) {
    val context = LocalContext.current
    fun size(bytes: Long) = formatShortFileSize(context, bytes)

    Text(stringResource(R.string.suggestions), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge)
    Text(stringResource(R.string.model_why))

    when (val state = model.state) {
        is ModelState.Missing -> {
            state.problem?.let { Text(describe(it, size(model.size)), color = MaterialTheme.colorScheme.error) }
            FlowRow {
                Button({ onDownload(false) }) {
                    Text(
                        if (state.loaded == 0L) stringResource(R.string.download_model, size(model.size))
                        else stringResource(R.string.download_model_rest, size(model.size - state.loaded))
                    )
                }
                if (state.problem is NoWifiException) TextButton({ onDownload(true) }) { Text(stringResource(R.string.download_model_anyway)) }
                if (state.loaded > 0) DeleteButton(model)
            }
        }

        is ModelState.Loading -> {
            Text(stringResource(R.string.model_loading, size(state.loaded), size(model.size)))
            LinearProgressIndicator({ state.loaded.toFloat() / model.size }, Modifier.keepScreenOn())
        }

        ModelState.Checking -> Text(stringResource(R.string.model_checking), Modifier.keepScreenOn())

        ModelState.Ready -> {
            Text(stringResource(R.string.model_ready, size(model.size)))
            DeleteButton(model)
        }
    }
}

@Composable
private fun DeleteButton(model: ModelFile) = TextButton(model::delete) { Text(stringResource(R.string.delete_model)) }

@Composable
private fun describe(problem: IOException, size: String) = when (problem) {
    is NoWifiException -> stringResource(R.string.model_needs_wifi)
    is NoSpaceException -> stringResource(R.string.model_needs_space, size)
    is WrongFileException -> stringResource(R.string.model_wrong_file)
    else -> stringResource(R.string.model_not_loaded, problem.message.orEmpty())
}
