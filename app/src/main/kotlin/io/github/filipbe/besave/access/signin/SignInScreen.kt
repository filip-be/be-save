package io.github.filipbe.besave.access.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.syncing.SyncState
import io.github.filipbe.besave.ledger.syncing.describe

/** What a User sees until the phone has the Ledger. */
@Composable
fun SignInScreen(
    signInState: SignInState,
    syncState: SyncState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onTryAgain: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
        when (signInState) {
            SignInState.Loading -> CircularProgressIndicator()

            is SignInState.SignedOut -> {
                signInState.problem?.let { Message(stringResource(R.string.sign_in_failed, it)) }
                Button(onSignIn) { Text(stringResource(R.string.sign_in)) }
            }

            is SignInState.SignedIn -> {
                Message(stringResource(R.string.signed_in_as, signInState.user))
                when (syncState) {
                    SyncState.Syncing, SyncState.Done -> {
                        CircularProgressIndicator()
                        Message(stringResource(R.string.ledger_downloading))
                    }

                    SyncState.SignInExpired -> {
                        Message(describe(syncState))
                        Button(onSignIn) { Text(stringResource(R.string.sign_in)) }
                    }

                    SyncState.NoConnection, SyncState.Refused, SyncState.UpdateNeeded, is SyncState.Failed -> {
                        Message(if (syncState == SyncState.Refused) stringResource(R.string.access_refused) else describe(syncState))
                        Button(onTryAgain) { Text(stringResource(R.string.try_again)) }
                    }
                }
                TextButton(onSignOut) { Text(stringResource(R.string.sign_out)) }
            }
        }
    }
}

@Composable
private fun Message(text: String) = Text(text, textAlign = TextAlign.Center)
