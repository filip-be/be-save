package io.github.filipbe.besave.transactions.manualentry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryField
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.NameField
import java.time.Instant
import java.time.LocalDate

/** Adds an Expense, or edits the [edited] one, beginning with [start]. Problems show up after the first try to save. */
@Composable
fun ExpenseForm(
    ledger: Ledger,
    edited: Expense?,
    today: () -> LocalDate,
    start: ExpenseDraft = edited?.let(ledger::toDraft) ?: ExpenseDraft(date = today()),
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onSave: (ExpenseDraft) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(start) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) ledger.problemsWith(draft, edited, today()) else emptyList()

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val amountFocus = remember { FocusRequester() }
            if (start.amount.isEmpty()) LaunchedEffect(Unit) { amountFocus.requestFocus() }
            AmountField(
                amount = draft.amount,
                problem = problems.firstNotNullOfOrNull { it as? AmountProblem },
                modifier = Modifier.focusRequester(amountFocus),
            ) { draft = draft.copy(amount = it) }

            CategoryField(
                ledger = ledger,
                forIncome = false,
                editedId = edited?.categoryId,
                pickedId = draft.categoryId,
                problem = CategoryMissing.takeIf { it in problems },
                onSaveCategory = onSaveCategory,
            ) { draft = draft.copy(categoryId = it) }

            DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { draft = draft.copy(date = it) }

            val suggestions = remember(ledger, draft.merchant) { ledger.suggestedMerchants(draft.merchant) }
            NameField(stringResource(R.string.merchant), draft.merchant, suggestions) { draft = draft.copy(merchant = it) }

            OutlinedTextField(
                value = draft.note,
                onValueChange = { draft = draft.copy(note = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.note)) },
            )
        }

        // Always in sight, so that an amount and a Category are enough without scrolling.
        Button(
            onClick = {
                tried = true
                if (ledger.problemsWith(draft, edited, today()).isEmpty()) onSave(draft)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(stringResource(R.string.save)) }
    }
}
