package io.github.filipbe.besave.transactions.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatPLN
import io.github.filipbe.besave.transactions.splitting.describe

@Composable
fun HistoryList(ledger: Ledger, transaction: Transaction) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    ledger.historyOf(transaction).forEach { (saved, before) ->
        Column {
            Text(ledger.describe(saved, isFirst = before == null))
            if (before == null) {
                Detail(amountIn(saved))
            } else if (!isOver(saved)) {
                Changes(ledger, saved, before)
            }
        }
    }
}

@Composable
private fun Ledger.describe(saved: Dated, isFirst: Boolean): String = when {
    saved is BankTransaction && !saved.dismissed ->
        if (isFirst) {
            // The Bank Account may not have arrived yet.
            stringResource(R.string.history_imported, bankAccounts[saved.bankAccountId]?.bank ?: "–", saved.bookedOn.format())
        } else {
            stringResource(R.string.history_named)
        }

    saved.savedBy == BESAVE -> stringResource(R.string.history_recognised)
    else -> {
        val what = when {
            isFirst -> R.string.history_added
            saved is BankTransaction -> R.string.history_dismissed
            isOver(saved) -> R.string.history_deleted
            else -> R.string.history_changed
        }
        stringResource(what, saved.savedBy, saved.savedAt.format())
    }
}

/** Deleted or dismissed, so that its details no longer matter. */
private fun isOver(version: Dated) = when (version) {
    is Transaction -> version.deleted
    is BankTransaction -> version.dismissed
    else -> false
}

@Composable
private fun Changes(ledger: Ledger, saved: Dated, before: Dated) {
    Change(R.string.change_kind, kindOf(before), kindOf(saved))
    Change(R.string.change_amount, amountIn(before), amountIn(saved))
    Change(R.string.change_date, dateIn(before), dateIn(saved))
    Change(R.string.change_category, ledger.categoryIn(before), ledger.categoryIn(saved))
    val name = when (saved) {
        is Expense -> R.string.change_merchant
        is Income -> R.string.change_payer
        else -> R.string.change_other_side
    }
    // A Refund has no name of its own.
    if (saved !is Refund && before !is Refund) Change(name, nameIn(before), nameIn(saved))
    Change(R.string.change_note, noteIn(before), noteIn(saved))
    Change(R.string.change_parts, ledger.partsIn(before), ledger.partsIn(saved))
}

@Composable
private fun kindOf(version: Dated) = stringResource(
    when (version) {
        is Expense -> R.string.expense
        is Refund -> R.string.refund
        is Income -> R.string.income
        is OwnTransfer -> R.string.own_transfer
        else -> R.string.undecided
    }
)

private fun amountIn(version: Dated) = when (version) {
    is Transaction -> version.amountPLN
    is BankTransaction -> version.amountPLN
    else -> null
}?.formatPLN().orEmpty()

private fun dateIn(version: Dated) = when (version) {
    is Transaction -> version.date
    is BankTransaction -> version.date
    else -> null
}?.format().orEmpty()

private fun nameIn(version: Dated) = when (version) {
    is Expense -> version.merchant
    is Income -> version.payer
    is OwnTransfer -> version.otherSide
    is BankTransaction -> version.name
    else -> ""
}

private fun noteIn(version: Dated) = when (version) {
    is Expense -> version.note
    is Income -> version.note
    else -> ""
}

/** Empty if there is none, or if it has not arrived yet. */
private fun Ledger.categoryIn(version: Dated): String {
    val id = when (version) {
        is Expense -> version.categoryId
        is Income -> version.categoryId
        else -> null
    }
    return categories[id]?.name.orEmpty()
}

/** The Parts of an Expense, or the one that a Refund belonged to. */
private fun Ledger.partsIn(version: Dated): String = when (version) {
    is Expense -> version.parts
    is Refund -> {
        // A later version of the Expense may no longer have it.
        val expense = expenseVersions.filter { it.id == version.expenseId }.sortedWith(latestLast).findLast { version.partId in it.parts.map(Part::id) }
        listOfNotNull(expense?.parts?.find { it.id == version.partId })
    }
    else -> emptyList()
}.joinToString { describe(it, it.merchant) }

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
