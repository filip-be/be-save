package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.decidedLike
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.giveNames
import io.github.filipbe.besave.merchants.isNewName
import io.github.filipbe.besave.merchants.isPaidTo
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.merchants.payTo
import io.github.filipbe.besave.merchants.payeeOf
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.refundedExpense
import io.github.filipbe.besave.orders.sellersSharing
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
import io.github.filipbe.besave.transactions.splitting.isDivided
import io.github.filipbe.besave.transactions.splitting.payParts
import io.github.filipbe.besave.transactions.splitting.shareOf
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

/** What a User decides first about it: a Refund if an email says which Expense the money came back from. */
fun Ledger.likelyDecisionAbout(bankTransaction: BankTransaction): Decision =
    if (refundedExpense(bankTransaction) != null) Decision.Refund else decisionsAbout(bankTransaction).first()

/** The Expenses that money back from [name] on [date] can belong to, those at the same Merchant first. */
fun Ledger.refundableExpenses(name: String, date: LocalDate): List<Expense> {
    val merchant = merchantNamed(name)
    return expenses.values.filter { it.date <= date }.newestFirst().filterIsInstance<Expense>()
        .sortedByDescending { merchant != null && isPaidTo(merchant, it) }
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
 * The Bank Transactions [alike] get the same decision, and their new names belong to the same Merchant. So do the others
 * that wait with the same name, unless it is for [onlyThis] one.
 *
 * In a [JointReview], they wait under its [names], the first of which is that of [before]. A payment that several sellers
 * share is not decided there, but only who one of them is. It becomes an Expense once BeSave knows all of them.
 *
 * Dividing an Expense always decides only that one. [partsFromNowOn] are the ids of the Parts whose Merchants get their
 * Category from now on, each with the Categories whose others like it change too, see [questionsAbout].
 */
fun Ledger.decide(
    before: Dated?,
    decision: Transaction,
    now: Instant,
    onlyThis: Boolean = false,
    othersFrom: Set<String> = emptySet(),
    alike: List<BankTransaction> = emptyList(),
    partsFromNowOn: Map<String, Set<String>> = emptyMap(),
    names: List<String> = emptyList(),
): Ledger {
    if (decision is Expense && decision.isDivided) return decideDivided(before, decision, now, partsFromNowOn)

    val user = decision.savedBy
    val (decided, taught) = withWhatItTeaches(before, decision, onlyThis, now, names.firstOrNull())
    // A JointReview has all of them already. What several sellers share still has the bank's name, which is none of them.
    val following = if (before is BankTransaction && !onlyThis && names.isEmpty()) waitingLike(before, decisionIn(decision)) else emptyList()
    val decidedToo = (alike + following).distinct().mapNotNull {
        it.decidedLike(decided, user, datedVersions.nextSavedAt(it.id, now))
    }
    val merchants = taught + (this + taught).giveNames(names.ifEmpty { (listOfNotNull(before as? BankTransaction) + alike).map(::nameOf) }, decided, now)

    val changes = merchants + ledgerWith((decidedToo + decided).filter { names.isEmpty() || !isShared(it.id) })
    return if (onlyThis) changes else changes + (this + changes).changeOthersLike(decided, othersFrom, user)
}

private fun Ledger.decideDivided(before: Dated?, decision: Expense, now: Instant, partsFromNowOn: Map<String, Set<String>>): Ledger {
    val user = decision.savedBy
    val (whole, taught) = withWhatItTeaches(before, decision, onlyThis = true, now)
    val (decided, taughtByParts) = (this + taught).payParts(before, (whole as Expense).copy(onlyThis = true), partsFromNowOn.keys, user, now)
    return decided.parts.fold(taught + taughtByParts + ledgerWith(listOf(decided))) { changes, part ->
        changes + (this + changes).changeOthersLike(decided.shareOf(part), partsFromNowOn[part.id].orEmpty(), user)
    }
}

/** Whether several sellers got it, so that a decision about one of them does not settle it. */
private fun Ledger.isShared(bankTransactionId: String) = bankTransactions[bankTransactionId]?.let(::sellersSharing).orEmpty().isNotEmpty()

/**
 * The [decision] as the next version after [before], with its Merchant and whether it is for only one, and what it
 * changes about Merchants. [name] is as for [payeeOf].
 */
fun Ledger.withWhatItTeaches(before: Dated?, decision: Transaction, onlyThis: Boolean, now: Instant, name: String? = null): Pair<Transaction, Ledger> {
    val (content, taught) = contentAndWhatItTeaches(before, decision, onlyThis, now, name)
    return (if (before == null) content else content.about(before, datedVersions.nextSavedAt(before.id, now))) to taught
}

private fun Ledger.contentAndWhatItTeaches(before: Dated?, decision: Transaction, onlyThis: Boolean, now: Instant, name: String?): Pair<Transaction, Ledger> {
    if (keeps(before, decision)) {
        // Correcting an amount or a day changes nothing about the next ones.
        val stays = before is Transaction && before.onlyThis || isUnusual(before, decision)
        return when (decision) {
            is Expense -> (before as Expense).let { decision.copy(merchant = it.merchant, merchantId = it.merchantId, onlyThis = stays) }
            else -> decision.asOnlyThis(stays)
        } to Ledger()
    }
    if (decision is Expense) {
        val payee = payeeOf(decision, before, name)
        val (expense, merchants) = payTo(payee, decision, onlyThis, decision.savedBy, now)
        return expense.copy(onlyThis = onlyThis || !payee.teachesName) to merchants
    }
    return decision.asOnlyThis(onlyThis || alwaysAsks(bankTransactions[before?.id]?.let(::nameOf).orEmpty())) to Ledger()
}

private fun Transaction.asOnlyThis(onlyThis: Boolean): Transaction = when (this) {
    is Expense -> copy(onlyThis = onlyThis)
    is Income -> copy(onlyThis = onlyThis)
    is OwnTransfer -> copy(onlyThis = onlyThis)
    is Refund -> this
}

/** All new ones of the [names] go where the first one belongs now, if [decided] is an Expense there. */
private fun Ledger.giveNames(names: List<String>, decided: Transaction, now: Instant): Ledger {
    val merchant = merchantNamed(names.firstOrNull().orEmpty()) ?: return Ledger()
    if (decided !is Expense || decided.merchantId != merchant.id) return Ledger()
    return giveNames(names.filter(::isNewName), merchant, decided.savedBy, now)
}

/**
 * The others that a Review of [reviewed] decides too: those with an amount in PLN that wait with the same name, unless
 * it always asks. A Refund belongs to one Expense, so it decides only one.
 */
fun Ledger.waitingLike(reviewed: BankTransaction, decision: Decision): List<BankTransaction> {
    if (decision == Decision.Refund || alwaysAsks(nameOf(reviewed))) return emptyList()
    return toReview.values.filter {
        it.id != reviewed.id && it.direction == reviewed.direction && isSameName(nameOf(it), nameOf(reviewed)) && it.amountPLN != null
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
