package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.importing.lastDecisionAbout
import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.merchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.merchants.payeeOf
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.otherSideOf
import io.github.filipbe.besave.transactions.splitting.isDivided
import io.github.filipbe.besave.transactions.splitting.merchantOf
import io.github.filipbe.besave.transactions.splitting.shareOf
import io.github.filipbe.besave.transactions.splitting.shares
import io.github.filipbe.besave.transactions.splitting.surpriseIn
import java.time.Instant

/**
 * A User decided otherwise than BeSave would have. Is only this one different, or are the next ones with [name] too?
 * In the second case, [others] in other Categories may have to change as well.
 */
data class Question(
    val name: String,
    val category: Category?,
    /** Where the money goes from now on, if that is another Merchant. */
    val merchant: String?,
    val others: Map<Category, List<Transaction>>,
    /** The Part that it is about, or null if it is about a whole one. */
    val partId: String? = null,
)

/**
 * What to ask before [decision] about [before] is saved, one after the other. If the User opened it as [onlyThis] one,
 * or divided it, only its Parts at a Merchant that BeSave knows can be a surprise. [name] is the first one that a
 * [JointReview] is about.
 */
fun Ledger.questionsAbout(before: Dated?, decision: Transaction, now: Instant, onlyThis: Boolean = false, name: String? = null): List<Question> = when {
    decision is Expense && decision.isDivided -> decision.parts.mapNotNull { questionAbout(it, before, decision) }
    onlyThis -> emptyList()
    else -> listOfNotNull(questionAbout(before, decision, now, name))
}

private fun Ledger.questionAbout(part: Part, before: Dated?, decision: Expense): Question? {
    val surprise = surpriseIn(before, decision, part) ?: return null
    val share = decision.shareOf(part).copy(id = (before ?: decision).id, merchantId = merchantOf(before, decision, part)?.id)
    return Question(surprise.name, categoryOf(share), surprise.merchant, othersLike(share), part.id)
}

/** What to ask before [decision] about [before] is saved, or null if it is no surprise. */
fun Ledger.questionAbout(before: Dated?, decision: Transaction, now: Instant, name: String? = null): Question? {
    if (keeps(before, decision) || !isUnusual(before, decision, name)) return null
    val (decided, taught) = withWhatItTeaches(before, decision, onlyThis = false, now, name)
    val after = this + taught + ledgerWith(listOf(decided))
    val payee = if (decision is Expense) payeeOf(decision, before, name) else null
    val calledNow = name ?: nameOf(before, decision)
    val merchant = after.otherSideOf(decided)
    val asksAboutName = payee != null && payee.getsName && !payee.isAgreed
    return Question(
        name = if (payee == null || asksAboutName) calledNow else merchant,
        category = after.categoryOf(decided),
        // For an Own Transfer that becomes an Expense under the bank's name, only the Category is news.
        merchant = merchant.takeIf { asksAboutName && !isSameName(it, calledNow) },
        others = after.othersLike(decided),
    )
}

/** What the bank or an Order calls the other side, or what the User typed in. */
private fun Ledger.nameOf(before: Dated?, decision: Transaction) = bankTransactions[before?.id]?.let(::nameOf) ?: nameAtTheBank(decision)

/** Whether an edit leaves alone what BeSave could learn from. */
fun Ledger.keeps(before: Dated?, decision: Transaction): Boolean = when (decision) {
    is Expense -> before is Expense && before.categoryId == decision.categoryId && isAtSameMerchant(before, decision)
    is Income -> before is Income && before.categoryId == decision.categoryId
    is Refund -> before is Refund
    is OwnTransfer -> before is OwnTransfer
}

/** Two Merchants can be called the same, and a new one has no id yet. */
fun Ledger.isAtSameMerchant(before: Expense, decision: Expense) =
    otherSideOf(before) == decision.merchant && (decision.merchantId == null || merchant(decision.merchantId) == merchantOf(before))

/** Whether BeSave would have made something else of it. */
fun Ledger.isUnusual(before: Dated?, decision: Transaction, about: String? = null): Boolean {
    val name = about ?: nameOf(before, decision)
    val last = if (alwaysAsks(name)) null else lastDecisionAbout(name, decision.direction)
    return when (decision) {
        is Expense -> {
            val payee = payeeOf(decision, before, about)
            val usual = payee.merchant?.categoryId
            last is OwnTransfer || payee.takesFrom != null || usual != null && usual != decision.categoryId
        }
        is Income -> last is OwnTransfer || last is Income && last.categoryId != decision.categoryId
        is OwnTransfer -> last is Income || last !is OwnTransfer && decision.direction == Direction.Out && merchantNamed(name)?.categoryId != null
        is Refund -> false
    }
}

/** The other Expenses and Parts at the same Merchant, or Incomes from the same Payer, that are in other Categories than [transaction]. */
fun Ledger.othersLike(transaction: Transaction): Map<Category, List<Transaction>> {
    val others = when (transaction) {
        is Expense -> {
            val merchant = merchantOf(transaction)?.takeUnless { it.alwaysAsk }
            expenses.values.filter { it.id != transaction.id }.flatMap { it.shares }
                .filter { merchant != null && merchantOf(it)?.id == merchant.id }
        }
        is Income -> {
            val name = nameAtTheBank(transaction)
            incomes.values.filter { isSameName(nameAtTheBank(it), name) && !alwaysAsks(name) }
        }
        is Refund, is OwnTransfer -> return emptyMap()
    }
    return others.groupBy { categoryOf(it)!! } - categoryOf(transaction)!!
}

/**
 * Gives those like [decided] that are in the Categories [from] the same Category as it has. Returns the new versions.
 * They count as saved just before it, because the next import follows the latest decision, with the name that the User gave it.
 */
fun Ledger.changeOthersLike(decided: Transaction, from: Set<String>, user: String): Ledger {
    if (from.isEmpty()) return Ledger()
    val category = categoryOf(decided)!!
    val others = othersLike(decided).filterKeys { it.id in from }.values.flatten()
    return ledgerWith(
        others.groupBy { it.id }.map { (id, shares) ->
            val whole = expenses[id] ?: incomes.getValue(id)
            whole.movedTo(category, shares, user, datedVersions.nextSavedAt(id, decided.savedAt.minusMillis(1)))
        }
    )
}

/** If it is divided, only the Parts among these [shares] move. */
private fun Transaction.movedTo(category: Category, shares: List<Transaction>, user: String, savedAt: Instant): Transaction = when (this) {
    is Expense -> copy(
        version = newId(),
        replaces = version,
        categoryId = category.id.takeUnless { isDivided },
        parts = parts.map { if (shareOf(it) in shares) it.copy(categoryId = category.id) else it },
        savedBy = user,
        savedAt = savedAt,
    )
    is Income -> copy(version = newId(), replaces = version, categoryId = category.id, savedBy = user, savedAt = savedAt)
    is Refund, is OwnTransfer -> error("It has no Category of its own")
}
