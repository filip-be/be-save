package io.github.filipbe.besave.transactions.manualentry

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.merchants.merchant
import io.github.filipbe.besave.merchants.merchantNameOf
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.MerchantMissing
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.refunds.refundsOf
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
    /** Empty if the User has picked none yet. */
    val merchant: String = "",
    val note: String = "",
    /** Null if [merchant] is a new one. */
    val merchantId: String? = null,
) : Serializable

/** With what its Merchant is called now. */
fun Ledger.toDraft(expense: Expense) =
    ExpenseDraft(expense.amountPLN.toPlainString(), expense.date, expense.categoryId, merchantNameOf(expense), expense.note, merchantOf(expense)?.id)

/** As long as the User has picked no Category, it is the one of the Merchant. */
fun Ledger.withUsualCategory(draft: ExpenseDraft): ExpenseDraft {
    val usual = draft.merchantId?.let(::merchant)?.categoryId?.takeIf { categories[it]?.retired == false }
    return draft.copy(categoryId = draft.categoryId ?: usual)
}

/** Everything that keeps a new Expense, or an edit of [edited], from being saved. */
fun Ledger.problemsWith(draft: ExpenseDraft, edited: Expense?, today: LocalDate): List<Problem> = listOfNotNull(
    amountProblem(draft, edited),
    dateProblem(draft, edited, today),
    MerchantMissing.takeIf { draft.merchant.isBlank() },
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
        merchantId = draft.merchantId,
    )
}

/** Returns the new version, to be added to the Ledger. Leaves the Refunds alone, so that they return if another User's later edit brings the Expense back. */
fun Ledger.deleteExpense(expense: Expense, user: String, now: Instant) = Ledger(
    expenseVersions = setOf(
        expense.copy(
            version = newId(),
            replaces = expense.version,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(expense.id, now),
            deleted = true,
        )
    )
)
