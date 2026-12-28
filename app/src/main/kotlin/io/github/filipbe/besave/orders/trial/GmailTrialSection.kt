package io.github.filipbe.besave.orders.trial

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.orders.Gmail
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.describeGmail
import io.github.filipbe.besave.transactions.Direction

/** Shows only how many emails there are for what is [waiting], and on which days. */
@Composable
fun GmailTrialSection(gmail: Gmail, waiting: Collection<BankTransaction>) {
    if (gmail.state == GmailState.NotConnected) return
    val trial = viewModel { GmailTrial(gmail) }

    Text(stringResource(R.string.gmail_trial), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge)
    Text(stringResource(R.string.gmail_trial_why))
    if (trial.running) {
        LinearProgressIndicator({ trial.found.size.toFloat() / trial.total }, Modifier.keepScreenOn())
    } else {
        Button({ trial.search(waiting) }, enabled = waiting.isNotEmpty()) {
            Text(stringResource(if (trial.problem == null) R.string.gmail_trial_search else R.string.gmail_trial_go_on))
        }
    }
    trial.problem?.let { Text(stringResource(R.string.gmail_trial_stopped, describeGmail(it)), color = MaterialTheme.colorScheme.error) }
    if (trial.running || trial.problem != null || trial.found.isNotEmpty()) {
        Text(pluralStringResource(R.plurals.gmail_trial_searched, trial.total, trial.found.size, trial.total))
    }
    count(trial.found).forEach { CountRow(it) }
}

@Composable
private fun CountRow(count: EmailCount) {
    val service = count.kind.service ?: stringResource(R.string.gmail_trial_others)
    val direction = stringResource(if (count.kind.direction == Direction.Out) R.string.gmail_trial_out else R.string.gmail_trial_in)
    Text("$service, $direction", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    val expected = count.kind.expected
    Text(stringResource(R.string.gmail_trial_counts, signed(expected.first), signed(expected.last), count.none, count.one, count.several))
    if (count.emailsByDay.isNotEmpty()) {
        val byDay = count.emailsByDay.entries.joinToString(" · ") { (day, emails) -> "${signed(day)}: $emails" }
        val searched = count.kind.searched
        Text(stringResource(R.string.gmail_trial_by_day, signed(searched.first), signed(searched.last), byDay))
    }
    if (count.fromOthers > 0) Text(stringResource(R.string.gmail_trial_from_others, count.kind.service.orEmpty(), count.fromOthers))
}

/** −3, 0 or +14. */
private fun signed(day: Int) = if (day == 0) "0" else "%+d".format(day).replace('-', '−')
