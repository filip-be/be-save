package io.github.filipbe.besave.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.reviewing.BankDetails
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.orders.OrderDetails
import io.github.filipbe.besave.transactions.history.HistoryList
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.splitting.PartRow
import io.github.filipbe.besave.transactions.splitting.isDivided

/** One Transaction with all its details and its History. */
@Composable
fun TransactionScreen(
    ledger: Ledger,
    transaction: Transaction,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddRefund: () -> Unit,
    onOpen: (Transaction) -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    val refunds = if (transaction is Expense) ledger.refundsOf(transaction) else emptyList()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(transaction.amountPLN.formatPLN(), style = MaterialTheme.typography.displaySmall)
        Text(ledger.titleOf(transaction), style = MaterialTheme.typography.titleMedium)
        Text(transaction.date.format())
        val details = when (transaction) {
            is Expense -> listOf(ledger.otherSideOf(transaction), transaction.note)
            is Refund -> emptyList()
            is Income -> listOf(transaction.payer, transaction.note)
            is OwnTransfer -> listOf(transaction.otherSide)
        }
        details.filter { it.isNotEmpty() }.forEach { Text(it) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onEdit) { Text(stringResource(R.string.edit)) }
            if (transaction is Expense) OutlinedButton(onAddRefund) { Text(stringResource(R.string.add_refund)) }
            TextButton({ deleting = true }) { Text(stringResource(R.string.delete)) }
        }

        if (transaction is Expense && transaction.isDivided) {
            Heading(stringResource(R.string.parts))
            transaction.parts.forEach { PartRow(ledger, transaction, it) }
        }
        if (transaction is Refund) {
            Heading(stringResource(R.string.expense))
            TransactionRow(ledger, ledger.expenseOf(transaction), onOpen)
        }
        if (refunds.isNotEmpty()) {
            Heading(stringResource(R.string.refunds))
            Text(describeRefunded(transaction, refunds))
            refunds.newestFirst().forEach { TransactionRow(ledger, it, onOpen) }
        }

        ledger.orders[transaction.id]?.let {
            Heading(stringResource(R.string.from_an_email))
            OrderDetails(it)
        }

        ledger.bankTransactions[transaction.id]?.let {
            Heading(stringResource(R.string.from_the_bank))
            BankDetails(ledger, it)
        }

        Heading(stringResource(R.string.history))
        HistoryList(ledger, transaction)
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = {
                Text(
                    stringResource(
                        when (transaction) {
                            is Expense -> R.string.delete_expense_title
                            is Refund -> R.string.delete_refund_title
                            is Income -> R.string.delete_income_title
                            is OwnTransfer -> R.string.delete_own_transfer_title
                        }
                    )
                )
            },
            text = {
                val warning = stringResource(R.string.delete_warning)
                Text(
                    if (refunds.isEmpty()) {
                        warning
                    } else {
                        pluralStringResource(R.plurals.delete_with_refunds, refunds.size, refunds.size) + " " + warning
                    }
                )
            },
            confirmButton = {
                TextButton({
                    deleting = false
                    onDelete()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun describeRefunded(expense: Transaction, refunds: List<Refund>): String {
    val refunded = refunds.total()
    return when {
        refunded < expense.amountPLN ->
            stringResource(R.string.refunded_part, refunded.formatPLN(), expense.amountPLN.formatPLN())

        refunded > expense.amountPLN ->
            stringResource(R.string.refunded_too_much, refunded.formatPLN(), expense.amountPLN.formatPLN())

        else -> stringResource(R.string.refunded_all)
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
