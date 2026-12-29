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
import androidx.compose.material3.TextButton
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
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.MerchantField
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryField
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.MerchantMissing
import io.github.filipbe.besave.transactions.PartsProblem
import io.github.filipbe.besave.transactions.ProblemText
import io.github.filipbe.besave.transactions.splitting.PartsFields
import io.github.filipbe.besave.transactions.splitting.divided
import java.time.Instant
import java.time.LocalDate

/**
 * Adds an Expense, or edits the [edited] one, beginning with [start]. Problems show up after the first try to save.
 * [newName] is who got the money, if the bank gives a name that BeSave does not know. [alsoDecides] says what else it
 * decides, unless the User divides it. BeSave finds the [likely] Categories, and may be sure of one, [sureCategoryId],
 * which is picked as long as neither the User nor the Merchant says otherwise.
 */
@Composable
fun ExpenseForm(
    ledger: Ledger,
    edited: Expense?,
    today: () -> LocalDate,
    start: ExpenseDraft = edited?.let(ledger::toDraft) ?: ExpenseDraft(date = today()),
    newName: String = "",
    alsoDecides: String? = null,
    likely: List<Category> = emptyList(),
    sureCategoryId: String? = null,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onSave: (ExpenseDraft) -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(start) }
    val sureId by rememberSaveable { mutableStateOf(sureCategoryId) } // One that arrives later changes nothing here.
    val draft = ledger.withUsualCategories(picked, sureId)
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) ledger.problemsWith(draft, edited, today()) else emptyList()

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (alsoDecides != null && draft.parts.isEmpty()) Text(alsoDecides)
            val amountFocus = remember { FocusRequester() }
            if (start.amount.isEmpty()) LaunchedEffect(Unit) { amountFocus.requestFocus() }
            AmountField(
                amount = draft.amount,
                problem = problems.firstNotNullOfOrNull { it as? AmountProblem },
                modifier = Modifier.focusRequester(amountFocus),
            ) { picked = picked.copy(amount = it) }

            MerchantField(ledger, draft.merchant, draft.merchantId, MerchantMissing.takeIf { it in problems }, newName) { name, id ->
                picked = picked.copy(merchant = name, merchantId = id)
            }

            if (draft.parts.isEmpty()) {
                Column {
                    CategoryField(
                        ledger = ledger,
                        forIncome = false,
                        editedId = edited?.categoryId,
                        pickedId = draft.categoryId,
                        problem = CategoryMissing.takeIf { it in problems },
                        onSaveCategory = onSaveCategory,
                        likely = likely,
                    ) { picked = picked.copy(categoryId = it) }
                    TextButton({ picked = picked.divided() }) { Text(stringResource(R.string.divide)) }
                }
            } else {
                PartsFields(ledger, picked, draft, edited, problems, onSaveCategory) { picked = it }
            }
            problems.filterIsInstance<PartsProblem>().forEach { ProblemText(it) }

            DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { picked = picked.copy(date = it) }

            OutlinedTextField(
                value = draft.note,
                onValueChange = { picked = picked.copy(note = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.note)) },
            )
        }

        // Always in sight, so that an amount and a known Merchant are enough without scrolling.
        Button(
            onClick = {
                tried = true
                if (ledger.problemsWith(draft, edited, today()).isEmpty()) onSave(draft)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(stringResource(R.string.save)) }
    }
}
