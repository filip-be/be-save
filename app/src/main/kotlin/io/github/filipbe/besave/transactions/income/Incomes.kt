package io.github.filipbe.besave.transactions.income

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.suggestedNames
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
    val payer: String = "",
    val note: String = "",
) : Serializable

fun Income.toDraft() = IncomeDraft(amountPLN.toPlainString(), date, categoryId, payer, note)

fun Ledger.suggestedPayers(typed: String) = suggestedNames(incomes.values.map { it.payer }, typed)

/** Everything that keeps an Income from being saved. */
fun problemsWith(draft: IncomeDraft, today: LocalDate): List<Problem> = listOfNotNull(
    amountProblem(parseAmount(draft.amount)),
    DateProblem.InFuture.takeIf { draft.date > today },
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

// Each function returns the new version, to be added to the Ledger. Drafts must have no problems.

fun addIncome(draft: IncomeDraft, user: String, now: Instant) = Ledger(incomeVersions = setOf(newIncome(draft, user, now)))

fun Ledger.editIncome(income: Income, draft: IncomeDraft, user: String, now: Instant) = saveIncome(
    income.copy(
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        categoryId = draft.categoryId!!,
        payer = draft.payer.trim(),
        note = draft.note.trim(),
    ),
    user,
    now,
)

fun Ledger.deleteIncome(income: Income, user: String, now: Instant) =
    saveIncome(income.copy(deleted = true), user, now)

private fun Ledger.saveIncome(edited: Income, user: String, now: Instant) = Ledger(
    incomeVersions = setOf(
        edited.copy(
            version = newId(),
            replaces = edited.version,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(edited.id, now),
        )
    )
)
