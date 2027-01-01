package io.github.filipbe.besave.transactions.splitting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.MerchantField
import io.github.filipbe.besave.transactions.AmountField
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryField
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.PartProblem
import io.github.filipbe.besave.transactions.PartsProblem
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.describe
import io.github.filipbe.besave.transactions.formatPLN
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.refunds.refundsOf
import java.math.BigDecimal
import java.time.Instant

/**
 * The Parts that the User has [picked], how much is left to divide, and a way back to one Category. The [draft] also has
 * the Categories that follow from the Merchants.
 */
@Composable
fun PartsFields(
    ledger: Ledger,
    picked: ExpenseDraft,
    draft: ExpenseDraft,
    edited: Expense?,
    problems: List<Problem>,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onChange: (ExpenseDraft) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val left = picked.left?.takeIf { it.signum() != 0 }
    fun isRefunded(part: PartDraft) = edited != null && ledger.refundsOf(edited, part.id).isNotEmpty()

    picked.parts.forEachIndexed { index, part ->
        key(part.id) {
            PartFields(
                ledger = ledger,
                part = part,
                categoryId = draft.parts[index].categoryId,
                number = index + 1,
                rest = left.takeIf { part.amount.isBlank() && picked.parts.any { it.amount.isNotBlank() } },
                editedCategoryId = edited?.parts?.find { it.id == part.id }?.categoryId,
                problems = problems.filterIsInstance<PartProblem>().filter { it.partId == part.id }.map { it.problem },
                onSaveCategory = onSaveCategory,
                onRemove = { onChange(picked.copy(parts = picked.parts - part)) }.takeUnless { isRefunded(part) },
            ) { onChange(picked.withPart(it)) }
        }
    }
    if (left != null && problems.none { it is PartsProblem }) Text(describe(PartsProblem.NotAddingUp(left)))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ onChange(picked.copy(parts = picked.parts + PartDraft())) }) { Text(stringResource(R.string.add_part)) }
        if (picked.parts.none(::isRefunded)) {
            TextButton({ onChange(picked.copy(parts = emptyList())) }) { Text(stringResource(R.string.join_parts)) }
        }
    }
}

/** One Part. It can take the [rest], and [onRemove] is null if it has to stay. */
@Composable
private fun PartFields(
    ledger: Ledger,
    part: PartDraft,
    categoryId: String?,
    number: Int,
    rest: BigDecimal?,
    editedCategoryId: String?,
    problems: List<Problem>,
    onSaveCategory: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit,
    onRemove: (() -> Unit)?,
    onChange: (PartDraft) -> Unit,
) = OutlinedCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AmountField(part.amount, problems.firstNotNullOfOrNull { it as? AmountProblem }, label = stringResource(R.string.part_amount, number)) {
            onChange(part.copy(amount = it))
        }
        if (rest != null && rest.signum() > 0) {
            TextButton({ onChange(part.copy(amount = rest.toPlainString())) }) { Text(stringResource(R.string.part_takes_rest, rest.formatPLN())) }
        }
        MerchantField(ledger, part.merchant, part.merchantId, problem = null, ifNone = stringResource(R.string.same_as_whole)) { name, id ->
            onChange(part.copy(merchant = name, merchantId = id))
        }
        CategoryField(
            ledger = ledger,
            forIncome = false,
            editedId = editedCategoryId,
            pickedId = categoryId,
            problem = CategoryMissing.takeIf { it in problems },
            onSaveCategory = onSaveCategory,
        ) { onChange(part.copy(categoryId = it)) }
        OutlinedTextField(
            value = part.note,
            onValueChange = { onChange(part.copy(note = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.part_note)) },
        )
        if (onRemove == null) {
            Text(stringResource(R.string.part_refunded), style = MaterialTheme.typography.bodySmall)
        } else {
            TextButton(onRemove) { Text(stringResource(R.string.remove_part, number)) }
        }
    }
}

/** What a [part] is, in one line, with its own [merchant] or none. */
fun Ledger.describe(part: Part, merchant: String): String =
    (listOf(categoryName(part), merchant, part.note).filter { it.isNotEmpty() } + part.amountPLN.formatPLN()).joinToString(" · ")

/** One [part] of an [expense] in a list of them. */
@Composable
fun PartRow(ledger: Ledger, expense: Expense, part: Part) {
    val details = listOf(ledger.ownMerchantName(expense, part), part.note).filter { it.isNotEmpty() }
    ListItem(
        supportingContent = if (details.isEmpty()) null else ({ Text(details.joinToString(" · ")) }),
        trailingContent = { Text(part.amountPLN.formatPLN(), style = MaterialTheme.typography.bodyLarge) },
    ) { Text(ledger.categoryName(part)) }
}

/** Empty if it has not arrived yet, which only the History can show. */
private fun Ledger.categoryName(part: Part) = categories[part.categoryId]?.name.orEmpty()
