package io.github.filipbe.besave.banks.bankaccounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.ACTION_REQUIRED
import io.github.filipbe.besave.banks.BankAccess
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankException
import io.github.filipbe.besave.banks.BankNotListedException
import io.github.filipbe.besave.banks.BankProblem
import io.github.filipbe.besave.banks.NO_ACCOUNTS_ADDED
import io.github.filipbe.besave.banks.NoOpenAccountException
import io.github.filipbe.besave.banks.RATE_LIMIT_EXCEEDED
import io.github.filipbe.besave.banks.importing.UndatedException
import io.github.filipbe.besave.banks.isImported
import io.github.filipbe.besave.banks.needsRenewal
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.format
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/** Says what the User has to do so that imports go on. Shows nothing while all is well. */
@Composable
fun BankBanner(
    ledger: Ledger,
    access: BankAccess,
    problem: BankProblem?,
    onRenew: (BankConnection) -> Unit,
    onPause: (accountId: String) -> Unit,
    onPickBank: (renews: String?) -> Unit,
) {
    val now = Instant.now()
    val (leftBehind, others) = access.connections.partition { it.isLeftBehind }
    val ending = others.filter { it.needsRenewal(now) }
    val missing = leftBehind.filter { connection -> connection.accounts.any { it.isImported } }
    val incomplete = (others - ending).filter { connection -> connection.accounts.any { it.isImported && it.mayLackOlder } }
    if (ending.isEmpty() && missing.isEmpty() && incomplete.isEmpty() && problem == null) return

    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            problem?.let { Text(describe(it)) }
            if (problem is BankProblem.NotConnected && problem.reason is BankNotListedException) {
                TextButton({ onPickBank(problem.reason.renews) }) { Text(stringResource(R.string.pick_bank_again)) }
            }
            ending.forEach { connection ->
                val endsOn = connection.endsAt.atZone(ZoneId.systemDefault()).toLocalDate().format()
                Text(stringResource(if (connection.endsAt > now) R.string.connection_ends else R.string.connection_ended, connection.bank, endsOn))
                TextButton({ onRenew(connection) }) { Text(stringResource(R.string.log_in_to, connection.bank)) }
            }
            incomplete.forEach { connection ->
                Text(stringResource(R.string.older_may_be_missing, connection.bank))
                TextButton({ onRenew(connection) }) { Text(stringResource(R.string.log_in_to, connection.bank)) }
            }
            missing.forEach { connection ->
                val accounts = connection.accounts.filter { it.isImported }
                val names = accounts.joinToString { ledger.bankAccounts[it.id]?.name ?: it.name }
                Text(stringResource(R.string.accounts_not_returned, connection.bank, names))
                FlowRow {
                    TextButton({ onRenew(connection) }) { Text(stringResource(R.string.log_in_to, connection.bank)) }
                    TextButton({ accounts.forEach { onPause(it.id) } }) { Text(stringResource(R.string.pause_imports)) }
                }
            }
        }
    }
}

@Composable
private fun describe(problem: BankProblem): String = when (problem) {
    is BankProblem.NotConnected ->
        if (problem.reason == null) {
            stringResource(R.string.bank_not_connected, problem.bank)
        } else {
            stringResource(R.string.bank_not_connected_because, problem.bank, describe(problem.reason))
        }

    is BankProblem.NamesRefused ->
        stringResource(if (problem.isFinal) R.string.names_refused_finally else R.string.names_refused, problem.bank)

    is BankProblem.NamesNotFound -> stringResource(R.string.names_not_found, problem.bank, describe(problem.reason))

    is BankProblem.NotImported ->
        stringResource(R.string.not_imported, problem.failures.map { "${it.bank}: ${describe(it.reason)}" }.joinToString("\n"))
}

/** Explains what the User can do something about. */
@Composable
private fun describe(reason: IOException): String {
    val explanation = when (reason) {
        is BankNotListedException -> R.string.bank_not_listed
        is NoOpenAccountException -> R.string.no_open_account
        is UndatedException -> R.string.payment_without_a_day
        is BankException -> when (reason.error) {
            NO_ACCOUNTS_ADDED -> R.string.no_accounts_linked
            RATE_LIMIT_EXCEEDED -> R.string.bank_allows_no_more
            ACTION_REQUIRED -> R.string.bank_wants_something
            else -> null
        }
        else -> null
    }
    return explanation?.let { stringResource(it) } ?: reason.message.orEmpty()
}
