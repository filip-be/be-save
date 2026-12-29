package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.categories.isActive
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.nameFor
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.partIdOf
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.transactions
import java.time.Instant

/** What BeSave makes of a new [bankTransaction] by itself, or null if it has to wait for a Review. */
fun Ledger.recognise(bankTransaction: BankTransaction): Transaction? {
    val recognised = recogniseContent(bankTransaction)
    val order = orders[bankTransaction.id]
    if (recognised !is Expense || order == null) return recognised
    return recognised.copy(version = idFrom(recognised.version, order.version), orderVersion = order.version)
}

private fun Ledger.recogniseContent(bankTransaction: BankTransaction): Transaction? {
    val savedAt = bankTransaction.savedAt.plusMillis(1)
    val isBetweenBankAccounts = bankTransaction.otherAccount != null &&
        bankAccounts.values.any { it.number == bankTransaction.otherAccount }
    if (isBetweenBankAccounts) return bankTransaction.toOwnTransfer(BESAVE, savedAt)

    val sellers = sellersSharing(bankTransaction)
    if (sellers.isNotEmpty()) return bankTransaction.dividedAmong(sellers, this, savedAt)
    val name = nameOf(bankTransaction)
    if (alwaysAsks(name)) return null
    return when (val last = lastDecisionLike(bankTransaction)) {
        is OwnTransfer -> bankTransaction.toOwnTransfer(BESAVE, savedAt)
        is Income -> if (isActive(last.categoryId)) bankTransaction.decidedLike(last, BESAVE, savedAt) else null
        is Refund -> null // It belongs to one Expense, which only a User can tell.
        is Expense, null -> {
            val merchant = merchantToPay(name).takeIf { bankTransaction.direction == Direction.Out } ?: return null
            // One that nobody has saved yet has no id that others could rely on.
            bankTransaction.toExpense(merchant.categoryId, merchant.id.takeIf { merchant in merchantVersions }, merchant.name, BESAVE, savedAt)
        }
    }
}

/** The Merchant that [name] means, if BeSave knows which Category its payments get. */
fun Ledger.merchantToPay(name: String): Merchant? = merchantNamed(name)?.takeIf { it.categoryId != null && isActive(it.categoryId) }

/** One Part for each of the [sellers], or null as long as one of them has no Category. */
private fun BankTransaction.dividedAmong(sellers: List<Seller>, ledger: Ledger, savedAt: Instant): Expense? {
    fun savedId(merchant: Merchant?) = merchant?.id?.takeIf { merchant in ledger.merchantVersions }

    val parts = sellers.map { seller ->
        val merchant = ledger.merchantToPay(seller.name) ?: return null
        Part(partIdOf(id, seller), seller.amountPLN, merchant.categoryId!!, merchant.name, note = "", savedId(merchant))
    }
    val service = ledger.merchantNamed(name)
    val whole = toExpense(categoryId = null, savedId(service), service?.nameFor(name) ?: name, BESAVE, savedAt) ?: return null
    return whole.copy(version = idFrom(whole.version, parts), onlyThis = true, parts = parts)
}

/** The same for all that wait. A decision can settle them later, for example because another User made it on their phone. */
fun Ledger.recogniseWaiting(): List<Transaction> = toReview.values.mapNotNull(::recognise)

/**
 * The Users' latest decision about the same name, or an Own Transfer about the same account number. Only those go by
 * the number, because a Payment Service uses one account for many Merchants, whose names it may give.
 */
private fun Ledger.lastDecisionLike(new: BankTransaction): Transaction? {
    val name = nameOf(new)
    // An Order knows better than the number who got the money.
    val number = new.otherAccount.takeIf { new.id !in orders }
    val aboutNumber = number?.let(decisionsByAccount::get).orEmpty().filter { it.direction == new.direction && counts(it, name) }
    return listOfNotNull(
        lastDecisionAbout(name, new.direction),
        aboutNumber.maxWithOrNull(latestLast) as? OwnTransfer,
    ).maxWithOrNull(latestLast)
}

/** The Users' latest decision about money to or from [name] that was not for only one. */
fun Ledger.lastDecisionAbout(name: String, direction: Direction): Transaction? {
    if (name.isBlank()) return null
    return decisionsByName[nameId(name)].orEmpty().filter { it.direction == direction && counts(it, name) }.maxWithOrNull(latestLast)
}

/** What was decided about payments to [name] before a User took it out of its Merchant is forgotten. */
private fun Ledger.counts(decision: Transaction, name: String): Boolean {
    if (decision.direction == Direction.In) return true
    val takenOut = merchantNames[nameId(name)]?.takeIf { it.merchantId == null } ?: return true
    return decision.savedAt > takenOut.savedAt
}

/**
 * What the Users decided, unless it was replaced or deleted since. "Only this one" is not repeated, but it does not
 * undo what was decided about the same Transaction before.
 */
fun Ledger.findDecisionsToRepeat(): List<Transaction> {
    val current = transactions.associateBy { it.id }
    return datedVersions.filterIsInstance<Transaction>().filter {
        val now = current[it.id]
        it.savedBy != BESAVE && !it.onlyThis && !it.deleted && now != null && (now.onlyThis || now.version == it.version)
    }
}

/** The name that the bank or an email gave, or what a User typed in. The User may have corrected it, but the same one will come again. */
fun Ledger.nameAtTheBank(transaction: Transaction): String = bankTransactions[transaction.id]?.let { nameWhenDecided(it, transaction) } ?: when (transaction) {
    is Expense -> transaction.merchant
    is Refund -> expenses[transaction.expenseId]?.merchant.orEmpty()
    is Income -> transaction.payer
    is OwnTransfer -> transaction.otherSide
}

/** An Order that arrived after a User's decision does not change what the decision was about. */
private fun Ledger.nameWhenDecided(bankTransaction: BankTransaction, decision: Transaction): String {
    val order = orders[bankTransaction.id]
    val isLate = order != null && decision.savedBy != BESAVE && order.savedAt > decision.savedAt
    return if (isLate) bankTransaction.name else nameOf(bankTransaction)
}

/**
 * The same decision about another Bank Transaction, or null if a User has to make it. Every phone that decides
 * the same saves the same version.
 */
fun BankTransaction.decidedLike(earlier: Transaction, savedBy: String, savedAt: Instant): Transaction? = when (earlier) {
    is Expense -> toExpense(earlier.categoryId!!, earlier.merchantId, earlier.merchant, savedBy, savedAt)?.copy(onlyThis = earlier.onlyThis)
    // One from before Payers were needed may have none.
    is Income -> toIncome(earlier.categoryId, earlier.payer.ifBlank { name }, savedBy, savedAt)?.copy(onlyThis = earlier.onlyThis)
    is OwnTransfer -> toOwnTransfer(savedBy, savedAt)?.copy(onlyThis = earlier.onlyThis)
    is Refund -> null
}

private fun BankTransaction.toExpense(categoryId: String?, merchantId: String?, merchant: String, savedBy: String, savedAt: Instant): Expense? {
    return Expense(
        id = id,
        version = idFrom(version, "expense", categoryId, merchantId, merchant, savedBy, savedAt),
        replaces = version,
        addedAt = addedAt,
        amountPLN = amountPLN ?: return null,
        date = date,
        categoryId = categoryId,
        merchant = merchant,
        note = "",
        savedBy = savedBy,
        savedAt = savedAt,
        deleted = false,
        merchantId = merchantId,
    )
}

private fun BankTransaction.toIncome(categoryId: String, payer: String, savedBy: String, savedAt: Instant): Income? {
    return Income(
        id = id,
        version = idFrom(version, "income", categoryId, payer, savedBy, savedAt),
        replaces = version,
        addedAt = addedAt,
        amountPLN = amountPLN ?: return null,
        date = date,
        categoryId = categoryId,
        payer = payer,
        note = "",
        savedBy = savedBy,
        savedAt = savedAt,
        deleted = false,
    )
}

private fun BankTransaction.toOwnTransfer(savedBy: String, savedAt: Instant): OwnTransfer? {
    return OwnTransfer(
        id = id,
        version = idFrom(version, "own transfer", savedBy, savedAt),
        replaces = version,
        addedAt = addedAt,
        amountPLN = amountPLN ?: return null,
        date = date,
        direction = direction,
        otherSide = name,
        savedBy = savedBy,
        savedAt = savedAt,
        deleted = false,
    )
}
