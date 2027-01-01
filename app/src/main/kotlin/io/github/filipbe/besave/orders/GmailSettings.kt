package io.github.filipbe.besave.orders

import android.app.PendingIntent
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.NoConnectionException
import java.io.IOException

/** What the User has to know when BeSave could not do what they asked. */
sealed interface GmailProblem {
    /** There is no [reason] if the User gave up on Google's page. */
    data class NotConnected(val reason: IOException? = null) : GmailProblem

    /** Nobody knows whether Google still allows it. */
    data class NotChecked(val reason: IOException) : GmailProblem

    /** BeSave stopped reading, but Google still has the permission. */
    data class NotEndedAtGoogle(val reason: IOException) : GmailProblem
}

/** Lets the User connect their own Gmail. */
@Composable
fun GmailSettings(
    state: GmailState,
    problem: GmailProblem?,
    busy: Boolean,
    onOpen: () -> Unit,
    onConnect: (openPage: (PendingIntent) -> Unit) -> Unit,
    onBack: (Intent?) -> Unit,
    onDisconnect: () -> Unit,
) {
    LaunchedEffect(Unit) { onOpen() }
    val connect = rememberConnect(onConnect, onBack)

    Text(stringResource(R.string.gmail), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge)
    Text(stringResource(R.string.gmail_why))
    problem?.let { Text(describe(it), color = MaterialTheme.colorScheme.error) }
    when (state) {
        GmailState.NotConnected -> Button(connect, enabled = !busy) { Text(stringResource(R.string.connect_gmail)) }

        GmailState.Connected -> {
            // Only once Gmail has answered.
            if (!busy && problem !is GmailProblem.NotChecked) Text(stringResource(R.string.gmail_connected))
            TextButton(onDisconnect, enabled = !busy) { Text(stringResource(R.string.disconnect_gmail)) }
        }

        GmailState.Ended -> {
            Text(stringResource(R.string.gmail_ended))
            FlowRow {
                Button(connect, enabled = !busy) { Text(stringResource(R.string.allow_again)) }
                TextButton(onDisconnect, enabled = !busy) { Text(stringResource(R.string.disconnect_gmail)) }
            }
        }
    }
}

/** Lets the User allow it on Google's page, if Google has something to ask. */
@Composable
fun rememberConnect(onConnect: (openPage: (PendingIntent) -> Unit) -> Unit, onBack: (Intent?) -> Unit): () -> Unit {
    val google = rememberLauncherForActivityResult(StartIntentSenderForResult()) { onBack(it.data) }
    return { onConnect { page -> google.launch(IntentSenderRequest.Builder(page).build()) } }
}

@Composable
private fun describe(problem: GmailProblem): String = when (problem) {
    is GmailProblem.NotConnected ->
        if (problem.reason == null) {
            stringResource(R.string.gmail_not_connected)
        } else {
            stringResource(R.string.gmail_not_connected_because, describeGmail(problem.reason))
        }

    is GmailProblem.NotChecked -> stringResource(R.string.gmail_not_checked, describeGmail(problem.reason))

    is GmailProblem.NotEndedAtGoogle -> stringResource(R.string.gmail_not_ended_at_google, describeGmail(problem.reason))
}

/** Explains what the User can do something about. */
@Composable
fun describeGmail(reason: IOException): String = when (reason) {
    is NoConnectionException -> stringResource(R.string.sync_no_connection)
    is GmailNotAllowedException -> stringResource(R.string.gmail_ended)
    else -> reason.message.orEmpty()
}
