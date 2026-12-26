package io.github.filipbe.besave.transactions.manualentry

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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.categories.pickableCategories
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.ProblemText
import java.time.LocalDate

/** Adds an Expense, or edits the [edited] one. Problems show up after the first try to save. */
@Composable
fun ExpenseForm(ledger: Ledger, edited: Expense?, today: () -> LocalDate, onSave: (ExpenseDraft) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(edited?.toDraft() ?: ExpenseDraft(date = today())) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) ledger.problemsWith(draft, edited, today()) else emptyList()

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val amountFocus = remember { FocusRequester() }
            if (edited == null) LaunchedEffect(Unit) { amountFocus.requestFocus() }
            AmountField(
                amount = draft.amount,
                problem = problems.firstNotNullOfOrNull { it as? AmountProblem },
                modifier = Modifier.focusRequester(amountFocus),
            ) { draft = draft.copy(amount = it) }

            CategoryField(
                ledger = ledger,
                edited = edited,
                pickedId = draft.categoryId,
                problem = CategoryMissing.takeIf { it in problems },
            ) { draft = draft.copy(categoryId = it) }

            DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { draft = draft.copy(date = it) }

            MerchantField(ledger, draft.merchant) { draft = draft.copy(merchant = it) }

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

/** Takes one line, because the full list is long and is only needed to pick another Category. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(
    ledger: Ledger,
    edited: Expense?,
    pickedId: String?,
    problem: CategoryMissing?,
    onPick: (String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        val label = stringResource(R.string.category)
        val picked = ledger.categories[pickedId]
        OutlinedButton({ picking = true }) { Text(if (picked == null) label else "$label: ${picked.name}") }
        problem?.let { ProblemText(it) }
    }
    if (picking) {
        ModalBottomSheet(
            onDismissRequest = { picking = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                CategoryChoices(ledger, edited, pickedId) {
                    onPick(it)
                    picking = false
                }
            }
        }
    }
}

@Composable
private fun CategoryChoices(ledger: Ledger, edited: Expense?, pickedId: String?, onPick: (String) -> Unit) {
    val current = edited?.let { ledger.categories[it.categoryId] }
    if (current != null && current.retired) {
        FilterChip(
            selected = current.id == pickedId,
            onClick = { onPick(current.id) },
            label = { Text(stringResource(R.string.retired_category, current.name)) },
        )
    }
    ledger.pickableCategories().forEach { (group, categories) ->
        Column {
            Text(group.name, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { category ->
                    FilterChip(
                        selected = category.id == pickedId,
                        onClick = { onPick(category.id) },
                        label = { Text(category.name) },
                    )
                }
            }
        }
    }
}

/** Suggests known Merchants while the User types, but takes any name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MerchantField(ledger: Ledger, merchant: String, onChange: (String) -> Unit) {
    var suggesting by remember { mutableStateOf(false) }
    val suggestions = remember(ledger, merchant) { ledger.suggestedMerchants(merchant) - merchant }
    val expanded = suggesting && suggestions.isNotEmpty()
    val focus = LocalFocusManager.current

    ExposedDropdownMenuBox(expanded, onExpandedChange = { suggesting = it }) {
        OutlinedTextField(
            value = merchant,
            onValueChange = {
                onChange(it)
                suggesting = true
            },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            label = { Text(stringResource(R.string.merchant)) },
            singleLine = true,
        )
        ExposedDropdownMenu(expanded, onDismissRequest = { suggesting = false }) {
            suggestions.forEach { suggestion ->
                DropdownMenuItem(
                    text = { Text(suggestion) },
                    onClick = {
                        onChange(suggestion)
                        suggesting = false
                        focus.clearFocus()
                    },
                )
            }
        }
    }
}
