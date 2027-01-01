package io.github.filipbe.besave.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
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
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.BankTransactionRow
import io.github.filipbe.besave.banks.reviewing.JointReview
import io.github.filipbe.besave.banks.reviewing.JointReviewRow
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.suggesting.AcceptAll
import io.github.filipbe.besave.banks.suggesting.Suggestion
import io.github.filipbe.besave.banks.suggesting.SuggestionLine
import io.github.filipbe.besave.ledger.Ledger
import java.time.YearMonth

/**
 * Everything in the Ledger, newest first, below what waits for a Review: new Merchants and Payers, and then each month
 * of what has to be decided one by one under its heading. The [suggestions] are about what waits, by the ids of the Reviews.
 */
@Composable
fun TransactionList(
    ledger: Ledger,
    suggestions: Map<String, Suggestion>,
    onAccept: (List<Suggestion>) -> Unit,
    onReview: (JointReview) -> Unit,
    onReviewOne: (BankTransaction) -> Unit,
    onOpen: (Transaction) -> Unit,
    monthToReview: @Composable (YearMonth) -> Unit,
) {
    val transactions = remember(ledger) { ledger.transactions.newestFirst() }
    val reviews = remember(ledger) { ledger.findReviews() }
    val waiting = ledger.toReview.size

    @Composable
    fun Suggested(id: String) = suggestions[id]?.let { SuggestionLine(it, onAccept) }

    // A list even when it is empty, because only something that scrolls can be pulled to refresh.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ADD_BUTTON_SPACE)) {
        if (waiting > 0) {
            item {
                Text(stringResource(R.string.to_review, waiting), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                AcceptAll(suggestions.values.filter { it.isSure }, onAccept)
            }
            items(reviews.joint, key = { it.id }) { JointReviewRow(ledger, it, { Suggested(it.id) }, onReview) }
            reviews.single.forEach { (month, bankTransactions) ->
                item { monthToReview(month) }
                items(bankTransactions, key = { it.id }) { BankTransactionRow(ledger, it, suggestion = { Suggested(it.id) }, onOpen = onReviewOne) }
            }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
        }
        if (transactions.isEmpty() && waiting == 0) {
            item { Text(stringResource(R.string.no_transactions), Modifier.padding(16.dp)) }
        }
        items(transactions, key = { it.id }) { TransactionRow(ledger, it, onOpen) }
    }
}

@Composable
fun TransactionRow(ledger: Ledger, transaction: Transaction, onOpen: (Transaction) -> Unit) {
    val title = ledger.titleOf(transaction)
    val details = listOfNotNull(transaction.date.format(), ledger.otherSideOf(transaction), ledger.bankAccountOf(transaction)?.name)
    ListItem(
        modifier = Modifier.clickable { onOpen(transaction) },
        supportingContent = { Text(details.filter { it.isNotEmpty() }.joinToString(" · ")) },
        trailingContent = { Text(ledgerAmount(transaction), style = MaterialTheme.typography.bodyLarge) },
    ) {
        Text(if (transaction is Refund) stringResource(R.string.refund_of, title) else title)
    }
}

/** Its Category, or all of them if it is divided. */
@Composable
fun Ledger.titleOf(transaction: Transaction): String =
    categoriesOf(transaction).joinToString { it.name }.ifEmpty { stringResource(R.string.own_transfer) }

/** Money that came in stands out with a plus. */
private fun ledgerAmount(transaction: Transaction) = when (transaction.direction) {
    Direction.Out -> transaction.amountPLN.formatPLN()
    Direction.In -> "+${transaction.amountPLN.formatPLN()}"
}
