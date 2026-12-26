package io.github.filipbe.besave.access.signin

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.filipbe.besave.R

/** Warns when [waiting] changes would be lost. */
@Composable
fun SignOutDialog(waiting: Int, onSignOut: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.sign_out_title)) },
    text = {
        Text(
            if (waiting > 0) {
                pluralStringResource(R.plurals.sign_out_loses, waiting, waiting)
            } else {
                stringResource(R.string.sign_out_removes_ledger)
            }
        )
    },
    confirmButton = { TextButton(onSignOut) { Text(stringResource(R.string.sign_out)) } },
    dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
)
