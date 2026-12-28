package io.github.filipbe.besave.transactions.splitting

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.expenseOf
import io.github.filipbe.besave.transactions.partOf
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.total
import java.math.BigDecimal
import java.math.RoundingMode

val Expense.isDivided get() = parts.isNotEmpty()

/** The [part] as if it were an Expense of its own, to show and count. It leads to the whole one, and is never saved. */
fun Expense.shareOf(part: Part): Expense {
    val share = copy(amountPLN = part.amountPLN, categoryId = part.categoryId, note = part.note, parts = emptyList())
    // Without a Merchant of its own, it was paid to the one of the whole Expense.
    return if (part.merchant.isBlank()) share else share.copy(merchant = part.merchant, merchantId = part.merchantId)
}

/** What has one Category and one Merchant: each Part, or the whole Expense if it is not divided. */
val Expense.shares: List<Expense> get() = if (isDivided) parts.map(::shareOf) else listOf(this)

/** What a [transaction] counts for in each Category. It adds up to its amount. */
fun Ledger.sharesOf(transaction: Transaction): List<Transaction> = when (transaction) {
    is Expense -> transaction.shares
    is Refund -> sharesOf(transaction)
    else -> listOf(transaction)
}

/**
 * A Refund of a whole divided Expense is spread over the Parts, in proportion to what their own Refunds and the earlier
 * ones of the whole left of each.
 */
private fun Ledger.sharesOf(refund: Refund): List<Refund> {
    val expense = expenseOf(refund)
    if (!expense.isDivided || partOf(refund) != null) return listOf(refund)

    fun spread(amount: BigDecimal, left: List<BigDecimal>): List<BigDecimal> {
        val weights = left.map { it.max(BigDecimal.ZERO) }
        // Users who are offline can together refund more than there was.
        return divide(amount, if (weights.any { it.signum() > 0 }) weights else expense.parts.map { it.amountPLN })
    }

    val earlier = refundsOf(expense)
        .filter { partOf(it) == null }
        .sortedWith(compareBy({ it.date }, { it.addedAt }, { it.id }))
        .takeWhile { it.id != refund.id }
    val left = earlier.fold(expense.parts.map { it.amountPLN - refundsOf(expense, it.id).total() }) { left, other ->
        left.zip(spread(other.amountPLN, left), BigDecimal::minus)
    }
    return expense.parts.zip(spread(refund.amountPLN, left)) { part, amount -> refund.copy(amountPLN = amount, partId = part.id) }
        .filter { it.amountPLN.signum() > 0 }
}

/** Divides [amount] in proportion to the [weights], so that it adds up to the grosz. At least one of them is above zero. */
fun divide(amount: BigDecimal, weights: List<BigDecimal>): List<BigDecimal> {
    var amountLeft = amount
    var weightLeft = weights.sumOf { it }
    return weights.map { weight ->
        val share = if (weight.signum() == 0) BigDecimal("0.00") else (amountLeft * weight).divide(weightLeft, 2, RoundingMode.HALF_UP)
        amountLeft -= share
        weightLeft -= weight
        share
    }
}
