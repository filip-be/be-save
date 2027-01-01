package io.github.filipbe.besave.overview

import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.CategoryGroup
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.expenseOf
import io.github.filipbe.besave.transactions.newestFirst
import io.github.filipbe.besave.transactions.splitting.sharesOf
import io.github.filipbe.besave.transactions.total
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

enum class RefundsCount { WithPurchase, WhenMoneyCameBack }

/** What was spent and received in a Period. The largest amounts come first. */
data class Overview(
    val total: BigDecimal,
    val groups: List<GroupTotal>,
    /** Every month the Period touches, also those without Transactions. */
    val months: List<MonthTotal>,
    /** The Income Group, or null if there was no Income. */
    val income: GroupTotal?,
) {
    /** What the Users did not spend of their Income. Below zero if they spent more. */
    val left: BigDecimal? get() = income?.let { it.total - total }
}

data class GroupTotal(val group: CategoryGroup, val total: BigDecimal, val categories: List<CategoryTotal>)

/** What is divided is in the [transactions] with only what counts in this [category], see [sharesOf]. */
data class CategoryTotal(val category: Category, val total: BigDecimal, val transactions: List<Transaction>)

data class MonthTotal(val month: YearMonth, val total: BigDecimal)

fun Ledger.overview(period: Period, refundsCount: RefundsCount): Overview {
    fun countedOn(transaction: Transaction): LocalDate =
        if (transaction is Refund && refundsCount == RefundsCount.WithPurchase) expenseOf(transaction).date else transaction.date

    val counted = (expenses.values + refunds.values).filter { countedOn(it) in period }
    val byMonth = counted.groupBy { YearMonth.from(countedOn(it)) }

    return Overview(
        total = spent(counted),
        groups = totalsByGroup(counted.flatMap(::sharesOf), ::spent),
        months = period.months().map { MonthTotal(it, spent(byMonth[it].orEmpty())) },
        income = totalsByGroup(incomes.values.filter { it.date in period }) { it.total() }.singleOrNull(),
    )
}

private fun <T : Transaction> Ledger.totalsByGroup(transactions: List<T>, totalOf: (List<T>) -> BigDecimal): List<GroupTotal> =
    transactions.groupBy { categoryOf(it)!! }
        .map { (category, inCategory) -> CategoryTotal(category, totalOf(inCategory), inCategory.newestFirst()) }
        .sortedByDescending { it.total }
        .groupBy { groups.getValue(it.category.groupId) }
        .map { (group, categories) -> GroupTotal(group, categories.sumOf { it.total }, categories) }
        .sortedByDescending { it.total }

/** Refunds are subtracted, so this can fall below zero. */
private fun spent(transactions: List<Transaction>): BigDecimal =
    transactions.sumOf { if (it is Refund) -it.amountPLN else it.amountPLN }.setScale(2)
