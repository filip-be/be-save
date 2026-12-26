package io.github.filipbe.besave.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.ADD_BUTTON_SPACE
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger

/** Everything in the Ledger, newest first. */
@Composable
fun TransactionList(ledger: Ledger, onOpen: (Transaction) -> Unit) {
    val transactions = remember(ledger) { (ledger.expenses.values + ledger.refunds.values).newestFirst() }

    // A list even when it is empty, because only something that scrolls can be pulled to refresh.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ADD_BUTTON_SPACE)) {
        if (transactions.isEmpty()) {
            item { Text(stringResource(R.string.no_transactions), Modifier.padding(16.dp)) }
        }
        items(transactions, key = { it.id }) { TransactionRow(ledger, it, onOpen) }
    }
}

@Composable
fun TransactionRow(ledger: Ledger, transaction: Transaction, onOpen: (Transaction) -> Unit) {
    val category = ledger.categoryOf(transaction).name
    val merchant = ledger.expenseOf(transaction).merchant
    ListItem(
        modifier = Modifier.clickable { onOpen(transaction) },
        supportingContent = { Text(listOf(transaction.date.format(), merchant).filter { it.isNotEmpty() }.joinToString(" · ")) },
        trailingContent = { Text(ledgerAmount(transaction), style = MaterialTheme.typography.bodyLarge) },
    ) {
        Text(if (transaction is Refund) stringResource(R.string.refund_of, category) else category)
    }
}

/** Refunds stand out with a plus, because the money came back. */
private fun ledgerAmount(transaction: Transaction) =
    if (transaction is Refund) "+${transaction.amountPLN.formatPLN()}" else transaction.amountPLN.formatPLN()
