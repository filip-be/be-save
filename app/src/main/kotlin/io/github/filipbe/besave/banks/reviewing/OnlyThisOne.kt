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
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.otherSideOf
import io.github.filipbe.besave.transactions.transactions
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
)

/** What to ask before [decision] about [before] is saved, or null if it is no surprise. */
fun Ledger.questionAbout(before: Dated?, decision: Transaction, now: Instant): Question? {
    if (keeps(before, decision) || !isUnusual(before, decision)) return null
    val after = this + decide(before, decision, now)
    val decided = after.transactions.first { it.id == (before ?: decision).id }
    val payee = if (decision is Expense) payeeOf(decision, before) else null
    val merchant = after.otherSideOf(decided)
    val asksAboutName = payee != null && payee.getsName && !payee.isAgreed
    return Question(
        name = if (payee == null || asksAboutName) nameOf(before, decision) else merchant,
        category = after.categoryOf(decided),
        // For an Own Transfer that becomes an Expense under the bank's name, only the Category is news.
        merchant = merchant.takeIf { asksAboutName && !isSameName(it, nameOf(before, decision)) },
        others = after.othersLike(decided),
    )
}

/** What the bank calls the other side, or what the User typed in. */
private fun Ledger.nameOf(before: Dated?, decision: Transaction) = bankTransactions[before?.id]?.name ?: nameAtTheBank(decision)

/** Whether an edit leaves alone what BeSave could learn from. */
fun Ledger.keeps(before: Dated?, decision: Transaction): Boolean = when (decision) {
    is Expense -> before is Expense && before.categoryId == decision.categoryId && isAtSameMerchant(before, decision)
    is Income -> before is Income && before.categoryId == decision.categoryId
    is Refund -> before is Refund
    is OwnTransfer -> before is OwnTransfer
}

/** Two Merchants can be called the same, and a new one has no id yet. */
private fun Ledger.isAtSameMerchant(before: Expense, decision: Expense) =
    otherSideOf(before) == decision.merchant && (decision.merchantId == null || merchant(decision.merchantId) == merchantOf(before))

/** Whether BeSave would have made something else of it. */
fun Ledger.isUnusual(before: Dated?, decision: Transaction): Boolean {
    val name = nameOf(before, decision)
    val last = if (alwaysAsks(name)) null else lastDecisionAbout(name, decision.direction)
    return when (decision) {
        is Expense -> {
            val payee = payeeOf(decision, before)
            val usual = payee.merchant?.categoryId
            last is OwnTransfer || payee.takesFrom != null || usual != null && usual != decision.categoryId
        }
        is Income -> last is OwnTransfer || last is Income && last.categoryId != decision.categoryId
        is OwnTransfer -> last is Income || last !is OwnTransfer && decision.direction == Direction.Out && merchantNamed(name)?.categoryId != null
        is Refund -> false
    }
}

/** The Expenses at the same Merchant, or Incomes from the same Payer, that are in other Categories than [transaction]. */
fun Ledger.othersLike(transaction: Transaction): Map<Category, List<Transaction>> {
    val others = when (transaction) {
        is Expense -> {
            val merchant = merchantOf(transaction)?.takeUnless { it.alwaysAsk }
            expenses.values.filter { merchant != null && merchantOf(it)?.id == merchant.id }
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
    return ledgerWith(others.map { it.movedTo(category, user, datedVersions.nextSavedAt(it.id, decided.savedAt.minusMillis(1))) })
}

private fun Transaction.movedTo(category: Category, user: String, savedAt: Instant): Transaction = when (this) {
    is Expense -> copy(version = newId(), replaces = version, categoryId = category.id, savedBy = user, savedAt = savedAt)
    is Income -> copy(version = newId(), replaces = version, categoryId = category.id, savedBy = user, savedAt = savedAt)
    is Refund, is OwnTransfer -> error("It has no Category of its own")
}
