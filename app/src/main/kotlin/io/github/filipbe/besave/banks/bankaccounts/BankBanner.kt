package io.github.filipbe.besave.banks.bankaccounts

import androidx.compose.foundation.layout.Column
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
import io.github.filipbe.besave.banks.BankAccess
import io.github.filipbe.besave.banks.BankProblem
import io.github.filipbe.besave.banks.needsRenewal
import io.github.filipbe.besave.transactions.format
import java.time.Instant
import java.time.ZoneId

/** Says what the User has to do so that imports go on. Shows nothing while all is well. */
@Composable
fun BankBanner(access: BankAccess, problem: BankProblem?, onLogIn: (bank: String) -> Unit) {
    val now = Instant.now()
    val ending = access.connections.filter { it.needsRenewal(now) }
    if (ending.isEmpty() && problem == null) return

    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            problem?.let { Text(describe(it)) }
            ending.forEach { connection ->
                val endsOn = connection.endsAt.atZone(ZoneId.systemDefault()).toLocalDate().format()
                Text(stringResource(if (connection.endsAt > now) R.string.connection_ends else R.string.connection_ended, connection.bank, endsOn))
                TextButton({ onLogIn(connection.bank) }) { Text(stringResource(R.string.log_in_to, connection.bank)) }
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
            stringResource(R.string.bank_not_connected_because, problem.bank, problem.reason)
        }

    is BankProblem.NotImported ->
        stringResource(R.string.not_imported, problem.failures.joinToString("\n") { "${it.bank}: ${it.problem}" })
}
