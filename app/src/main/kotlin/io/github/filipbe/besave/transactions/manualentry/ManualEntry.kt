package io.github.filipbe.besave.transactions.manualentry

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.suggestedNames
import io.github.filipbe.besave.transactions.toLedgerAmount
import io.github.filipbe.besave.transactions.total
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a User filled in for an Expense. Serializable, so that Android can restore a half-filled form. */
data class ExpenseDraft(
    val amount: String = "",
    val date: LocalDate,
    val categoryId: String? = null,
    val merchant: String = "",
    val note: String = "",
) : Serializable

fun Expense.toDraft() = ExpenseDraft(amountPLN.toPlainString(), date, categoryId, merchant, note)

fun Ledger.suggestedMerchants(typed: String) = suggestedNames(expenses.values.map { it.merchant }, typed)

/** Everything that keeps a new Expense, or an edit of [edited], from being saved. */
fun Ledger.problemsWith(draft: ExpenseDraft, edited: Expense?, today: LocalDate): List<Problem> = listOfNotNull(
    amountProblem(draft, edited),
    dateProblem(draft, edited, today),
    CategoryMissing.takeIf { draft.categoryId == null },
)

/**
 * Users who are offline can together refund more than the Expense, and then only lowering its amount further is refused.
 * The same goes for its date.
 */
private fun Ledger.amountProblem(draft: ExpenseDraft, edited: Expense?): AmountProblem? {
    val amount = parseAmount(draft.amount)
    amountProblem(amount)?.let { return it }
    if (edited == null || amount!! >= edited.amountPLN) return null

    val refunded = refundsOf(edited).total()
    return if (amount < refunded) AmountProblem.AlreadyRefunded(refunded) else null
}

private fun Ledger.dateProblem(draft: ExpenseDraft, edited: Expense?, today: LocalDate): DateProblem? {
    if (draft.date > today) return DateProblem.InFuture
    if (edited == null || draft.date <= edited.date) return null

    val firstRefund = refundsOf(edited).minOfOrNull { it.date } ?: return null
    return if (draft.date > firstRefund) DateProblem.AfterRefund(firstRefund) else null
}

/** The first version of what the User filled in. */
fun newExpense(draft: ExpenseDraft, user: String, now: Instant): Expense {
    val addedAt = now.truncatedTo(ChronoUnit.MILLIS)
    return Expense(
        id = newId(),
        version = newId(),
        replaces = null,
        addedAt = addedAt,
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        categoryId = draft.categoryId!!,
        merchant = draft.merchant.trim(),
        note = draft.note.trim(),
        savedBy = user,
        savedAt = addedAt,
        deleted = false,
    )
}

// Each function returns the new version, to be added to the Ledger. Drafts must have no problems.

fun addExpense(draft: ExpenseDraft, user: String, now: Instant) = Ledger(expenseVersions = setOf(newExpense(draft, user, now)))

fun Ledger.editExpense(expense: Expense, draft: ExpenseDraft, user: String, now: Instant) = saveExpense(
    expense.copy(
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        categoryId = draft.categoryId!!,
        merchant = draft.merchant.trim(),
        note = draft.note.trim(),
    ),
    user,
    now,
)

/** Leaves the Refunds alone, so that they return if another User's later edit brings the Expense back. */
fun Ledger.deleteExpense(expense: Expense, user: String, now: Instant) =
    saveExpense(expense.copy(deleted = true), user, now)

private fun Ledger.saveExpense(edited: Expense, user: String, now: Instant) = Ledger(
    expenseVersions = setOf(
        edited.copy(
            version = newId(),
            replaces = edited.version,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(edited.id, now),
        )
    )
)
