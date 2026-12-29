package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.kindOfShop
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.JointReview
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.decisionsAbout
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.jointDecision
import io.github.filipbe.besave.banks.reviewing.questionsAbout
import io.github.filipbe.besave.banks.reviewing.waitingLike
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.namesInDoubt
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.refunds.newRefund
import java.time.Instant

// How likely an answer of the model has to be for a sure Suggestion. The trial of the model on the Users' phones decides
// both: from there on, at most one answer in twenty was wrong. Until then they are 0.9, where no made-up case was wrong.
private const val SURE_KIND = 0.9
private const val SURE_CATEGORY = 0.9

/** What BeSave thinks that all that waits in one Review is. It counts for nothing until a User accepts it. */
data class Suggestion(
    val waiting: Waiting,
    val decision: Decision,
    /** The most likely ones, the best first, also if it is not an Expense or an Income. */
    val categories: List<Category> = emptyList(),
    /** Null unless it is a Refund. */
    val refundOf: Refundable? = null,
    /** BeSave takes a new Merchant for a marketplace or a Payment Service, so each payment needs a decision of its own. */
    val asksAlways: Boolean = false,
    val isSure: Boolean,
) {
    val id get() = waiting.id

    /** What a form begins with. Otherwise the User has to pick one. */
    val sureCategoryId get() = categories.firstOrNull()?.id.takeIf { isSure && decision != Decision.OwnTransfer }
}

/** What a User decides at once: a [JointReview], or a single Bank Transaction. */
data class Waiting(
    /** That of the [JointReview] or of the Bank Transaction. */
    val id: String,
    /** The Merchant or Payer, or what the bank or an Order calls them. */
    val name: String,
    /** In the order of the list. */
    val bankTransactions: List<BankTransaction>,
    /** Those of the [JointReview], or null for a single one. */
    val names: List<String>?,
    /** Whether it is a [JointReview] about payments to a Merchant that BeSave does not know. */
    val isNewMerchant: Boolean,
    /** What the rules found, so that BeSave need not ask the model. */
    val refundOf: Refundable? = null,
    val isOwnTransfer: Boolean = false,
) {
    val first get() = bankTransactions.first()
}

/** What waits for a Review, in the order of the list, so that what decides the most comes first. */
fun Ledger.findWaiting(): List<Waiting> {
    val reviews = findReviews()
    val single = reviews.single.values.flatten()
    val refunds = findRefunds(single)
    return reviews.joint.map {
        val isNew = it.direction == Direction.Out && it.merchant == null
        Waiting(it.id, it.name, it.bankTransactions, it.names, isNew, isOwnTransfer = it.bankTransactions.all(::isWithOwnAccount))
    } + single.map { Waiting(it.id, nameOf(it), listOf(it), names = null, isNewMerchant = false, refunds[it.id], isWithOwnAccount(it)) }
}

/** Whether the Users' last decision about money to or from the same account was that it stayed theirs, whichever way it went. */
private fun Ledger.isWithOwnAccount(bankTransaction: BankTransaction) =
    bankTransaction.otherAccount != null && decisionsByAccount[bankTransaction.otherAccount]?.maxWithOrNull(latestLast) is OwnTransfer

/** What the model has to say about it. */
fun Ledger.questionsFor(waiting: Waiting): Questions {
    if (waiting.refundOf != null || waiting.isOwnTransfer) return Questions()
    // One of them stands for all, always the same one, so that BeSave need not ask again when the next one arrives.
    val payment = waiting.bankTransactions.minWith(compareBy({ kindOfShop(it.merchantCategoryCode) == null }, { it.date }, { it.id })).copy(name = waiting.name)
    val isUnknown = payment.name.isBlank() && kindOfShop(payment.merchantCategoryCode) == null
    return when {
        alwaysAsks(payment.name) || isUnknown && payment.description.isBlank() -> Questions()
        isUnknown && payment.direction == Direction.Out -> Questions(isSpentOrIncome(payment))
        else -> Questions(isSpentOrIncome(payment), if (waiting.isNewMerchant) isPaymentService(payment) else null, categoryOf(payment))
    }
}

/** What BeSave suggests now, by the ids of the Reviews. */
fun Ledger.findSuggestions(answers: Answers): Map<String, Suggestion> {
    val waiting = findWaiting()
    val inDoubt = namesInDoubt(waiting.filter { it.isNewMerchant }.map { it.name })
    return waiting.mapNotNull { one ->
        val suggestion = suggestionAbout(one, answers) ?: return@mapNotNull null
        suggestion.copy(isSure = suggestion.isSure && !hasOpenQuestion(suggestion, isInDoubt = one.name in inDoubt))
    }.associateBy { it.id }
}

private fun Ledger.suggestionAbout(waiting: Waiting, answers: Answers): Suggestion? {
    if (waiting.refundOf != null) return Suggestion(waiting, Decision.Refund, refundOf = waiting.refundOf, isSure = waiting.refundOf.isSure)
    if (waiting.isOwnTransfer) return Suggestion(waiting, Decision.OwnTransfer, isSure = true)

    val questions = questionsFor(waiting)
    if (!questions.areIn(answers)) return null
    val kind = questions.isSpentOrIncome?.let { answers.yes.getValue(it.id) } ?: return null
    val likely = questions.category?.let { answers.categories.getValue(it.id) }.orEmpty()
    val categories = likely.map { this.categories.getValue(it.id) }
    if (kind < 0.5) return Suggestion(waiting, Decision.OwnTransfer, categories, isSure = 1 - kind >= SURE_KIND)
    if (likely.isEmpty()) return null
    val asksAlways = questions.isPaymentService?.let { answers.yes.getValue(it.id) > 0.5 } == true
    val isSure = kind >= SURE_KIND && likely.first().probability >= SURE_CATEGORY
    return Suggestion(waiting, decisionsAbout(waiting.first).first(), categories, asksAlways = asksAlways, isSure = isSure)
}

/** Whether the Review asks something that only a User can answer. */
private fun Ledger.hasOpenQuestion(suggestion: Suggestion, isInDoubt: Boolean): Boolean {
    val waiting = suggestion.waiting
    val isSingle = waiting.names == null
    val isByModel = waiting.refundOf == null && !waiting.isOwnTransfer
    return when {
        waiting.first.amountPLN == null || suggestion.asksAlways -> true
        isInDoubt && suggestion.decision == Decision.Expense -> true
        // Money from a Merchant can be a Refund of something that is not in the Ledger.
        isSingle && isByModel && waiting.name.isNotBlank() && waiting.first.direction == Direction.In -> true
        // The Review says how many others with the same name it decides too.
        isSingle && waitingLike(waiting.first, suggestion.decision).isNotEmpty() -> true
        else -> questionsAbout(waiting.first, suggestion.toTransaction("", Instant.EPOCH), Instant.EPOCH, name = waiting.names?.first()).isNotEmpty()
    }
}

/** What a User would fill in. */
private fun Suggestion.toTransaction(user: String, now: Instant): Transaction =
    if (refundOf != null) newRefund(refundOf.draftFor(waiting.first), refundOf.expense, user, now)
    else jointDecision(waiting.first, decision, categories.firstOrNull()?.id, waiting.name, merchantId = null, user, now)

/**
 * Saves the sure ones of the [seen] Suggestions, as their Reviews would. One that is another one by now, for example
 * because a User decided about it on another phone, is not what the User has seen, and is left out.
 */
fun Ledger.accept(seen: Collection<Suggestion>, answers: Answers, user: String, now: Instant): Ledger {
    val current = findSuggestions(answers)
    // They have nothing to do with each other, so each is decided on its own.
    return seen.filter { it.isSure && current[it.id] == it }.fold(Ledger()) { changes, suggestion ->
        val waiting = suggestion.waiting
        changes + decide(waiting.first, suggestion.toTransaction(user, now), now, alike = waiting.bankTransactions.drop(1), names = waiting.names.orEmpty())
    }
}
