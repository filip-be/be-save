package io.github.filipbe.besave.banks.reviewing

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.DateField
import io.github.filipbe.besave.transactions.DateProblem
import java.time.LocalDate

/** An Own Transfer comes only from a bank, so the form always begins with what is known. */
@Composable
fun OwnTransferForm(start: OwnTransferDraft, today: () -> LocalDate, onSave: (OwnTransferDraft) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(start) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (tried) problemsWith(draft, today()) else emptyList()

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AmountField(draft.amount, problems.firstNotNullOfOrNull { it as? AmountProblem }) { draft = draft.copy(amount = it) }
        DateField(draft.date, problems.firstNotNullOfOrNull { it as? DateProblem }) { draft = draft.copy(date = it) }
        OutlinedTextField(
            value = draft.otherSide,
            onValueChange = { draft = draft.copy(otherSide = it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.other_side)) },
            singleLine = true,
        )
        Button(
            onClick = {
                tried = true
                if (problemsWith(draft, today()).isEmpty()) onSave(draft)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }
    }
}
