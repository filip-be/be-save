package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.PLN
import io.github.filipbe.besave.transactions.formatIn

/** Where a Bank Transaction comes from and what the bank wrote about it. */
@Composable
fun BankDetails(ledger: Ledger, bankTransaction: BankTransaction, modifier: Modifier = Modifier) = Column(modifier) {
    ledger.bankAccounts[bankTransaction.bankAccountId]?.let { Text("${it.name} · ${it.bank}", style = MaterialTheme.typography.titleSmall) }
    if (bankTransaction.currency != PLN) Text(bankTransaction.amount.formatIn(bankTransaction.currency))
    if (bankTransaction.name.isNotEmpty()) Text(bankTransaction.name)
    if (bankTransaction.description.isNotEmpty()) {
        Text(bankTransaction.description, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
}
