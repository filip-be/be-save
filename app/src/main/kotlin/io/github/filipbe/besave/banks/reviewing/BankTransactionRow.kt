package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.describe
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatIn
import io.github.filipbe.besave.transactions.formatPLN

/** All waiting Bank Transactions of one Merchant or Payer, with the [suggestion] about them. */
@Composable
fun JointReviewRow(ledger: Ledger, review: JointReview, suggestion: @Composable () -> Unit, onOpen: (JointReview) -> Unit) {
    val count = review.bankTransactions.size
    val total = review.bankTransactions.sumOf { ledger.amountIn(review, it)!! }.formatPLN()
    ListItem(
        modifier = Modifier.clickable { onOpen(review) },
        supportingContent = {
            Column {
                Text(pluralStringResource(R.plurals.waiting_together, count, count, review.bankTransactions.first().date.format()))
                suggestion()
            }
        },
        trailingContent = { Text(if (review.direction == Direction.In) "+$total" else total, style = MaterialTheme.typography.bodyLarge) },
    ) {
        Text(review.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A Bank Transaction that waits for a Review, maybe in the one for all of [review]. Then it shows only what that Merchant
 * got. [shopItems] are the products in the email of a shop, which only this phone knows.
 */
@Composable
fun BankTransactionRow(
    ledger: Ledger,
    bankTransaction: BankTransaction,
    review: JointReview? = null,
    shopItems: List<Item> = emptyList(),
    suggestion: @Composable () -> Unit = {},
    onOpen: (BankTransaction) -> Unit,
) {
    val whole = bankTransaction.amountPLN?.formatPLN() ?: bankTransaction.amount.formatIn(bankTransaction.currency)
    val amount = review?.let { ledger.amountIn(it, bankTransaction) }?.formatPLN() ?: whole
    val details = listOfNotNull(
        bankTransaction.date.format(),
        ledger.bankAccounts[bankTransaction.bankAccountId]?.name,
        if (amount == whole) null else stringResource(R.string.share_of, whole),
    )
    val sellers = ledger.orders[bankTransaction.id]?.sellers.orEmpty().filter { review == null || review.isAbout(it) }
    ListItem(
        modifier = Modifier.clickable { onOpen(bankTransaction) },
        supportingContent = {
            Column {
                Text(details.joinToString(" · "))
                val items = sellers.flatMap { it.items }
                if (items.isNotEmpty()) Text(items.joinToString { it.describe() }, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val onlyHere = shopItems.filter { shopItem -> items.none { it.name == shopItem.name } }
                if (onlyHere.isNotEmpty()) Text(stringResource(R.string.only_in_your_email, onlyHere.joinToString { it.describe() }), maxLines = 4, overflow = TextOverflow.Ellipsis)
                suggestion()
            }
        },
        trailingContent = {
            Text(if (bankTransaction.direction == Direction.In) "+$amount" else amount, style = MaterialTheme.typography.bodyLarge)
        },
    ) {
        val names = sellers.joinToString { it.name }.ifEmpty { bankTransaction.name }
        val title = names.ifEmpty { bankTransaction.description }.ifEmpty { stringResource(R.string.no_name) }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
