package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.decidedLike
import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.banks.isPaymentService
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.DateProblem
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.newestFirst
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.toLedgerAmount
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a User can say that a Bank Transaction is. */
enum class Decision(val direction: Direction?) {
    Expense(Direction.Out),
    Income(Direction.In),
    Refund(Direction.In),
    OwnTransfer(direction = null),
}

/** The most likely one comes first. */
fun decisionsAbout(bankTransaction: BankTransaction) =
    Decision.entries.filter { it.direction == null || it.direction == bankTransaction.direction }

fun decisionIn(transaction: Transaction) = when (transaction) {
    is Expense -> Decision.Expense
    is Income -> Decision.Income
    is Refund -> Decision.Refund
    is OwnTransfer -> Decision.OwnTransfer
}

/** The Expenses that money back from [name] on [date] can belong to, those at the same Merchant first. */
fun Ledger.refundableExpenses(name: String, date: LocalDate): List<Expense> =
    expenses.values.filter { it.date <= date }.newestFirst().filterIsInstance<Expense>()
        .sortedByDescending { isSameName(nameAtTheBank(it), name) }

/** What a User filled in for an Own Transfer. Serializable, so that Android can restore a half-filled form. */
data class OwnTransferDraft(val amount: String, val date: LocalDate, val otherSide: String) : Serializable

fun problemsWith(draft: OwnTransferDraft, today: LocalDate): List<Problem> = listOfNotNull(
    amountProblem(parseAmount(draft.amount)),
    DateProblem.InFuture.takeIf { draft.date > today },
)

/** The first version of what the User filled in. */
fun newOwnTransfer(draft: OwnTransferDraft, direction: Direction, user: String, now: Instant): OwnTransfer {
    val addedAt = now.truncatedTo(ChronoUnit.MILLIS)
    return OwnTransfer(
        id = newId(),
        version = newId(),
        replaces = null,
        addedAt = addedAt,
        amountPLN = parseAmount(draft.amount)!!.toLedgerAmount(),
        date = draft.date,
        direction = direction,
        otherSide = draft.otherSide.trim(),
        savedBy = user,
        savedAt = addedAt,
        deleted = false,
    )
}

// Each function returns the new versions, to be added to the Ledger.

/**
 * Saves [decision] about [before], which is a waiting Bank Transaction or an earlier decision about one.
 * A Review also decides the others that wait with the same name.
 */
fun Ledger.decide(before: Dated, decision: Transaction, now: Instant): Ledger {
    val others = if (before is BankTransaction) waitingLike(before) else emptyList()
    return ledgerWith(
        others.mapNotNull { it.decidedLike(decision, decision.savedBy, datedVersions.nextSavedAt(it.id, now)) } +
            decision.about(before, datedVersions.nextSavedAt(before.id, now))
    )
}

/** How many others a Review of [bankTransaction] decides too. A Refund belongs to one Expense, so it decides only one. */
fun Ledger.alsoDecided(bankTransaction: BankTransaction, decision: Decision) =
    if (decision == Decision.Refund) 0 else waitingLike(bankTransaction).size

/** The others with an amount in PLN that wait with the same name, unless that is a Payment Service. */
private fun Ledger.waitingLike(reviewed: BankTransaction): List<BankTransaction> {
    if (isPaymentService(reviewed.name)) return emptyList()
    return toReview.values.filter {
        it.id != reviewed.id && it.direction == reviewed.direction && isSameName(it.name, reviewed.name) && it.amountPLN != null
    }
}

private fun Transaction.about(before: Dated, savedAt: Instant): Transaction = when (this) {
    is Expense -> copy(id = before.id, replaces = before.version, addedAt = before.addedAt, savedAt = savedAt)
    is Income -> copy(id = before.id, replaces = before.version, addedAt = before.addedAt, savedAt = savedAt)
    is Refund -> copy(id = before.id, replaces = before.version, addedAt = before.addedAt, savedAt = savedAt)
    is OwnTransfer -> copy(id = before.id, replaces = before.version, addedAt = before.addedAt, savedAt = savedAt)
}

fun Ledger.dismiss(bankTransaction: BankTransaction, user: String, now: Instant) = ledgerWith(
    listOf(
        bankTransaction.copy(
            version = newId(),
            replaces = bankTransaction.version,
            dismissed = true,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(bankTransaction.id, now),
        )
    )
)

fun Ledger.deleteOwnTransfer(ownTransfer: OwnTransfer, user: String, now: Instant) = ledgerWith(
    listOf(
        ownTransfer.copy(
            version = newId(),
            replaces = ownTransfer.version,
            deleted = true,
            savedBy = user,
            savedAt = datedVersions.nextSavedAt(ownTransfer.id, now),
        )
    )
)
