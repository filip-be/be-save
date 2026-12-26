package io.github.filipbe.besave.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.toUtcMillis
import io.github.filipbe.besave.transactions.utcDate
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private enum class Kind { Month, Year, Custom }

@Composable
fun PeriodPicker(period: Period, today: () -> LocalDate, modifier: Modifier = Modifier, onChange: (Period) -> Unit) {
    var pickingDays by rememberSaveable { mutableStateOf(false) }
    val kind = when (period) {
        is Period.Month -> Kind.Month
        is Period.WholeYear -> Kind.Year
        is Period.Custom -> Kind.Custom
    }

    /** Goes to the month or year closest to today among those the User was looking at. */
    fun change(to: Kind) {
        val closest = today().coerceIn(period.first, period.last)
        when (to) {
            Kind.Month -> onChange(Period.Month(YearMonth.from(closest)))
            Kind.Year -> onChange(Period.WholeYear(Year.from(closest)))
            Kind.Custom -> pickingDays = true
        }
    }

    Column(modifier) {
        Choices(
            options = listOf(
                Kind.Month to stringResource(R.string.period_month),
                Kind.Year to stringResource(R.string.period_year),
                Kind.Custom to stringResource(R.string.period_custom),
            ),
            isChosen = { it == kind },
            onChoose = ::change,
        )
        when (period) {
            is Period.Month -> Stepper(
                label = period.month.format(DateTimeFormatter.ofPattern("LLLL yyyy")),
                onEarlier = { onChange(Period.Month(period.month.minusMonths(1))) },
                onLater = { onChange(Period.Month(period.month.plusMonths(1))) },
            )

            is Period.WholeYear -> Stepper(
                label = period.year.toString(),
                onEarlier = { onChange(Period.WholeYear(period.year.minusYears(1))) },
                onLater = { onChange(Period.WholeYear(period.year.plusYears(1))) },
            )

            is Period.Custom -> TextButton({ pickingDays = true }, Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.period_range, period.first.format(), period.last.format()))
            }
        }
    }
    if (pickingDays) {
        DaysDialog(period, onCancel = { pickingDays = false }) {
            pickingDays = false
            onChange(it)
        }
    }
}

@Composable
private fun Stepper(label: String, onEarlier: () -> Unit, onLater: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onEarlier) { Icon(painterResource(R.drawable.earlier), stringResource(R.string.period_earlier)) }
    Text(label, style = MaterialTheme.typography.titleMedium)
    IconButton(onLater) { Icon(painterResource(R.drawable.later), stringResource(R.string.period_later)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaysDialog(period: Period, onCancel: () -> Unit, onPick: (Period.Custom) -> Unit) {
    val picker = rememberDateRangePickerState(period.first.toUtcMillis(), period.last.toUtcMillis())
    val first = picker.selectedStartDateMillis
    val last = picker.selectedEndDateMillis
    DatePickerDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            TextButton(
                onClick = { onPick(Period.Custom(utcDate(first!!), utcDate(last!!))) },
                enabled = first != null && last != null,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = picker,
            modifier = Modifier.weight(1f),
            // Material's own title and headline get cut off and wrapped in a dialog.
            title = null,
            headline = {
                Text(
                    stringResource(R.string.period_range, formatDay(first), formatDay(last)),
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
        )
    }
}

private fun formatDay(millis: Long?) = millis?.let { utcDate(it).format() } ?: "…"
