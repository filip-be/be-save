package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.isNewName
import io.github.filipbe.besave.merchants.merchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.similarMerchants
import io.github.filipbe.besave.overview.Choices
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.TransactionRow
import io.github.filipbe.besave.transactions.income.IncomeDraft
import io.github.filipbe.besave.transactions.income.IncomeForm
import io.github.filipbe.besave.transactions.income.newIncome
import io.github.filipbe.besave.transactions.income.toDraft
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.ExpenseForm
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.otherSideOf
import io.github.filipbe.besave.transactions.refunds.RefundDraft
import io.github.filipbe.besave.transactions.refunds.RefundForm
import io.github.filipbe.besave.transactions.refunds.newRefund
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.refunds.toDraft
import java.time.Instant
import java.time.LocalDate

/**
 * Decides what a Bank Transaction is, or changes or corrects an earlier decision. [before] is the version that the User
 * started from. The form is the one for [decision], and begins with what is already known.
 */
@Composable
fun ReviewScreen(
    ledger: Ledger,
    before: Dated,
    decision: Decision,
    today: () -> LocalDate,
    onSwitch: (Decision) -> Unit,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onDecide: (decide: (user: String, now: Instant) -> Transaction) -> Unit,
    onDismiss: (BankTransaction) -> Unit,
    onClose: () -> Unit,
) = Column {
    val bankTransaction = ledger.bankTransactions.getValue(before.id)
    val amount = when (before) {
        is Transaction -> before.amountPLN
        else -> bankTransaction.amountPLN
    }?.toPlainString().orEmpty()
    val date = if (before is Transaction) before.date else bankTransaction.date
    // The longer name of a Payment Service says more than the service itself.
    val merchant = ledger.merchantNamed(bankTransaction.name)?.takeUnless { it.savedBy == BESAVE }
    val name = when {
        // A Refund has no name of its own, and its Expense may be gone by now.
        before is Transaction && before !is Refund -> ledger.otherSideOf(before)
        decision == Decision.Expense && merchant != null -> merchant.name
        else -> bankTransaction.name
    }

    fun save(isChanged: Boolean = true, decide: (user: String, now: Instant) -> Transaction) =
        if (isChanged) onDecide(decide) else onClose()

    BankDetails(ledger, bankTransaction, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
    if (before is BankTransaction) DismissButton { onDismiss(before) }
    if (before is Expense && ledger.refundsOf(before).isNotEmpty()) {
        Text(stringResource(R.string.stays_an_expense), Modifier.padding(horizontal = 16.dp))
    } else {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Choices(decisionsAbout(bankTransaction).map { it to labelOf(it) }, { it == decision }, onSwitch)
        }
    }

    val others = if (before is BankTransaction) ledger.alsoDecided(before, decision) else 0
    if (others > 0) {
        Text(pluralStringResource(R.plurals.also_decides, others, others, bankTransaction.name), Modifier.padding(horizontal = 16.dp))
    }

    when (decision) {
        Decision.Expense -> {
            val edited = before as? Expense
            // Null until the User answers, and empty if it is none of them.
            var answer by rememberSaveable { mutableStateOf<String?>(null) }
            val same = answer?.let(ledger::merchant)
            if (before is BankTransaction && ledger.isNewName(before.name)) {
                SimilarMerchants(ledger, before.name, answer) { answer = it }
            }
            key(same?.id) {
                val start = edited?.let(ledger::toDraft)
                    ?: ExpenseDraft(amount, date, same?.categoryId?.takeIf { ledger.categories[it]?.retired == false }, same?.name ?: name)
                ExpenseForm(ledger, edited, today, start, onSaveCategory) { draft ->
                    save(draft != start || edited == null) { user, now -> newExpense(draft, user, now).copy(merchantId = same?.id) }
                }
            }
        }

        Decision.Income -> {
            val edited = before as? Income
            val start = edited?.toDraft() ?: IncomeDraft(amount, date, payer = name)
            IncomeForm(ledger, edited, today, start, onSaveCategory) { draft ->
                save(draft != edited?.toDraft()) { user, now -> newIncome(draft, user, now) }
            }
        }

        Decision.Refund -> {
            var expenseId by rememberSaveable { mutableStateOf((before as? Refund)?.expenseId) }
            val expense = ledger.expenses[expenseId]
            ExpenseField(ledger, expense, name, date) { expenseId = it.id }
            if (expense != null) {
                val edited = (before as? Refund)?.takeIf { it.expenseId == expense.id }
                RefundForm(ledger, expense, edited, today, edited?.toDraft() ?: RefundDraft(amount, date)) { draft ->
                    save(draft != edited?.toDraft()) { user, now -> newRefund(draft, expense, user, now) }
                }
            }
        }

        Decision.OwnTransfer -> {
            val start = OwnTransferDraft(amount, date, name)
            OwnTransferForm(start, today) { draft ->
                save(draft != start || before !is OwnTransfer) { user, now ->
                    newOwnTransfer(draft, bankTransaction.direction, user, now)
                }
            }
        }
    }
}

@Composable
private fun labelOf(decision: Decision) = stringResource(
    when (decision) {
        Decision.Expense -> R.string.expense
        Decision.Income -> R.string.income
        Decision.Refund -> R.string.refund
        Decision.OwnTransfer -> R.string.own_transfer
    }
)

/** Asks whether the new [name] is another one of a Merchant that the Users know. The [answer] is the id of that one. */
@Composable
private fun SimilarMerchants(ledger: Ledger, name: String, answer: String?, onAnswer: (String) -> Unit) {
    val similar = remember(ledger, name) { ledger.similarMerchants(name) }
    if (similar.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.is_it_the_same, name))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (merchant in similar) {
                FilterChip(answer == merchant.id, { onAnswer(merchant.id) }, label = { Text(merchant.name) })
            }
            FilterChip(answer == "", { onAnswer("") }, label = { Text(stringResource(R.string.someone_else)) })
        }
    }
}

/** The Expense that the money came back from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseField(ledger: Ledger, picked: Expense?, name: String, date: LocalDate, onPick: (Expense) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }

    if (picked == null) {
        OutlinedButton({ picking = true }, Modifier.padding(16.dp)) { Text(stringResource(R.string.pick_expense)) }
    } else {
        TransactionRow(ledger, picked) { picking = true }
    }
    if (picking) {
        val expenses = remember(ledger, name, date) { ledger.refundableExpenses(name, date) }
        ModalBottomSheet(
            onDismissRequest = { picking = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            LazyColumn {
                if (expenses.isEmpty()) item { Text(stringResource(R.string.no_earlier_expense), Modifier.padding(16.dp)) }
                items(expenses, key = { it.id }) { expense ->
                    TransactionRow(ledger, expense) {
                        onPick(expense)
                        picking = false
                    }
                }
            }
        }
    }
}

@Composable
private fun DismissButton(onDismiss: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }

    TextButton({ asking = true }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.already_there)) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.dismiss_title)) },
            text = { Text(stringResource(R.string.dismiss_warning)) },
            confirmButton = {
                TextButton({
                    asking = false
                    onDismiss()
                }) { Text(stringResource(R.string.dismiss)) }
            },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
