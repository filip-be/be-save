package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.banks.isPaymentService
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import java.time.Instant

/** The Expense or Income called [id], which are the ones with a Category of their own. */
fun Ledger.withOwnCategory(id: String): Transaction? = expenses[id] ?: incomes[id]

/** The Expenses at the same Merchant, or Incomes from the same Payer, that are in other Categories than [transaction]. */
fun Ledger.othersLike(transaction: Transaction): Map<Category, List<Transaction>> {
    val name = nameAtTheBank(transaction)
    if (isPaymentService(name)) return emptyMap()
    return (expenses.values + incomes.values)
        .filter { it.direction == transaction.direction && isSameName(nameAtTheBank(it), name) }
        .groupBy { categoryOf(it)!! }
        .minus(categoryOf(transaction)!!)
}

/**
 * Gives those like [decided] that are in the Categories [from] the same Category as it has. Returns the new versions.
 * They count as saved just before it, because the next import follows the latest decision, with the name that the User gave it.
 */
fun Ledger.changeOthersLike(decided: Transaction, from: Set<String>, user: String): Ledger {
    val category = categoryOf(decided)!!
    val others = othersLike(decided).filterKeys { it.id in from }.values.flatten()
    return ledgerWith(others.map { it.movedTo(category, user, datedVersions.nextSavedAt(it.id, decided.savedAt.minusMillis(1))) })
}

private fun Transaction.movedTo(category: Category, user: String, savedAt: Instant): Transaction = when (this) {
    is Expense -> copy(version = newId(), replaces = version, categoryId = category.id, savedBy = user, savedAt = savedAt)
    is Income -> copy(version = newId(), replaces = version, categoryId = category.id, savedBy = user, savedAt = savedAt)
    is Refund, is OwnTransfer -> error("It has no Category of its own")
}
