package io.github.filipbe.besave.transactions.refunds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.splitting.describe
import io.github.filipbe.besave.transactions.splitting.isDivided
import io.github.filipbe.besave.transactions.splitting.ownMerchantName
import io.github.filipbe.besave.transactions.splitting.suggestedPart
import java.time.LocalDate

/** Adds a Refund to [expense], or edits the [edited] one, beginning with [start]. Problems show up after the first try to save. */
@Composable
fun RefundForm(
    ledger: Ledger,
    expense: Expense,
    edited: Refund?,
    today: () -> LocalDate,
    start: RefundDraft = edited?.let(ledger::toDraft) ?: RefundDraft(date = today()),
    onSave: (RefundDraft) -> Unit,
) {
    var filledIn by rememberSaveable { mutableStateOf(start) }
    // Null until the User picks a Part, and empty for the whole Expense.
    var picked by rememberSaveable(expense.id) { mutableStateOf(edited?.let { start.partId.orEmpty() }) }
    val suggested = ledger.suggestedPart(expense, parseAmount(filledIn.amount))?.id
    val draft = filledIn.copy(partId = if (picked == null) suggested else picked.takeIf { id -> expense.parts.any { it.id == id } })
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) ledger.problemsWith(draft, expense, edited, today()) else emptyList()

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AmountField(draft.amount, problems.firstNotNullOfOrNull { it as? AmountProblem }) {
            filledIn = draft.copy(amount = it)
        }
        if (expense.isDivided) PartField(ledger, expense, draft.partId) { picked = it.orEmpty() }
        DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { filledIn = draft.copy(date = it) }
        Button(
            onClick = {
                tried = true
                if (ledger.problemsWith(draft, expense, edited, today()).isEmpty()) onSave(draft)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }
    }
}

/** The Part that the money came back for, or null for the whole [expense]. */
@Composable
private fun PartField(ledger: Ledger, expense: Expense, pickedId: String?, onPick: (String?) -> Unit) = Column {
    Text(stringResource(R.string.refund_for), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        expense.parts.forEach { part ->
            FilterChip(part.id == pickedId, { onPick(part.id) }, label = { Text(ledger.describe(part, ledger.ownMerchantName(expense, part))) })
        }
        FilterChip(pickedId == null, { onPick(null) }, label = { Text(stringResource(R.string.whole_expense)) })
    }
}
