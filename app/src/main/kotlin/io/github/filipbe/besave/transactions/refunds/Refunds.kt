package io.github.filipbe.besave.transactions.refunds

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.partOf
import io.github.filipbe.besave.transactions.toLedgerAmount
import io.github.filipbe.besave.transactions.total
import java.io.Serializable
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a User filled in for a Refund. Serializable, so that Android can restore a half-filled form. */
data class RefundDraft(
    val amount: String = "",
    val date: LocalDate,
    /** Null if it is for the whole Expense. */
    val partId: String? = null,
) : Serializable

fun Ledger.toDraft(refund: Refund) = RefundDraft(refund.amountPLN.toPlainString(), refund.date, partOf(refund)?.id)

fun Ledger.refundsOf(expense: Expense) = refunds.values.filter { it.expenseId == expense.id }

/** Those of one Part, without those of the whole Expense. */
fun Ledger.refundsOf(expense: Expense, partId: String) = refundsOf(expense).filter { it.partId == partId }

/** Everything that keeps a new Refund of [expense], or an edit of [edited], from being saved. */
fun Ledger.problemsWith(draft: RefundDraft, expense: Expense, edited: Refund?, today: LocalDate): List<Problem> =
    listOfNotNull(amountProblem(draft, expense, edited), dateProblem(draft, expense, edited, today))

/**
 * Users who are offline can together refund more than the Expense, and then a Refund can still be lowered.
 * Likewise, one that is now dated before its Expense can still be edited.
 */
private fun Ledger.amountProblem(draft: RefundDraft, expense: Expense, edited: Refund?): AmountProblem? {
    val amount = parseAmount(draft.amount)
    amountProblem(amount)?.let { return it }
    if (edited != null && partOf(edited)?.id == draft.partId && amount!! <= edited.amountPLN) return null

    val others = refundsOf(expense).filter { it.id != edited?.id }
    val leftOfExpense = expense.amountPLN - others.total()
    val leftOfPart = expense.parts.find { it.id == draft.partId }?.let { part -> part.amountPLN - others.filter { it.partId == part.id }.total() }
    val left = listOfNotNull(leftOfExpense, leftOfPart).min().max(BigDecimal("0.00"))
    return if (amount!! > left) AmountProblem.MoreThanLeft(left) else null
}

private fun dateProblem(draft: RefundDraft, expense: Expense, edited: Refund?, today: LocalDate): DateProblem? = when {
    draft.date > today -> DateProblem.InFuture
    draft.date < expense.date && draft.date != edited?.date -> DateProblem.BeforeExpense(expense.date)
    else -> null
}

/** The first version of what the User filled in. */
fun newRefund(draft: RefundDraft, expense: Expense, user: String, now: Instant): Refund {
    val addedAt = now.truncatedTo(ChronoUnit.MILLIS)
    return Refund(
        id = newId(),
        version = newId(),
        replaces = null,
        addedAt = addedAt,
        expenseId = expense.id,
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        savedBy = user,
        savedAt = addedAt,
        deleted = false,
        partId = draft.partId,
    )
}

// Each function returns the new version, to be added to the Ledger. Drafts must have no problems.

fun addRefund(draft: RefundDraft, expense: Expense, user: String, now: Instant) =
    Ledger(refundVersions = setOf(newRefund(draft, expense, user, now)))

fun Ledger.editRefund(refund: Refund, draft: RefundDraft, user: String, now: Instant) =
    saveRefund(refund.copy(amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(), date = draft.date, partId = draft.partId), user, now)

fun Ledger.deleteRefund(refund: Refund, user: String, now: Instant) =
    saveRefund(refund.copy(deleted = true), user, now)

private fun Ledger.saveRefund(edited: Refund, user: String, now: Instant) = Ledger(
    refundVersions = setOf(
        edited.copy(
            version = newId(),
            replaces = edited.version,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(edited.id, now),
        )
    )
)
