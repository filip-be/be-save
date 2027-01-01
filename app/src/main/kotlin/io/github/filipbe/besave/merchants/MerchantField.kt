package io.github.filipbe.besave.merchants

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.MerchantMissing
import io.github.filipbe.besave.transactions.ProblemText

/**
 * Shows the picked Merchant in one line, as the Category field does. [name] is empty as long as there is none, and [id]
 * is null for a new one, which the Ledger gets together with the Expense.
 *
 * If a [newName] at the bank looks like known Merchants, the User first says whether it is one of them. Only for
 * someone else can they pick from the full list.
 */
@Composable
fun MerchantField(
    ledger: Ledger,
    name: String,
    id: String?,
    problem: MerchantMissing?,
    newName: String = "",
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
            OutlinedButton({ picking = true }) { Text(if (name.isEmpty()) label else "$label: $name") }
        }
        problem?.let { ProblemText(it) }
    }
    if (picking) {
        MerchantList(ledger, id, newName.takeIf { it != name }.orEmpty(), onClose = { picking = false }) { pickedName, pickedId ->
            picking = false
            onPick(pickedName, pickedId)
        }
    }
}

/** All of them, to be searched. If the right one is missing, the User adds it by the name they searched for, or by the [newName]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MerchantList(ledger: Ledger, pickedId: String?, newName: String, onClose: () -> Unit, onPick: (name: String, id: String?) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val found = remember(ledger, typed) { ledger.findMerchants(typed) }
    val toAdd = if (typed.isBlank()) newName else typed.trim().takeIf(ledger::canAddMerchant).orEmpty()

    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(Modifier.fillMaxSize()) { // So that the search stays in its place, however few it finds.
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text(stringResource(R.string.search_or_add)) },
                singleLine = true,
            )
            LazyColumn {
                if (toAdd.isNotEmpty()) {
                    item {
                        ListItem(
                            onClick = { onPick(toAdd, null) },
                            leadingContent = { Icon(painterResource(R.drawable.add), contentDescription = null) },
                            colors = colors,
                        ) { Text(stringResource(R.string.add_merchant, toAdd)) }
                    }
                }
                items(found, key = { it.id }) { merchant ->
                    ListItem(
                        selected = merchant.id == pickedId,
                        onClick = { onPick(merchant.name, merchant.id) },
                        supportingContent = { Text(ledger.describeNext(merchant)) },
                        colors = colors,
                    ) { Text(merchant.name) }
                }
            }
        }
    }
}
