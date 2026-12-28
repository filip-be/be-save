package io.github.filipbe.besave.banks.reviewing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.categories.isActive
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.AlwaysAskSwitch
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.merchant
import io.github.filipbe.besave.overview.Choices
import io.github.filipbe.besave.transactions.CategoryField
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.NameField
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.income.IncomeDraft
import io.github.filipbe.besave.transactions.income.newIncome
import io.github.filipbe.besave.transactions.income.suggestedPayers
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.suggestedMerchants
import java.time.Instant

/**
 * Decides all waiting Bank Transactions of a Merchant or Payer at once, and those of [similar] new names that the User
 * ticks. One that is different can be opened. [onAskAlways] gets the names of a Merchant that always asks.
 */
@Composable
fun JointReviewScreen(
    ledger: Ledger,
    review: JointReview,
    similar: List<JointReview>,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onOpen: (BankTransaction) -> Unit,
    onAskAlways: (names: List<String>, known: Merchant?) -> Unit,
    onDecide: (List<BankTransaction>, decide: (user: String, now: Instant) -> Transaction) -> Unit,
) = Column(Modifier.fillMaxSize().imePadding()) {
    val decisions = decisionsAbout(review.bankTransactions.first()) - Decision.Refund // Each belongs to its own Expense.
    var decision by rememberSaveable { mutableStateOf(decisions.first()) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(review.name) }
    // Null until the User answers, and empty if it is none of them.
    var answer by rememberSaveable { mutableStateOf<String?>(null) }
    var ticked by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var alwaysAsk by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }

    val isExpense = decision == Decision.Expense
    val same = answer?.let(ledger::merchant)
    val asks = isExpense && (same?.alwaysAsk ?: alwaysAsk)
    val bankTransactions = review.bankTransactions + similar.filter { isExpense && it.id in ticked }.flatMap { it.bankTransactions }
    val isMissing = categoryId == null && !asks && decision != Decision.OwnTransfer

    fun decide(user: String, now: Instant): Transaction {
        val first = bankTransactions.first()
        val amount = first.amountPLN!!.toPlainString()
        return when (decision) {
            Decision.Expense -> newExpense(ExpenseDraft(amount, first.date, categoryId, name), user, now).copy(merchantId = same?.id)
            Decision.Income -> newIncome(IncomeDraft(amount, first.date, categoryId, name), user, now)
            Decision.OwnTransfer -> newOwnTransfer(OwnTransferDraft(amount, first.date, first.name), review.direction, user, now)
            Decision.Refund -> error("Refunds are decided one by one")
        }
    }

    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(review.name, style = MaterialTheme.typography.titleLarge)
                Choices(decisions.map { it to labelOf(it) }, { it == decision }) { decision = it }
                if (isExpense && review.merchant == null) {
                    SimilarMerchants(ledger, review.name, answer) {
                        answer = it
                        val known = ledger.merchant(it)
                        name = known?.name ?: review.name
                        categoryId = known?.categoryId?.takeIf(ledger::isActive) ?: categoryId
                    }
                }
                if (!asks && decision != Decision.OwnTransfer) {
                    CategoryField(
                        ledger = ledger,
                        forIncome = !isExpense,
                        editedId = null,
                        pickedId = categoryId,
                        problem = CategoryMissing.takeIf { tried && isMissing },
                        onSaveCategory = onSaveCategory,
                    ) { categoryId = it }
                    val suggestions = remember(ledger, name, isExpense) { if (isExpense) ledger.suggestedMerchants(name) else ledger.suggestedPayers(name) }
                    NameField(stringResource(if (isExpense) R.string.merchant else R.string.payer), name, suggestions) { name = it }
                }
                if (isExpense && review.merchant == null) {
                    if (same == null) AlwaysAskSwitch(alwaysAsk) { alwaysAsk = it } else if (asks) Text(stringResource(R.string.always_ask_why))
                }
            }
        }
        if (isExpense && similar.isNotEmpty()) {
            item { Text(stringResource(R.string.similar_names), Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            items(similar, key = { it.id }) { other ->
                SimilarName(other, other.id in ticked) { ticked = if (it) ticked + other.id else ticked - other.id }
            }
        }
        item {
            val hint = if (review.direction == Direction.In) R.plurals.open_money else R.plurals.open_payment
            Text(pluralStringResource(hint, bankTransactions.size), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        items(bankTransactions, key = { it.id }) { BankTransactionRow(ledger, it, onOpen) }
    }

    // Always in sight, however many there are.
    Button(
        onClick = {
            tried = true
            if (asks) onAskAlways(bankTransactions.map { it.name }, same) else if (!isMissing) onDecide(bankTransactions, ::decide)
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(stringResource(R.string.save)) }
}

@Composable
private fun SimilarName(other: JointReview, isTicked: Boolean, onTick: (Boolean) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().toggleable(isTicked, role = Role.Checkbox, onValueChange = onTick).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(isTicked, onCheckedChange = null, Modifier.padding(end = 12.dp))
    Text("${other.name} (${other.bankTransactions.size})")
}
