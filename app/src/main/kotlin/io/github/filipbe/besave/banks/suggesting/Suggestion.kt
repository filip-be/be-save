package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.kindOfShop
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.JointReview
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.decisionsAbout
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.isAbout
import io.github.filipbe.besave.banks.reviewing.jointDecision
import io.github.filipbe.besave.banks.reviewing.questionsAbout
import io.github.filipbe.besave.banks.reviewing.waitingLike
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.OTHER_INCOME_CATEGORY_ID
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.namesInDoubt
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.refunds.newRefund
import java.time.Instant

// How likely an answer of the model has to be for a sure Suggestion. The trial of the model on the Users' phones decides
// both: from there on, at most one answer in twenty was wrong. Until then they are 0.9, where no made-up case was
// wrong with the starter Categories.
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
    /** Whether an email says who got the money. Then it was spent there. */
    val isFromEmail: Boolean = false,
    /** What was bought there, if an email says that. */
    val items: List<Item> = emptyList(),
    /** Whether that is only in the email of a shop, which has the same amount and may still be about something else. */
    val isFromShop: Boolean = false,
    /** What the rules found, so that BeSave need not ask the model. */
    val refundOf: Refundable? = null,
    val isOwnTransfer: Boolean = false,
) {
    val first get() = bankTransactions.first()
}

/** What waits for a Review, in the order of the list, so that what decides the most comes first. [shopItems] are the products in emails of shops, by the ids of the Bank Transactions. */
fun Ledger.findWaiting(shopItems: Map<String, List<Item>> = emptyMap()): List<Waiting> {
    val reviews = findReviews()
    val single = reviews.single.values.flatten()
    val refunds = findRefunds(single)
    return reviews.joint.map {
        val isNew = it.direction == Direction.Out && it.merchant == null
        val sellers = it.bankTransactions.flatMap(::sellersOf).filter(it::isAbout)
        Waiting(it.id, it.name, it.bankTransactions, it.names, isNew, isOwnTransfer = it.bankTransactions.all(::isWithOwnAccount)).boughtFrom(sellers, shopItems, this)
    } + single.map {
        Waiting(it.id, nameOf(it), listOf(it), names = null, isNewMerchant = false, refundOf = refunds[it.id], isOwnTransfer = isWithOwnAccount(it)).boughtFrom(sellersOf(it), shopItems, this)
    }
}

private fun Ledger.sellersOf(bankTransaction: BankTransaction) = orders[bankTransaction.id]?.sellers.orEmpty()

/** A Payment Notice may give no more than the number of an order, but one for a marketplace names the product. */
private fun Waiting.boughtFrom(sellers: List<Seller>, shopItems: Map<String, List<Item>>, ledger: Ledger): Waiting {
    val products = sellers.flatMap { it.items }.filter { it.amountPLN != null }
    val inShops = bankTransactions.flatMap { shopItems[it.id].orEmpty() }
    val items = products.ifEmpty { inShops }.ifEmpty { sellers.filter { ledger.alwaysAsks(it.name) }.flatMap { it.items } }
    return copy(isFromEmail = sellers.isNotEmpty(), items = items.distinctBy { it.name }, isFromShop = products.isEmpty() && inShops.isNotEmpty())
}

/** Whether the Users' last decision about money to or from the same account was that it stayed theirs, whichever way it went. An email knows better. */
private fun Ledger.isWithOwnAccount(bankTransaction: BankTransaction) =
    bankTransaction.otherAccount != null && bankTransaction.id !in orders && decisionsByAccount[bankTransaction.otherAccount]?.maxWithOrNull(latestLast) is OwnTransfer

/** What the model has to say about it. */
fun Ledger.questionsFor(waiting: Waiting): Questions {
    if (waiting.refundOf != null || waiting.isOwnTransfer) return Questions()
    // One of them stands for all, always the same one, so that BeSave need not ask again when the next one arrives.
    val payment = waiting.bankTransactions.minWith(compareBy({ kindOfShop(it.merchantCategoryCode) == null }, { it.date }, { it.id })).copy(name = waiting.name)
    val isUnknown = payment.name.isBlank() && kindOfShop(payment.merchantCategoryCode) == null
    val isSpent = if (waiting.isFromEmail) null else isSpentOrIncome(payment)
    val isService = if (waiting.isNewMerchant) isPaymentService(payment) else null
    return when {
        // One Category does not fit what several sellers got.
        waiting.names == null && sellersSharing(waiting.first).isNotEmpty() -> Questions()
        waiting.items.isNotEmpty() -> Questions(isSpent, isService, listOfNotNull(categoryOf(waiting.items), categoryOf(payment).takeIf { waiting.isFromShop }))
        alwaysAsks(payment.name) || isUnknown && payment.description.isBlank() -> Questions()
        isUnknown && payment.direction == Direction.Out -> Questions(isSpent)
        else -> Questions(isSpent, isService, listOf(categoryOf(payment)))
    }
}

/** What BeSave suggests now, by the ids of the Reviews. */
fun Ledger.findSuggestions(answers: Answers, shopItems: Map<String, List<Item>> = emptyMap()): Map<String, Suggestion> {
    val waiting = findWaiting(shopItems)
    val inDoubt = waitingInDoubt(waiting)
    return waiting.mapNotNull { one ->
        val suggestion = suggestionAbout(one, answers) ?: return@mapNotNull null
        suggestion.copy(isSure = suggestion.isSure && openQuestion(suggestion, inDoubt) == null)
    }.associateBy { it.id }
}

/** The names of those that [wait] and may belong to a Merchant, known or new. */
fun Ledger.waitingInDoubt(wait: List<Waiting>): Set<String> {
    val newMerchants = wait.filter { it.isNewMerchant }.map { it.name }
    val payers = wait.filter { it.names != null && it.first.direction == Direction.In }.map { it.name }
    return namesInDoubt(newMerchants + payers, newMerchants)
}

private fun Ledger.suggestionAbout(waiting: Waiting, answers: Answers): Suggestion? {
    if (waiting.refundOf != null) return Suggestion(waiting, Decision.Refund, refundOf = waiting.refundOf, isSure = waiting.refundOf.isSure)
    if (waiting.isOwnTransfer) return Suggestion(waiting, Decision.OwnTransfer, isSure = true)

    val questions = questionsFor(waiting)
    if (!questions.areIn(answers)) return null
    val kind = questions.isSpentOrIncome?.let { answers.yes.getValue(it.id) } ?: 1.0
    val likely = questions.categories.map { answers.categories.getValue(it.id) }
    val categories = likely.firstOrNull().orEmpty().map { this.categories.getValue(it.id) }
    if (kind < 0.5) return Suggestion(waiting, Decision.OwnTransfer, categories, isSure = 1 - kind >= SURE_KIND)
    if (categories.isEmpty()) return null
    val asksAlways = questions.isPaymentService?.let { answers.yes.getValue(it.id) > 0.5 } == true
    val isSure = kind >= SURE_KIND && likely.all { best -> best.firstOrNull().let { it != null && it.id == categories.first().id && it.probability >= SURE_CATEGORY } }
    return Suggestion(waiting, decisionsAbout(waiting.first).first(), categories, asksAlways = asksAlways, isSure = isSure)
}

/** What only a User can answer, so that a Suggestion is not sure. */
enum class OpenQuestion { NoAmount, AlwaysAsk, NoName, NameInDoubt, FitsNowhereElse, PerhapsRefund, OthersWithSameName, ReviewAsks }

/** What the Review asks about a [suggestion], or null if nothing. The trial log needs to know which one it is. */
fun Ledger.openQuestion(suggestion: Suggestion, namesInDoubt: Set<String>): OpenQuestion? {
    val waiting = suggestion.waiting
    val isSingle = waiting.names == null
    val isByModel = waiting.refundOf == null && !waiting.isOwnTransfer
    return when {
        waiting.first.amountPLN == null -> OpenQuestion.NoAmount
        suggestion.asksAlways -> OpenQuestion.AlwaysAsk
        // Every Expense has a Merchant, and every Income a Payer, and nobody says which one.
        waiting.name.isBlank() && suggestion.decision in setOf(Decision.Expense, Decision.Income) -> OpenQuestion.NoName
        waiting.name in namesInDoubt && suggestion.decision != Decision.OwnTransfer -> OpenQuestion.NameInDoubt
        // "Fits nowhere else" is also what the model says about money back from any shop.
        suggestion.decision == Decision.Income && suggestion.categories.first().id == OTHER_INCOME_CATEGORY_ID -> OpenQuestion.FitsNowhereElse
        // Money from a Merchant can be a Refund of something that is not in the Ledger.
        isSingle && isByModel && waiting.name.isNotBlank() && waiting.first.direction == Direction.In -> OpenQuestion.PerhapsRefund
        // The Review says how many others with the same name it decides too.
        isSingle && waitingLike(waiting.first, suggestion.decision).isNotEmpty() -> OpenQuestion.OthersWithSameName
        questionsAbout(waiting.first, suggestion.toTransaction("", Instant.EPOCH), Instant.EPOCH, name = waiting.names?.first()).isNotEmpty() -> OpenQuestion.ReviewAsks
        else -> null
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
fun Ledger.accept(seen: Collection<Suggestion>, answers: Answers, user: String, now: Instant, shopItems: Map<String, List<Item>> = emptyMap()): Ledger {
    val current = findSuggestions(answers, shopItems)
    // They have nothing to do with each other, so each is decided on its own.
    return seen.filter { it.isSure && current[it.id] == it }.fold(Ledger()) { changes, suggestion ->
        val waiting = suggestion.waiting
        changes + decide(waiting.first, suggestion.toTransaction(user, now), now, alike = waiting.bankTransactions.drop(1), names = waiting.names.orEmpty())
    }
}
