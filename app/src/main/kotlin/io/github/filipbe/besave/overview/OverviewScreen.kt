package io.github.filipbe.besave.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.ADD_BUTTON_SPACE
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.TransactionRow
import io.github.filipbe.besave.transactions.formatPLN
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun OverviewScreen(
    ledger: Ledger,
    today: () -> LocalDate,
    refundsCount: RefundsCount,
    onRefundsCount: (RefundsCount) -> Unit,
    onOpen: (Transaction) -> Unit,
) {
    // Only a Period the User picked is remembered, so that the next month opens on itself.
    var picked by rememberSaveable { mutableStateOf<Period?>(null) }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today())) }
    LifecycleStartEffect(Unit) {
        currentMonth = YearMonth.from(today())
        onStopOrDispose {}
    }
    val period = picked ?: Period.Month(currentMonth)
    var openIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val overview = remember(ledger, period, refundsCount) { ledger.overview(period, refundsCount) }

    fun toggle(id: String) {
        openIds = if (id in openIds) openIds - id else openIds + id
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = ADD_BUTTON_SPACE)) {
        PeriodPicker(period, today, Modifier.padding(horizontal = 16.dp)) { picked = it }

        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.total), style = MaterialTheme.typography.labelLarge)
            Text(overview.total.formatPLN(), style = MaterialTheme.typography.displaySmall)
        }
        if (overview.months.size > 1) MonthBars(overview.months)
        if (overview.groups.isEmpty()) Text(stringResource(R.string.nothing_recorded), Modifier.padding(16.dp))

        overview.groups.forEach { (group, total, categories) ->
            TotalRow(group.name, total.formatPLN(), indent = 0) { toggle("group ${group.id}") }
            if ("group ${group.id}" in openIds) {
                categories.forEach { (category, total, transactions) ->
                    TotalRow(category.name, total.formatPLN(), indent = 1) { toggle(category.id) }
                    if (category.id in openIds) {
                        Column(Modifier.padding(start = 32.dp)) {
                            transactions.forEach { TransactionRow(ledger, it, onOpen) }
                        }
                    }
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        RefundsSwitch(refundsCount, onRefundsCount)
    }
}

@Composable
private fun TotalRow(name: String, total: String, indent: Int, onClick: () -> Unit) = ListItem(
    modifier = Modifier.clickable(onClick = onClick).padding(start = (indent * 16).dp),
    trailingContent = { Text(total, style = MaterialTheme.typography.bodyLarge) },
) { Text(name) }

@Composable
private fun RefundsSwitch(refundsCount: RefundsCount, onChange: (RefundsCount) -> Unit) = Column(Modifier.padding(16.dp)) {
    Text(stringResource(R.string.refunds_count), style = MaterialTheme.typography.labelLarge)
    Choices(
        options = listOf(
            RefundsCount.WithPurchase to stringResource(R.string.refunds_with_purchase),
            RefundsCount.WhenMoneyCameBack to stringResource(R.string.refunds_when_back),
        ),
        isChosen = { it == refundsCount },
        onChoose = onChange,
    )
}

/** A row of buttons, one of which is always chosen. All are as high as the one with the longest label. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, isChosen: (T) -> Boolean, onChoose: (T) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
        options.forEachIndexed { index, (option, label) ->
            SegmentedButton(
                selected = isChosen(option),
                onClick = { onChoose(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.fillMaxHeight(),
            ) { Text(label, textAlign = TextAlign.Center) }
        }
    }
