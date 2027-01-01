package io.github.filipbe.besave.transactions.income

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.FoundName
import io.github.filipbe.besave.transactions.NameList
import io.github.filipbe.besave.transactions.PayerMissing
import io.github.filipbe.besave.transactions.ProblemText

/** Shows the picked Payer in one line, as the Merchant field does. [name] is empty as long as there is none, and [newName] is what the bank gives. */
@Composable
fun PayerField(ledger: Ledger, name: String, problem: PayerMissing?, newName: String = "", onPick: (String) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        val label = stringResource(R.string.payer)
        OutlinedButton({ picking = true }) { Text(if (name.isEmpty()) label else "$label: $name") }
        problem?.let { ProblemText(it) }
    }
    if (picking) {
        PayerList(ledger, name, newName, onClose = { picking = false }) {
            picking = false
            onPick(it)
        }
    }
}

/** Everyone who has paid so far, to be searched. If the right one is missing, the User adds it by the name they searched for, or by the [newName]. */
@Composable
private fun PayerList(ledger: Ledger, picked: String, newName: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val found = remember(ledger, typed) { ledger.findPayers(typed) }
    val toAdd = typed.ifBlank { newName.takeIf { it != picked }.orEmpty() }.trim().takeIf(ledger::isNewPayer).orEmpty()

    NameList(typed, { typed = it }, toAdd, onAdd = { onPick(toAdd) }, onClose) {
        items(found, key = { it }) { payer ->
            FoundName(payer, ledger.categories[ledger.usualCategoryIdOf(payer)]?.name, isSameName(payer, picked)) { onPick(payer) }
        }
    }
}
