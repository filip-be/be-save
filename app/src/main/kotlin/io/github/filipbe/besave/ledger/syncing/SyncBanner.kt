package io.github.filipbe.besave.ledger.syncing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R

/** Says what keeps the Ledger from being in sync. Shows nothing while all is well. */
@Composable
fun SyncBanner(state: SyncState, waiting: Int, onSignIn: () -> Unit) {
    val ok = state == SyncState.Syncing || state == SyncState.Done
    if (ok && waiting == 0) return

    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (!ok) Text(describe(state))
            if (waiting > 0) Text(pluralStringResource(R.plurals.waiting, waiting, waiting))
            if (state == SyncState.SignInExpired) {
                TextButton(onSignIn) { Text(stringResource(R.string.sign_in)) }
            }
        }
    }
}

@Composable
fun describe(state: SyncState): String = when (state) {
    SyncState.Syncing, SyncState.Done -> ""
    SyncState.NoConnection -> stringResource(R.string.sync_no_connection)
    SyncState.SignInExpired -> stringResource(R.string.sync_sign_in_expired)
    SyncState.Refused -> stringResource(R.string.sync_refused)
    SyncState.UpdateNeeded -> stringResource(R.string.sync_update_needed)
    is SyncState.Failed -> stringResource(R.string.sync_failed, state.problem)
}
