package io.github.filipbe.besave.banks.bankaccounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankAccess
import io.github.filipbe.besave.banks.BankAccount
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.format
import java.time.LocalDate
import java.time.ZoneId

/** Everyone's Bank Accounts, and below them the banks that this phone is connected to. */
@Composable
fun BankAccountsScreen(
    ledger: Ledger,
    access: BankAccess,
    busy: Boolean,
    today: () -> LocalDate,
    onRename: (BankAccount, String) -> Unit,
    onStartOn: (LocalDate) -> Unit,
    onPause: (accountId: String, paused: Boolean) -> Unit,
    onChooseAccounts: (BankConnection) -> Unit,
    onRenew: (BankConnection) -> Unit,
    onAddBank: () -> Unit,
    onRegistration: () -> Unit,
) {
    var renamedId by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = access.connections.flatMap { it.accounts }.associateBy { it.id }

    LazyColumn(Modifier.fillMaxSize()) {
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (ledger.bankAccounts.isEmpty()) {
            item { Text(stringResource(R.string.no_bank_accounts), Modifier.padding(16.dp)) }
        }
        items(ledger.bankAccounts.values.sortedBy { it.name.lowercase() }, key = { it.id }) { bankAccount ->
            val connected = mine[bankAccount.id]?.takeIf { it.chosen }
            ListItem(
                modifier = Modifier.clickable { renamedId = bankAccount.id },
                supportingContent = { Text(describe(bankAccount)) },
                trailingContent = connected?.let {
                    {
                        val label = stringResource(R.string.import_from, bankAccount.name)
                        Switch(
                            checked = !it.paused,
                            onCheckedChange = { on -> onPause(it.id, !on) },
                            modifier = Modifier.semantics { contentDescription = label },
                        )
                    }
                },
            ) { Text(bankAccount.name) }
        }

        ledger.startingDate?.let { startingDate -> item { StartingDateRow(startingDate.day, today, onStartOn) } }

        items(access.connections, key = { it.sessionId }) { ConnectionRow(it, onChooseAccounts, onRenew) }
        item { Button(onAddBank, Modifier.padding(16.dp)) { Text(stringResource(R.string.connect_bank)) } }
        if (access.applicationId != null) {
            item { TextButton(onRegistration, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.registration)) } }
        }
    }

    ledger.bankAccounts[renamedId]?.let { bankAccount ->
        RenameDialog(
            bankAccount = bankAccount,
            onSave = {
                renamedId = null
                onRename(bankAccount, it)
            },
            onCancel = { renamedId = null },
        )
    }
}

@Composable
private fun StartingDateRow(day: LocalDate, today: () -> LocalDate, onChange: (LocalDate) -> Unit) = Column(Modifier.padding(16.dp)) {
    var problem by remember { mutableStateOf<DateProblem?>(null) }

    Text(stringResource(R.string.starts_on))
    DateField(day, problem) { picked ->
        problem = DateProblem.InFuture.takeIf { picked > today() }
        if (problem == null && picked != day) onChange(picked)
    }
}

/** The last digits are enough to tell accounts apart. */
private fun describe(bankAccount: BankAccount) =
    listOfNotNull(bankAccount.bank, bankAccount.number?.let { "…${it.takeLast(4)}" }).joinToString(" · ")

@Composable
private fun ConnectionRow(connection: BankConnection, onChooseAccounts: (BankConnection) -> Unit, onRenew: (BankConnection) -> Unit) =
    Column(Modifier.padding(16.dp)) {
        val endsOn = connection.endsAt.atZone(ZoneId.systemDefault()).toLocalDate()
        Text(connection.bank, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.connected_until, endsOn.format()))
        TextButton({ onRenew(connection) }) { Text(stringResource(R.string.log_in_again)) }
        if (connection.accounts.any { !it.chosen }) {
            TextButton({ onChooseAccounts(connection) }) { Text(stringResource(R.string.choose_accounts)) }
        }
    }

@Composable
private fun RenameDialog(bankAccount: BankAccount, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val name = rememberTextFieldState(bankAccount.name)

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.rename_bank_account)) },
        text = {
            OutlinedTextField(name, label = { Text(stringResource(R.string.name)) }, lineLimits = TextFieldLineLimits.SingleLine)
        },
        confirmButton = {
            TextButton({ onSave(name.text.toString()) }, enabled = name.text.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
