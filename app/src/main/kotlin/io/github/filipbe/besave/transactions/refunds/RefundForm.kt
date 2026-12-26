package io.github.filipbe.besave.transactions.refunds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import java.time.LocalDate

/** Adds a Refund to [expense], or edits the [edited] one, beginning with [start]. Problems show up after the first try to save. */
@Composable
fun RefundForm(
    ledger: Ledger,
    expense: Expense,
    edited: Refund?,
    today: () -> LocalDate,
    start: RefundDraft = edited?.toDraft() ?: RefundDraft(date = today()),
    onSave: (RefundDraft) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(start) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) ledger.problemsWith(draft, expense, edited, today()) else emptyList()

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AmountField(draft.amount, problems.firstNotNullOfOrNull { it as? AmountProblem }) {
            draft = draft.copy(amount = it)
        }
        DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { draft = draft.copy(date = it) }
        Button(
            onClick = {
                tried = true
                if (ledger.problemsWith(draft, expense, edited, today()).isEmpty()) onSave(draft)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }
    }
}
