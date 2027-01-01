package io.github.filipbe.besave.settings.triallog

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.filipbe.besave.R
import kotlinx.coroutines.launch

/** Lets the app that the User picks read the log. */
class TrialLogFiles : FileProvider()

/** Lets the User record a trial, read what was recorded and share it. */
@Composable
fun TrialLogSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** Android asks with which app. */
    fun open(intentFor: (Uri) -> Intent) {
        scope.launch {
            val log = TrialLog.file() ?: return@launch
            val intent = intentFor(FileProvider.getUriForFile(context, "${context.packageName}.trial-log", log))
            context.startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).toggleable(TrialLog.isOn, role = Role.Switch, onValueChange = TrialLog::switch),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.trial_log), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.trial_log_what))
        }
        Switch(TrialLog.isOn, onCheckedChange = null)
    }
    if (TrialLog.isOn) {
        FlowRow {
            Button({ open { Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, it) } }) { Text(stringResource(R.string.trial_log_share)) }
            TextButton({ open { Intent(Intent.ACTION_VIEW).setDataAndType(it, "text/plain") } }) { Text(stringResource(R.string.trial_log_read)) }
        }
    }
}
