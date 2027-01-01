package io.github.filipbe.besave.transactions.income

import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.categories.isActive
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.PayerMissing
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.toLedgerAmount
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a User filled in for an Income. Serializable, so that Android can restore a half-filled form. */
data class IncomeDraft(
    val amount: String = "",
    val date: LocalDate,
    val categoryId: String? = null,
    /** Empty if the User has picked none yet. */
    val payer: String = "",
    val note: String = "",
) : Serializable

fun Income.toDraft() = IncomeDraft(amountPLN.toPlainString(), date, categoryId, payer, note)

/** As long as the User has picked no Category, it is the one that the Payer's Incomes get. */
fun Ledger.withUsualCategory(draft: IncomeDraft): IncomeDraft =
    draft.copy(categoryId = draft.categoryId ?: usualCategoryIdOf(draft.payer))

/** The Category that an Income from the [payer] gets, or null if a User has to pick one. The latest decision counts that was not for only one. */
fun Ledger.usualCategoryIdOf(payer: String): String? =
    decisionsToRepeat.filterIsInstance<Income>().filter { isSameName(it.payer, payer) }.maxWithOrNull(latestLast)
        ?.categoryId?.takeIf(::isActive)

/**
 * The Payers whose names contain what the User [typed], the most used first.
 * Names that differ only in case count as one, which gets its most used spelling.
 */
fun Ledger.findPayers(typed: String): List<String> =
    incomes.values.map { it.payer }
        .filter { it.isNotBlank() && it.contains(typed.trim(), ignoreCase = true) }
        .groupBy { it.lowercase() }.values
        .sortedByDescending { it.size }
        .map { spellings -> spellings.groupingBy { it }.eachCount().maxBy { it.value }.key }

/** Whether nobody called [name] has paid yet. */
fun Ledger.isNewPayer(name: String) = name.isNotBlank() && incomes.values.none { isSameName(it.payer, name) }

/** Everything that keeps an Income from being saved. */
fun problemsWith(draft: IncomeDraft, today: LocalDate): List<Problem> = listOfNotNull(
    amountProblem(parseAmount(draft.amount)),
    DateProblem.InFuture.takeIf { draft.date > today },
    PayerMissing.takeIf { draft.payer.isBlank() },
    CategoryMissing.takeIf { draft.categoryId == null },
)

/** The first version of what the User filled in. */
fun newIncome(draft: IncomeDraft, user: String, now: Instant): Income {
    val addedAt = now.truncatedTo(ChronoUnit.MILLIS)
    return Income(
        id = newId(),
        version = newId(),
        replaces = null,
        addedAt = addedAt,
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        categoryId = draft.categoryId!!,
        payer = draft.payer.trim(),
        note = draft.note.trim(),
        savedBy = user,
        savedAt = addedAt,
        deleted = false,
    )
}

/** Returns the new version, to be added to the Ledger. */
fun Ledger.deleteIncome(income: Income, user: String, now: Instant) = Ledger(
    incomeVersions = setOf(
        income.copy(
            version = newId(),
            replaces = income.version,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(income.id, now),
            deleted = true,
        )
    )
)
