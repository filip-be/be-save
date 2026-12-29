package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.refundedExpense
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.newestFirst
import io.github.filipbe.besave.transactions.refunds.RefundDraft
import io.github.filipbe.besave.transactions.refunds.problemsWith
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.splitting.shareOf

/** An Expense, or one Part of it, that money may have come back from. */
data class Refundable(
    val expense: Expense,
    /** Null for the whole Expense. */
    val partId: String?,
    /** Whether only this one can be meant. */
    val isSure: Boolean = false,
) {
    val amountPLN get() = expense.parts.find { it.id == partId }?.amountPLN ?: expense.amountPLN

    fun draftFor(bankTransaction: BankTransaction) =
        RefundDraft(bankTransaction.amountPLN?.toPlainString().orEmpty(), bankTransaction.date, partId)
}

/**
 * What the money in [bankTransactions] that comes from a Merchant was spent on, by their ids: what an email says, or else
 * the latest Expense there with the same amount, or else the latest that is large enough. Each Expense is found for only
 * one of them.
 */
fun Ledger.findRefunds(bankTransactions: List<BankTransaction>): Map<String, Refundable> {
    val moneyIn = bankTransactions.filter { it.direction == Direction.In && it.amountPLN != null }.sortedBy { it.date }
    if (moneyIn.isEmpty()) return emptyMap()
    val (withEmail, others) = moneyIn.partition { orders[it.id]?.refundOf != null }
    val fromMerchants = others.mapNotNull { money -> merchantNamed(nameOf(money))?.let { money to it.id } }

    val byMerchant = expenses.values.newestFirst().filterIsInstance<Expense>().flatMap(::refundablesIn).groupBy({ it.first }, { it.second })
    val found = mutableMapOf<String, Refundable>()
    fun find(money: BankTransaction, among: List<Refundable>, isSure: Boolean) {
        val left = among.find { one -> found.values.none { it.expense.id == one.expense.id } }
        if (money.id !in found && left != null) found[money.id] = left.copy(isSure = isSure)
    }

    for (money in withEmail) {
        val refunded = refundedExpense(money)?.let { Refundable(it, partId = null) }
        find(money, listOfNotNull(refunded).filter { fits(money, it) }, isSure = true)
    }
    val fitting = fromMerchants.map { (money, merchantId) -> money to byMerchant[merchantId].orEmpty().filter { fits(money, it) } }
    for ((money, all) in fitting) {
        val same = all.filter { it.amountPLN.compareTo(money.amountPLN) == 0 && !hasRefund(it) }
        find(money, same, isSure = same.size == 1)
    }
    for ((money, all) in fitting) find(money, all, isSure = false)
    return found
}

/** The whole [expense] and the Parts with a Merchant of their own, each with the id of its Merchant. */
private fun Ledger.refundablesIn(expense: Expense): List<Pair<String, Refundable>> {
    val parts = expense.parts.filter { it.merchant.isNotBlank() }.map { expense.shareOf(it) to Refundable(expense, it.id) }
    return (listOf(expense to Refundable(expense, partId = null)) + parts).mapNotNull { (share, refundable) -> merchantOf(share)?.let { it.id to refundable } }
}

private fun Ledger.fits(money: BankTransaction, refundable: Refundable) =
    problemsWith(refundable.draftFor(money), refundable.expense, edited = null, today = money.date).isEmpty()

private fun Ledger.hasRefund(refundable: Refundable) =
    refundsOf(refundable.expense).any { refundable.partId == null || it.partId == null || it.partId == refundable.partId }
