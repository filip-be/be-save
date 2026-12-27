package io.github.filipbe.besave.banks.bankaccounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import java.time.LocalDate

/**
 * Lets the User choose among the accounts of [connection] that BeSave does not import from yet, and the Starting Date if
 * nobody has done so before.
 */
@Composable
fun ChooseAccountsScreen(
    ledger: Ledger,
    connection: BankConnection,
    today: () -> LocalDate,
    onChoose: (choices: List<AccountChoice>, startsOn: LocalDate?) -> Unit,
) {
    val accounts = connection.accounts.filterNot { it.chosen }.associateBy { it.id }
    var choices by rememberSaveable { mutableStateOf(accounts.values.map(ledger::choiceOf)) }
    var firstDay by rememberSaveable { mutableStateOf(today().withDayOfYear(1)) }
    val startsOn = firstDay.takeIf { ledger.startingDate == null }
    val dateProblem = DateProblem.InFuture.takeIf { startsOn != null && startsOn > today() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.choose_accounts_of, connection.bank))
            choices.forEach { choice ->
                AccountFields(accounts[choice.accountId], choice) { changed ->
                    choices = choices.map { if (it.accountId == changed.accountId) changed else it }
                }
            }
            startsOn?.let { day ->
                Column {
                    Text(stringResource(R.string.starts_on))
                    DateField(day, dateProblem) { firstDay = it }
                }
            }
            Text(stringResource(R.string.account_missing), style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = { onChoose(choices.filter { it.chosen }, startsOn) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            enabled = canImport(choices) && dateProblem == null,
        ) { Text(stringResource(R.string.import_button)) }
    }
}

@Composable
private fun AccountFields(account: ConnectedAccount?, choice: AccountChoice, onChange: (AccountChoice) -> Unit) = Column {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(choice.chosen, role = Role.Checkbox) { onChange(choice.copy(chosen = it)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(choice.chosen, onCheckedChange = null, Modifier.padding(end = 12.dp))
        Column {
            Text(account?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
            val details = listOfNotNull(account?.number, account?.currency)
            if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (choice.chosen) {
        OutlinedTextField(
            value = choice.name,
            onValueChange = { onChange(choice.copy(name = it)) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            label = { Text(stringResource(R.string.name_in_besave)) },
            singleLine = true,
        )
    }
}
