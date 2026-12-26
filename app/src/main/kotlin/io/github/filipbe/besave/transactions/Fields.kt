package io.github.filipbe.besave.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.filipbe.besave.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AmountField(amount: String, problem: AmountProblem?, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(
        value = amount,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.amount)) },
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
private fun describe(problem: Problem) = when (problem) {
    AmountProblem.NotANumber -> stringResource(R.string.amount_not_a_number)
    AmountProblem.NotAboveZero -> stringResource(R.string.amount_not_above_zero)
    AmountProblem.TooManyDecimals -> stringResource(R.string.amount_too_many_decimals)
    is AmountProblem.AlreadyRefunded -> stringResource(R.string.amount_already_refunded, problem.amount.formatPLN())
    is AmountProblem.MoreThanLeft -> stringResource(R.string.amount_more_than_left, problem.left.formatPLN())
    DateProblem.InFuture -> stringResource(R.string.date_in_future)
    is DateProblem.AfterRefund -> stringResource(R.string.date_after_refund, problem.date.format())
    is DateProblem.BeforeExpense -> stringResource(R.string.date_before_expense, problem.date.format())
    CategoryMissing -> stringResource(R.string.category_missing)
}
