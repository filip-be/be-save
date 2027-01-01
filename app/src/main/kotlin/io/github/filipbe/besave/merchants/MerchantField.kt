package io.github.filipbe.besave.merchants

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.FoundName
import io.github.filipbe.besave.transactions.MerchantMissing
import io.github.filipbe.besave.transactions.NameList
import io.github.filipbe.besave.transactions.ProblemText

/**
 * Shows the picked Merchant in one line, as the Category field does. [name] is empty as long as there is none, and [id]
 * is null for a new one, which the Ledger gets together with the Expense.
 *
 * If a [newName] at the bank looks like known Merchants, the User first says whether it is one of them. Only for
 * someone else can they pick from the full list.
 *
 * Where a Merchant need not be picked, [ifNone] says what that means, and the list has a way back to it.
 */
@Composable
fun MerchantField(
    ledger: Ledger,
    name: String,
    id: String?,
    problem: MerchantMissing?,
    newName: String = "",
    ifNone: String? = null,
    onPick: (name: String, id: String?) -> Unit,
) {
    val similar = remember(ledger, newName) { ledger.similarMerchants(newName) }
    val isSomeoneElse = name.isNotEmpty() && similar.none { it.id == id }
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        if (similar.isNotEmpty()) {
            Text(stringResource(R.string.is_it_the_same, newName))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (merchant in similar) {
                    FilterChip(merchant.id == id, { onPick(merchant.name, merchant.id) }, label = { Text(merchant.name) })
                }
                FilterChip(isSomeoneElse, { if (!isSomeoneElse) onPick(newName, null) }, label = { Text(stringResource(R.string.someone_else)) })
            }
        }
        if (similar.isEmpty() || isSomeoneElse) {
            val label = stringResource(R.string.merchant)
            val shown = name.ifEmpty { ifNone }
            OutlinedButton({ picking = true }) { Text(if (shown == null) label else "$label: $shown") }
        }
        problem?.let { ProblemText(it) }
    }
    if (picking) {
        MerchantList(ledger, name, id, newName, ifNone, onClose = { picking = false }) { pickedName, pickedId ->
            picking = false
            onPick(pickedName, pickedId)
        }
    }
}

/**
 * All of them, to be searched. If the right one is missing, the User adds it by the name they searched for, or by the
 * [newName]. The one called [picked] is picked now.
 */
@Composable
private fun MerchantList(
    ledger: Ledger,
    picked: String,
    pickedId: String?,
    newName: String,
    ifNone: String?,
    onClose: () -> Unit,
    onPick: (name: String, id: String?) -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val found = remember(ledger, typed) { ledger.findMerchants(typed) }
    val toAdd = if (typed.isBlank()) newName.takeIf { it != picked }.orEmpty() else typed.trim().takeIf(ledger::canAddMerchant).orEmpty()

    NameList(typed, { typed = it }, toAdd, onAdd = { onPick(toAdd, null) }, onClose) {
        if (ifNone != null && typed.isBlank()) item { FoundName(ifNone, next = null, picked.isEmpty()) { onPick("", null) } }
        items(found, key = { it.id }) { merchant ->
            FoundName(merchant.name, ledger.describeNext(merchant), merchant.id == pickedId) { onPick(merchant.name, merchant.id) }
        }
    }
}
