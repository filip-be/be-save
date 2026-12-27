package io.github.filipbe.besave.banks.missingnames

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankAccess
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.ledger.Ledger
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** The heading of the Bank Transactions of [month] that wait for a Review. It offers to get the names that are missing there. */
@Composable
fun MonthToReview(
    ledger: Ledger,
    access: BankAccess,
    month: YearMonth,
    busy: Boolean,
    onGetNames: (YearMonth) -> Unit,
    onLogIn: (BankConnection, YearMonth) -> Unit,
) = Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    val now = Instant.now()
    Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy")), style = MaterialTheme.typography.titleSmall)

    val count = access.connections.sumOf { connection -> ledger.missingNames(month, connection, now) { it.canAskForNames } }
    if (count > 0) {
        TextButton({ onGetNames(month) }, enabled = !busy) { Text(pluralStringResource(R.plurals.get_names, count, count)) }
    }
    for (connection in access.connections) {
        val refused = ledger.missingNames(month, connection, now) { it.needsLoginForNames }
        if (refused > 0) {
            TextButton({ onLogIn(connection, month) }, enabled = !busy) {
                Text(pluralStringResource(R.plurals.log_in_for_names, refused, connection.bank, refused))
            }
        }
    }
}
