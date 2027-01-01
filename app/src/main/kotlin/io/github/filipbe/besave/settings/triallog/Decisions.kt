package io.github.filipbe.besave.settings.triallog

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.suggesting.Answers
import io.github.filipbe.besave.banks.suggesting.LikelyCategory
import io.github.filipbe.besave.banks.suggesting.Suggestion
import io.github.filipbe.besave.banks.suggesting.Waiting
import io.github.filipbe.besave.banks.suggesting.findWaiting
import io.github.filipbe.besave.banks.suggesting.openQuestion
import io.github.filipbe.besave.banks.suggesting.questionsFor
import io.github.filipbe.besave.banks.suggesting.waitingInDoubt
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latest
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.splitting.isDivided
import io.github.filipbe.besave.transactions.transactions

/** What BeSave suggested or a User saved. */
enum class Kind { None, Expense, Income, Refund, OwnTransfer, AlwaysAsk, Divided, Dismissed, Deleted }

/** What a User saved, compared with what BeSave suggested. Second and Third are the other two Categories that it offered. */
enum class Answer { Same, Second, Third, OtherCategory, OtherExpense, OtherKind }

/** How the User saved it. OneByOne is one payment that they opened from the Review of several. */
enum class Via { AcceptMany, OneTap, Review, OneByOne }

/** What a Suggestion goes by. The last three are rules, which need no model. */
enum class Basis { Name, Order, ShopEmail, RefundNotice, SameMerchant, SameAccount }

enum class SavedBy { User, Besave }

/** What was on the screen: the [suggestions] by the ids of the Reviews, and what they come from. */
class Shown(val ledger: Ledger, val answers: Answers, val suggestions: Map<String, Suggestion>) {
    val inDoubt by lazy { ledger.waitingInDoubt(ledger.findWaiting()) }
}

private data class Saved(
    val kind: Kind,
    val categoryId: String? = null,
    /** The Expense and the Part of it that the money came back from. */
    val refundOf: Pair<String, String?>? = null,
    val partCategories: List<String> = emptyList(),
)

private fun savedIn(version: Dated): Saved = when (version) {
    is BankTransaction -> Saved(Kind.Dismissed)
    is Transaction -> when {
        version.deleted -> Saved(Kind.Deleted)
        version is Expense -> if (version.isDivided) Saved(Kind.Divided, partCategories = version.parts.map { it.categoryId }) else Saved(Kind.Expense, version.categoryId)
        version is Income -> Saved(Kind.Income, version.categoryId)
        version is Refund -> Saved(Kind.Refund, refundOf = version.expenseId to version.partId)
        else -> Saved(Kind.OwnTransfer)
    }
    else -> error("Neither a Transaction nor a Bank Transaction")
}

private fun savedAs(merchant: Merchant) = if (merchant.alwaysAsk) Saved(Kind.AlwaysAsk) else Saved(Kind.Expense, merchant.categoryId)

/** Compares what Users save with what BeSave suggested, and tells it without names. */
class Decisions(private val numbers: Numbers) {
    private var latest: Shown? = null

    /**
     * What the list showed last about each Review. A new Category makes the model answer everything again, so a Suggestion
     * can be gone by the time the User saves something else instead.
     */
    private var lastShown = emptyMap<String, Shown>()

    fun show(shown: Shown, remembersEarlier: Boolean) {
        latest = shown
        lastShown = (if (remembersEarlier) lastShown else emptyMap()) + shown.suggestions.mapValues { shown }
    }

    fun forget() {
        latest = null
        lastShown = emptyMap()
    }

    /**
     * The lines about what the [changes] to the Ledger [before] them say. [seen] are the Suggestions that the User accepted
     * in the list, or null if they saved something else.
     */
    fun linesAbout(before: Ledger, changes: Ledger, seen: List<Suggestion>?): List<Line> {
        val after = before + changes
        val versions = changes.datedVersions.filter { it.savedBy != BESAVE }.latest()
        val decided = decidedLines(before, after, versions, changes.merchantNameVersions.map { it.id }.toSet(), seen)
        val accepted = seen?.let { Line(Event.Accepted).with(Fact.Listed, it.size).with(Fact.Accepted, decided.size) }
        return listOfNotNull(accepted) + decided + correctedLines(before, after, versions) + merchantLines(before, changes) + orderLines(changes)
    }

    private fun decidedLines(before: Ledger, after: Ledger, versions: Map<String, Dated>, newNames: Set<String>, seen: List<Suggestion>?): List<Line> {
        val decided = versions.filterKeys { it in before.toReview }
        if (decided.isEmpty() && newNames.isEmpty()) return emptyList()
        val stillJoint = after.findReviews().joint.map { it.id }.toSet()

        return before.findWaiting().mapNotNull { waiting ->
            val isJoint = waiting.names != null
            val about = waiting.bankTransactions.mapNotNull { decided[it.id] }
            // A payment that several sellers share still waits for the others, but BeSave knows this one now.
            val learned = after.merchantNamed(waiting.name).takeIf { isJoint && waiting.id !in stillJoint && nameId(waiting.name) in newNames }
            val saved = about.firstOrNull()?.let(::savedIn) ?: learned?.let(::savedAs) ?: return@mapNotNull null

            val shown = lastShown[waiting.id]
            lastShown = lastShown - waiting.id // It holds a whole Ledger. What still waits is shown again.
            val isOneByOne = isJoint && (about.singleOrNull() as? Transaction)?.onlyThis == true
            Line(Event.Decided)
                .with(Fact.Merchant, merchantNumber(after, waiting.name))
                .with(Fact.Payment, if (isJoint) null else numbers.of(Thing.Payment, waiting.first.id))
                .with(Fact.Payments, waiting.bankTransactions.size)
                .with(Fact.Decided, if (about.isEmpty()) waiting.bankTransactions.size else about.size)
                .with(Fact.Way, waiting.first.direction)
                .withSuggestion(shown, waiting.id)
                .with(Fact.Saved, saved)
                .with(Fact.Answer, shown?.let { answerTo(it.suggestions.getValue(waiting.id), saved) })
                .with(Fact.Via, if (seen == null) (if (isOneByOne) Via.OneByOne else Via.Review) else if (seen.size > 1) Via.AcceptMany else Via.OneTap)
        }
    }

    private fun Line.withSuggestion(shown: Shown?, id: String): Line {
        val suggestion = shown?.suggestions?.getValue(id) ?: return with(Fact.Suggested, Kind.None)
        val asked = shown.ledger.questionsFor(suggestion.waiting)
        val yes = shown.answers.yes[asked.isSpentOrIncome?.id]
        val likely = asked.categories.map { shown.answers.categories[it.id].orEmpty() }
        with(Fact.Suggested, kindOf(suggestion))
        with(Fact.Sure, suggestion.isSure)
        with(Fact.Rule, if (suggestion.isSure) null else shown.ledger.openQuestion(suggestion, shown.inDoubt))
        with(Fact.Basis, basisOf(suggestion, shown.ledger))
        with(Fact.Kind, if (suggestion.decision == Decision.OwnTransfer) yes?.let { 1 - it } else yes)
        for ((fact, one) in listOf(Fact.First, Fact.Second, Fact.Third).zip(likely.firstOrNull().orEmpty())) with(fact, one)
        likely.getOrNull(1)?.firstOrNull()?.let { with(Fact.ByName, it) }
        with(Fact.IsService, shown.answers.yes[asked.isPaymentService?.id])
        return with(Fact.Gone, true.takeIf { id !in latest?.suggestions.orEmpty() })
    }

    private fun Line.with(fact: Fact, category: LikelyCategory) = with(fact, CategoryCode.of(category.id, numbers), category.probability)

    private fun Line.with(fact: Fact, saved: Saved) = with(fact, saved.kind, saved.categoryId?.let { CategoryCode.of(it, numbers) })

    private fun kindOf(suggestion: Suggestion) = when (suggestion.decision) {
        Decision.Expense -> if (suggestion.asksAlways) Kind.AlwaysAsk else Kind.Expense
        Decision.Income -> Kind.Income
        Decision.Refund -> Kind.Refund
        Decision.OwnTransfer -> Kind.OwnTransfer
    }

    private fun basisOf(suggestion: Suggestion, ledger: Ledger): Basis {
        val waiting = suggestion.waiting
        return when {
            waiting.refundOf != null -> if (ledger.orders[waiting.first.id]?.refundOf != null) Basis.RefundNotice else Basis.SameMerchant
            waiting.isOwnTransfer -> Basis.SameAccount
            waiting.items.isEmpty() -> Basis.Name
            else -> if (waiting.isFromShop) Basis.ShopEmail else Basis.Order
        }
    }

    private fun answerTo(suggestion: Suggestion, saved: Saved): Answer = when (saved.kind) {
        kindOf(suggestion) -> when (saved.kind) {
            Kind.Refund -> if (saved.refundOf == suggestion.refundOf?.let { it.expense.id to it.partId }) Answer.Same else Answer.OtherExpense
            Kind.Expense, Kind.Income ->
                listOf(Answer.Same, Answer.Second, Answer.Third).getOrNull(suggestion.categories.indexOfFirst { it.id == saved.categoryId }) ?: Answer.OtherCategory
            else -> Answer.Same
        }
        else -> Answer.OtherKind
    }

    /** What was a Transaction already, and is of another kind or in another Category now. */
    private fun correctedLines(before: Ledger, after: Ledger, versions: Map<String, Dated>): List<Line> = before.transactions
        .filter { it.id in versions && it.id in before.bankTransactions && savedIn(it) != savedIn(versions.getValue(it.id)) }
        .groupBy { listOf(merchantNumber(after, after.nameOf(before.bankTransactions.getValue(it.id))), it.savedBy == BESAVE, savedIn(it), savedIn(versions.getValue(it.id))) }
        .values.map { alike ->
            val one = alike.first()
            Line(Event.Corrected)
                .with(Fact.Merchant, merchantNumber(after, after.nameOf(before.bankTransactions.getValue(one.id))))
                .with(Fact.Payment, if (alike.size == 1) numbers.of(Thing.Payment, one.id) else null)
                .with(Fact.Payments, alike.size)
                .with(Fact.By, if (one.savedBy == BESAVE) SavedBy.Besave else SavedBy.User)
                .with(Fact.From, savedIn(one))
                .with(Fact.To, savedIn(versions.getValue(one.id)))
        }

    /** Known Merchants whose next payments go somewhere else from now on. */
    private fun merchantLines(before: Ledger, changes: Ledger): List<Line> = changes.merchantVersions.latest().values.mapNotNull { merchant ->
        val from = savedAs(before.merchants[merchant.id] ?: return@mapNotNull null)
        if (from == savedAs(merchant)) return@mapNotNull null
        Line(Event.MerchantChanged).with(Fact.Merchant, numbers.of(Thing.Merchant, merchant.id)).with(Fact.From, from).with(Fact.To, savedAs(merchant))
    }

    /** Emails that a User said belong to a payment. */
    private fun orderLines(changes: Ledger): List<Line> = changes.orderVersions.filter { it.savedBy != BESAVE }.map { order ->
        Line(Event.PickedEmail).with(Fact.Payment, numbers.of(Thing.Payment, order.id)).with(Fact.Products, order.sellers.sumOf { it.items.size })
    }

    /** Null without a name. A new Merchant has the same number as its first name had. */
    private fun merchantNumber(ledger: Ledger, name: String): Int? =
        if (name.isBlank()) null else numbers.of(Thing.Merchant, ledger.merchantNamed(name)?.id ?: nameId(name))
}
