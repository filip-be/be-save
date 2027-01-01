package io.github.filipbe.besave.orders

import android.app.PendingIntent
import android.content.Intent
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
import java.io.IOException

/** Says what keeps BeSave from finding Orders. Shows nothing while all is well. [unreadable] is how many payments wait for that reason. */
@Composable
fun GmailBanner(
    state: GmailState,
    problem: IOException?,
    unreadable: Int,
    busy: Boolean,
    onConnect: (openPage: (PendingIntent) -> Unit) -> Unit,
    onBack: (Intent?) -> Unit,
) {
    val connect = rememberConnect(onConnect, onBack)
    if (state != GmailState.Ended && problem == null && unreadable == 0) return

    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (state == GmailState.Ended) {
                Text(stringResource(R.string.gmail_ended))
                TextButton(connect, enabled = !busy) { Text(stringResource(R.string.allow_again)) }
            }
            problem?.let { Text(stringResource(R.string.gmail_not_searched, describeGmail(it))) }
            if (unreadable > 0) Text(pluralStringResource(R.plurals.emails_unreadable, unreadable, unreadable))
        }
    }
}
