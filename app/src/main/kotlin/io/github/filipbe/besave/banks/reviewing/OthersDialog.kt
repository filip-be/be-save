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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf

/** Asks which others like [decided] get its Category too, by the ids of the Categories that they are in now. */
@Composable
fun OthersDialog(ledger: Ledger, decided: Transaction, onChange: (from: Set<String>) -> Unit, onLeave: () -> Unit) {
    var ticked by rememberSaveable { mutableStateOf(emptySet<String>()) }

    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text(stringResource(R.string.others_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.others_question, ledger.nameAtTheBank(decided), ledger.categoryOf(decided)!!.name))
                ledger.othersLike(decided).toList().sortedBy { (category, _) -> category.name }.forEach { (category, others) ->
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
        confirmButton = { TextButton({ onChange(ticked) }, enabled = ticked.isNotEmpty()) { Text(stringResource(R.string.change_others)) } },
        dismissButton = { TextButton(onLeave) { Text(stringResource(R.string.leave_others)) } },
    )
}
