package io.github.filipbe.besave.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.CategoryDialog
import io.github.filipbe.besave.categories.CategoryGroup
import io.github.filipbe.besave.categories.addCategory
import io.github.filipbe.besave.categories.pickableCategories
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AmountField(
    amount: String,
    problem: AmountProblem?,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.amount),
    onChange: (String) -> Unit,
) =
    OutlinedTextField(
        value = amount,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = problem != null,
        supportingText = problem?.let { { ProblemText(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(date: LocalDate, problem: DateProblem?, onChange: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        OutlinedButton({ picking = true }) { Text("${stringResource(R.string.date)}: ${date.format()}") }
        problem?.let { ProblemText(it) }
    }
    if (picking) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = date.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    picker.selectedDateMillis?.let { onChange(utcDate(it)) }
                    picking = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(picker) }
    }
}

/**
 * Takes one line, because the full list is long and is only needed to pick another Category.
 * The one of the edited Transaction, [editedId], can be kept even if it is retired.
 * If the right one is missing, the User adds it on the spot, which [onSaveCategory] saves. The [likely] ones come first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryField(
    ledger: Ledger,
    forIncome: Boolean,
    editedId: String?,
    pickedId: String?,
    problem: CategoryMissing?,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    likely: List<Category> = emptyList(),
    onPick: (String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf<CategoryGroup?>(null) }

    Column {
        if (likely.isNotEmpty()) Text(stringResource(R.string.likely_categories), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (category in likely) FilterChip(category.id == pickedId, { onPick(category.id) }, label = { Text(category.name) })
        }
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
                CategoryChoices(ledger, forIncome, editedId, pickedId, onAddTo = { addingTo = it }) {
                    onPick(it)
                    picking = false
                }
            }
        }
    }
    addingTo?.let { initialGroup ->
        CategoryDialog(
            title = stringResource(R.string.add_category),
            ledger = ledger,
            category = null,
            initialGroup = initialGroup,
            onSave = { draft ->
                if (addingTo != null) { // Not a second fast tap.
                    addingTo = null
                    picking = false
                    val id = newId()
                    onSaveCategory { user, now -> addCategory(draft, user, now, id) }
                    onPick(id)
                }
            },
            onCancel = { addingTo = null },
        )
    }
}

@Composable
private fun CategoryChoices(
    ledger: Ledger,
    forIncome: Boolean,
    editedId: String?,
    pickedId: String?,
    onAddTo: (CategoryGroup) -> Unit,
    onPick: (String) -> Unit,
) {
    val current = ledger.categories[editedId]
    if (current != null && current.retired) {
        FilterChip(
            selected = current.id == pickedId,
            onClick = { onPick(current.id) },
            label = { Text(stringResource(R.string.retired_category, current.name)) },
        )
    }
    ledger.pickableCategories(forIncome).forEach { (group, categories) ->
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
                AssistChip(
                    onClick = { onAddTo(group) },
                    label = { Icon(painterResource(R.drawable.add), stringResource(R.string.add_category_to, group.name), Modifier.size(18.dp)) },
                )
            }
        }
    }
}

/**
 * A full list of names over the form, which is searched for what the User [typed]. If the right one is missing, they can
 * add the name [toAdd], unless that is empty.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NameList(typed: String, onType: (String) -> Unit, toAdd: String, onAdd: () -> Unit, onClose: () -> Unit, found: LazyListScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(Modifier.fillMaxSize()) { // So that the search stays in its place, however few it finds.
            OutlinedTextField(
                value = typed,
                onValueChange = onType,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text(stringResource(R.string.search_or_add)) },
                singleLine = true,
            )
            LazyColumn {
                if (toAdd.isNotEmpty()) {
                    item {
                        ListItem(
                            onClick = onAdd,
                            leadingContent = { Icon(painterResource(R.drawable.add), contentDescription = null) },
                            colors = nameListColors(),
                        ) { Text(stringResource(R.string.add_name, toAdd)) }
                    }
                }
                found()
            }
        }
    }
}

/** A name that was found, and [next], which is what happens to its next Transaction. */
@Composable
fun FoundName(name: String, next: String?, isPicked: Boolean, onPick: () -> Unit) = ListItem(
    selected = isPicked,
    onClick = onPick,
    supportingContent = next?.let { { Text(it) } },
    colors = nameListColors(),
) { Text(name) }

@Composable
private fun nameListColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

// Material's date pickers count days in UTC, whatever the phone's time zone.

fun LocalDate.toUtcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

fun utcDate(millis: Long): LocalDate = LocalDate.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC)

/** Scrolls into view when it appears, because the User may be at the other end of the form. */
@Composable
fun ProblemText(problem: Problem) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(problem) { view.bringIntoView() }
    Text(
        describe(problem),
        modifier = Modifier.bringIntoViewRequester(view),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun describe(problem: Problem): String = when (problem) {
    AmountProblem.NotANumber -> stringResource(R.string.amount_not_a_number)
    AmountProblem.NotAboveZero -> stringResource(R.string.amount_not_above_zero)
    AmountProblem.TooManyDecimals -> stringResource(R.string.amount_too_many_decimals)
    is AmountProblem.AlreadyRefunded -> stringResource(R.string.amount_already_refunded, problem.amount.formatPLN())
    is AmountProblem.MoreThanLeft -> stringResource(R.string.amount_more_than_left, problem.left.formatPLN())
    DateProblem.InFuture -> stringResource(R.string.date_in_future)
    is DateProblem.AfterRefund -> stringResource(R.string.date_after_refund, problem.date.format())
    is DateProblem.BeforeExpense -> stringResource(R.string.date_before_expense, problem.date.format())
    MerchantMissing -> stringResource(R.string.merchant_missing)
    PayerMissing -> stringResource(R.string.payer_missing)
    CategoryMissing -> stringResource(R.string.category_missing)
    is PartProblem -> describe(problem.problem)
    PartsProblem.OnlyOne -> stringResource(R.string.parts_only_one)
    is PartsProblem.NotAddingUp ->
        if (problem.left.signum() > 0) stringResource(R.string.parts_left, problem.left.formatPLN())
        else stringResource(R.string.parts_too_much, problem.left.abs().formatPLN())
    is PartsProblem.RefundedOneRemoved -> stringResource(R.string.parts_refunded_removed, problem.amount.formatPLN())
}
