package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R

/** Asks a [question] about [count] of them, and which earlier ones change too, by the ids of the Categories that they are in now. Without [onOnlyThis], one that is different has to be opened. */
@Composable
fun QuestionDialog(question: Question, count: Int, onOnlyThis: (() -> Unit)?, onFromNowOn: (othersFrom: Set<String>) -> Unit, onCancel: () -> Unit) {
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    val decided = listOfNotNull(question.merchant, question.category?.name).joinToString(" · ").ifEmpty { stringResource(R.string.own_transfer) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (onOnlyThis == null) stringResource(R.string.from_now_on_title) else pluralStringResource(R.plurals.only_this_title, count)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (onOnlyThis == null) {
                        stringResource(R.string.from_now_on_question, question.name, decided)
                    } else {
                        pluralStringResource(R.plurals.only_this_question, count, question.name, decided)
                    }
                )
                if (question.others.isNotEmpty()) Text(stringResource(R.string.others_question), Modifier.padding(top = 16.dp))
                question.others.toList().sortedBy { (category) -> category.name }.forEach { (category, others) ->
                    val isTicked = category.id in ticked
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).toggleable(isTicked, role = Role.Checkbox) {
                            ticked = if (it) ticked + category.id else ticked - category.id
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(isTicked, onCheckedChange = null, Modifier.padding(end = 12.dp))
                        Text("${category.name} (${others.size})")
                    }
                }
            }
        },
        confirmButton = { TextButton({ onFromNowOn(ticked) }) { Text(stringResource(R.string.from_now_on)) } },
        dismissButton = {
            if (onOnlyThis == null) {
                TextButton(onCancel) { Text(stringResource(R.string.cancel)) }
            } else {
                TextButton(onOnlyThis) { Text(pluralStringResource(R.plurals.only_this, count)) }
            }
        },
    )
}
