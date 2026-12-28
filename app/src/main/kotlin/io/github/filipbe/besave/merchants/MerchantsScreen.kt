package io.github.filipbe.besave.merchants

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.categories.NameProblem
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.CategoryField
import java.time.Instant

/** Everyone the Users pay, with what happens to the next payment. */
@Composable
fun MerchantsScreen(ledger: Ledger, onOpen: (Merchant) -> Unit) {
    val merchants = remember(ledger) { ledger.sortedMerchants() }

    LazyColumn(Modifier.fillMaxSize()) {
        items(merchants, key = { it.id }) { merchant ->
            ListItem(
                modifier = Modifier.clickable { onOpen(merchant) },
                supportingContent = { Text(ledger.describeNext(merchant)) },
            ) { Text(merchant.name) }
        }
    }
}

/** What happens to the next payment to a [merchant]. */
@Composable
fun Ledger.describeNext(merchant: Merchant): String {
    val category = categories[merchant.categoryId]
    return when {
        merchant.alwaysAsk -> stringResource(R.string.always_ask)
        category == null -> stringResource(R.string.no_category)
        category.retired -> stringResource(R.string.retired_category, category.name)
        else -> category.name
    }
}

/** What the User is asked to confirm. */
private sealed interface Confirming {
    data class TakingOut(val name: String) : Confirming
    data class Joining(val other: Merchant) : Confirming
}

/** One [merchant] with all that Users can change about it. */
@Composable
fun MerchantScreen(
    ledger: Ledger,
    merchant: Merchant,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onChange: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onSave: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(merchant.name) }
    var categoryId by rememberSaveable { mutableStateOf(merchant.categoryId) }
    var alwaysAsk by rememberSaveable { mutableStateOf(merchant.alwaysAsk) }
    var problem by remember { mutableStateOf<NameProblem?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<Confirming?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.name)) },
            isError = problem != null,
            supportingText = problem?.let { { Text(describe(it)) } },
            singleLine = true,
        )
        AlwaysAskSwitch(alwaysAsk) { alwaysAsk = it }
        if (!alwaysAsk) {
            CategoryField(ledger, forIncome = false, merchant.categoryId, categoryId, problem = null, onSaveCategory) { categoryId = it }
        }
        Button(
            onClick = {
                problem = ledger.merchantNameProblem(name, merchant)
                val isChanged = Triple(name, categoryId, alwaysAsk) != Triple(merchant.name, merchant.categoryId, merchant.alwaysAsk)
                if (problem == null) onSave { user, now -> if (isChanged) editMerchant(merchant, name, categoryId, alwaysAsk, user, now) else Ledger() }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }

        Text(stringResource(R.string.names_at_the_bank), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        remember(ledger, merchant) { ledger.namesOf(merchant) }.forEach { bankName ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(bankName, Modifier.weight(1f))
                TextButton({ confirming = Confirming.TakingOut(bankName) }) { Text(stringResource(R.string.take_out)) }
            }
        }
        OutlinedButton({ picking = true }) { Text(stringResource(R.string.join_with_another)) }
    }

    if (picking) {
        MerchantPicker(ledger, except = merchant, onClose = { picking = false }) {
            picking = false
            confirming = Confirming.Joining(it)
        }
    }
    when (val current = confirming) {
        null -> {}

        is Confirming.TakingOut -> ConfirmDialog(
            title = stringResource(R.string.take_out_title, current.name),
            warning = stringResource(R.string.take_out_warning),
            action = stringResource(R.string.take_out),
            onConfirm = {
                if (confirming != null) onChange { user, now -> takeNameOut(current.name, user, now) } // Not a second fast tap.
                confirming = null
            },
            onCancel = { confirming = null },
        )

        is Confirming.Joining -> ConfirmDialog(
            title = stringResource(R.string.join_title, merchant.name, current.other.name),
            warning = stringResource(R.string.join_warning, current.other.name),
            action = stringResource(R.string.join),
            onConfirm = { onSave { user, now -> joinMerchants(merchant, current.other, user, now) } },
            onCancel = { confirming = null },
        )
    }
}

@Composable
fun AlwaysAskSwitch(alwaysAsk: Boolean, onChange: (Boolean) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().toggleable(alwaysAsk, role = Role.Switch, onValueChange = onChange),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.always_ask))
        Text(stringResource(R.string.always_ask_why), style = MaterialTheme.typography.bodySmall)
    }
    Switch(alwaysAsk, onCheckedChange = null)
}

/** All others, those with a similar name first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MerchantPicker(ledger: Ledger, except: Merchant, onClose: () -> Unit, onPick: (Merchant) -> Unit) {
    val others = remember(ledger, except) { (ledger.similarMerchants(except.name) + ledger.sortedMerchants()).distinct() - except }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        LazyColumn {
            items(others, key = { it.id }) { other ->
                ListItem(Modifier.clickable { onPick(other) }, supportingContent = { Text(ledger.describeNext(other)) }) { Text(other.name) }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, warning: String, action: String, onConfirm: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(title) },
    text = { Text(warning) },
    confirmButton = { TextButton(onConfirm) { Text(action) } },
    dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
)

@Composable
private fun describe(problem: NameProblem) = when (problem) {
    NameProblem.Missing -> stringResource(R.string.name_missing_merchant)
    is NameProblem.Taken -> stringResource(R.string.name_taken_merchant, problem.name)
}
