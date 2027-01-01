package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.decidedLike
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.merchants.payTo
import io.github.filipbe.besave.merchants.payeeOf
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
fun Ledger.refundableExpenses(name: String, date: LocalDate): List<Expense> {
    val merchant = merchantNamed(name)
    return expenses.values.filter { it.date <= date }.newestFirst().filterIsInstance<Expense>()
        .sortedByDescending { merchant != null && merchantOf(it)?.id == merchant.id }
}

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
 * Saves [decision] about [before], which is a waiting Bank Transaction or an earlier version, or null if a User typed
 * something new in. BeSave does the same with the next ones, unless it is for [onlyThis] one, and then it also changes
 * the others like it that are in the Categories [othersFrom], see [questionAbout].
 *
 * A Review also decides the others that wait with the same name.
 */
fun Ledger.decide(
    before: Dated?,
    decision: Transaction,
    now: Instant,
    onlyThis: Boolean = false,
    othersFrom: Set<String> = emptySet(),
): Ledger {
    val user = decision.savedBy
    val (content, merchants) = withWhatItTeaches(before, decision, onlyThis, now)
    val decided = if (before == null) content else content.about(before, datedVersions.nextSavedAt(before.id, now))
    val after = this + merchants + ledgerWith(listOf(decided))
    val others = if (before is BankTransaction) after.waitingLike(before) else emptyList()
    val decidedToo = others.mapNotNull {
        // After only this one, BeSave may still know the others, if the User agreed that they go to a Merchant that it knows.
        if (decided.onlyThis) after.recognise(it) else it.decidedLike(decided, user, datedVersions.nextSavedAt(it.id, now))
    }

    val changes = merchants + ledgerWith(decidedToo + decided)
    return if (onlyThis) changes else changes + (this + changes).changeOthersLike(decided, othersFrom, user)
}

/** The [decision] with its Merchant and whether it is for only one, and what it changes about Merchants. */
private fun Ledger.withWhatItTeaches(before: Dated?, decision: Transaction, onlyThis: Boolean, now: Instant): Pair<Transaction, Ledger> {
    if (keeps(before, decision)) {
        // Correcting an amount or a day changes nothing about the next ones.
        val stays = before is Transaction && before.onlyThis || isUnusual(before, decision)
        return when (decision) {
            is Expense -> (before as Expense).let { decision.copy(merchant = it.merchant, merchantId = it.merchantId, onlyThis = stays) }
            else -> decision.asOnlyThis(stays)
        } to Ledger()
    }
    if (decision is Expense) {
        val payee = payeeOf(decision, before)
        val (expense, merchants) = payTo(payee, decision, onlyThis, decision.savedBy, now)
        return expense.copy(onlyThis = onlyThis || !payee.teachesName) to merchants
    }
    return decision.asOnlyThis(onlyThis || alwaysAsks(bankTransactions[before?.id]?.name.orEmpty())) to Ledger()
}

private fun Transaction.asOnlyThis(onlyThis: Boolean): Transaction = when (this) {
    is Expense -> copy(onlyThis = onlyThis)
    is Income -> copy(onlyThis = onlyThis)
    is OwnTransfer -> copy(onlyThis = onlyThis)
    is Refund -> this
}

/** How many others a Review of [bankTransaction] decides too. A Refund belongs to one Expense, so it decides only one. */
fun Ledger.alsoDecided(bankTransaction: BankTransaction, decision: Decision) =
    if (decision == Decision.Refund) 0 else waitingLike(bankTransaction).size

/** The others with an amount in PLN that wait with the same name, unless it always asks. */
private fun Ledger.waitingLike(reviewed: BankTransaction): List<BankTransaction> {
    if (alwaysAsks(reviewed.name)) return emptyList()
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
