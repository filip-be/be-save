package io.github.filipbe.besave.banks.suggesting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatPLN

/** What BeSave suggests for one row of the list. A tap accepts it if it is sure. */
@Composable
fun SuggestionLine(suggestion: Suggestion, onAccept: (List<Suggestion>) -> Unit) {
    if (suggestion.isSure) {
        SuggestionChip({ onAccept(listOf(suggestion)) }, label = { Text(stringResource(R.string.accept_one, describe(suggestion))) })
    } else {
        Text(stringResource(R.string.perhaps, describe(suggestion)))
    }
}

/**
 * Accepts all [sure] ones at once, after the User has seen them. One alone has its own button. New ones do not join while
 * the User reads, and one that has changed or was decided goes away.
 */
@Composable
fun AcceptAll(sure: List<Suggestion>, onAccept: (List<Suggestion>) -> Unit) {
    /** Those that the question began with, or null if it is not open. */
    var asked by remember { mutableStateOf<List<Suggestion>?>(null) }

    if (sure.size > 1) {
        Button({ asked = sure }, Modifier.padding(horizontal = 16.dp)) { Text(pluralStringResource(R.plurals.accept_suggestions, sure.size, sure.size)) }
    }
    val seen = asked?.filter { it in sure } ?: return
    if (seen.isEmpty()) {
        LaunchedEffect(Unit) { asked = null }
        return
    }
    AlertDialog(
        onDismissRequest = { asked = null },
        title = { Text(pluralStringResource(R.plurals.accept_suggestions_title, seen.size, seen.size)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(seen, key = { it.id }) { AcceptedRow(it) }
            }
        },
        confirmButton = {
            TextButton({
                asked = null
                onAccept(seen)
            }) { Text(stringResource(R.string.accept)) }
        },
        dismissButton = { TextButton({ asked = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AcceptedRow(suggestion: Suggestion) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val waiting = suggestion.waiting
    Column(Modifier.weight(1f)) {
        val title = waiting.name.ifBlank { waiting.first.description }.ifBlank { stringResource(R.string.no_name) }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(describe(suggestion), style = MaterialTheme.typography.bodySmall)
    }
    val count = waiting.bankTransactions.size
    Text(pluralStringResource(R.plurals.payments, count, count), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun describe(suggestion: Suggestion): String {
    val expense = suggestion.refundOf?.expense
    return when {
        suggestion.asksAlways -> stringResource(R.string.always_ask)
        expense != null -> stringResource(R.string.refund_of_payment, suggestion.refundOf.amountPLN.formatPLN(), expense.date.format())
        suggestion.decision == Decision.OwnTransfer -> stringResource(R.string.own_transfer)
        else -> suggestion.categories.first().name
    }
}
