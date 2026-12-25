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

@Composable
fun SignInScreen(
    state: SignInState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onCheckAgain: (user: String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
        when (state) {
            SignInState.Loading -> CircularProgressIndicator()

            is SignInState.SignedOut -> {
                state.problem?.let { Message(stringResource(R.string.sign_in_failed, it)) }
                Button(onSignIn) { Text(stringResource(R.string.sign_in)) }
            }

            is SignInState.SignedIn -> {
                Message(stringResource(R.string.signed_in_as, state.user))
                Message(describe(state.access))
                if (state.access == Access.SignInExpired) {
                    Button(onSignIn) { Text(stringResource(R.string.sign_in)) }
                } else {
                    Button({ onCheckAgain(state.user) }, enabled = state.access != Access.Checking) {
                        Text(stringResource(R.string.check_again))
                    }
                }
                TextButton(onSignOut) { Text(stringResource(R.string.sign_out)) }
            }
        }
    }
}

@Composable
private fun Message(text: String) = Text(text, textAlign = TextAlign.Center)

@Composable
private fun describe(access: Access) = when (access) {
    Access.Checking -> stringResource(R.string.access_checking)
    Access.Allowed -> stringResource(R.string.access_allowed)
    Access.Refused -> stringResource(R.string.access_refused)
    Access.SignInExpired -> stringResource(R.string.access_sign_in_expired)
    is Access.Failed -> stringResource(R.string.access_failed, access.problem)
}
