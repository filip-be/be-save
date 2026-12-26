package io.github.filipbe.besave.transactions.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatPLN

@Composable
fun HistoryList(ledger: Ledger, transaction: Transaction) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    ledger.historyOf(transaction).forEach { (saved, before) ->
        val what = when {
            before == null -> R.string.history_added
            saved.deleted -> R.string.history_deleted
            else -> R.string.history_changed
        }
        Column {
            Text(stringResource(what, saved.savedBy, saved.savedAt.format()))
            if (before == null) {
                Detail(saved.amountPLN.formatPLN())
            } else if (!saved.deleted) {
                Changes(ledger, saved, before)
            }
        }
    }
}

@Composable
private fun Changes(ledger: Ledger, saved: Transaction, before: Transaction) {
    Change(R.string.change_amount, before.amountPLN.formatPLN(), saved.amountPLN.formatPLN())
    Change(R.string.change_date, before.date.format(), saved.date.format())
    if (saved is Expense && before is Expense) {
        Change(R.string.change_category, ledger.categoryName(before.categoryId), ledger.categoryName(saved.categoryId))
        Change(R.string.change_merchant, before.merchant, saved.merchant)
        Change(R.string.change_note, before.note, saved.note)
    }
    if (saved is Income && before is Income) {
        Change(R.string.change_category, ledger.categoryName(before.categoryId), ledger.categoryName(saved.categoryId))
        Change(R.string.change_payer, before.payer, saved.payer)
        Change(R.string.change_note, before.note, saved.note)
    }
}

@Composable
private fun Change(label: Int, before: String, after: String) {
    if (before != after) Detail(stringResource(label, before.ifEmpty { "–" }, after.ifEmpty { "–" }))
}

@Composable
private fun Detail(text: String) = Text(
    text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

/** Empty if the Category has not arrived yet. */
private fun Ledger.categoryName(id: String) = categories[id]?.name.orEmpty()
