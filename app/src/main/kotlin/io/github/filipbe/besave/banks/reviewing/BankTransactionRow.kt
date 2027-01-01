package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatIn
import io.github.filipbe.besave.transactions.formatPLN

/** All waiting Bank Transactions of one Merchant or Payer. */
@Composable
fun JointReviewRow(review: JointReview, onOpen: (JointReview) -> Unit) {
    val count = review.bankTransactions.size
    val total = review.bankTransactions.sumOf { it.amountPLN!! }.formatPLN()
    ListItem(
        modifier = Modifier.clickable { onOpen(review) },
        supportingContent = { Text(pluralStringResource(R.plurals.waiting_together, count, count, review.bankTransactions.first().date.format())) },
        trailingContent = { Text(if (review.direction == Direction.In) "+$total" else total, style = MaterialTheme.typography.bodyLarge) },
    ) {
        Text(review.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A Bank Transaction that waits for a Review. */
@Composable
fun BankTransactionRow(ledger: Ledger, bankTransaction: BankTransaction, onOpen: (BankTransaction) -> Unit) {
    val bankAccount = ledger.bankAccounts[bankTransaction.bankAccountId]?.name
    val amount = bankTransaction.amountPLN?.formatPLN() ?: bankTransaction.amount.formatIn(bankTransaction.currency)
    ListItem(
        modifier = Modifier.clickable { onOpen(bankTransaction) },
        supportingContent = { Text(listOfNotNull(bankTransaction.date.format(), bankAccount).joinToString(" · ")) },
        trailingContent = {
            Text(if (bankTransaction.direction == Direction.In) "+$amount" else amount, style = MaterialTheme.typography.bodyLarge)
        },
    ) {
        val title = bankTransaction.name.ifEmpty { bankTransaction.description }.ifEmpty { stringResource(R.string.no_name) }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
