package io.github.filipbe.besave.overview

import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.CategoryGroup
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.expenseOf
import io.github.filipbe.besave.transactions.newestFirst
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

enum class RefundsCount { WithPurchase, WhenMoneyCameBack }

/** What was spent in a Period. The largest amounts come first. */
data class Overview(
    val total: BigDecimal,
    val groups: List<GroupTotal>,
    /** Every month the Period touches, also those without Transactions. */
    val months: List<MonthTotal>,
)

data class GroupTotal(val group: CategoryGroup, val total: BigDecimal, val categories: List<CategoryTotal>)

data class CategoryTotal(val category: Category, val total: BigDecimal, val transactions: List<Transaction>)

data class MonthTotal(val month: YearMonth, val total: BigDecimal)

fun Ledger.overview(period: Period, refundsCount: RefundsCount): Overview {
    fun countedOn(transaction: Transaction): LocalDate = when (refundsCount) {
        RefundsCount.WithPurchase -> expenseOf(transaction).date
        RefundsCount.WhenMoneyCameBack -> transaction.date
    }

    val counted = (expenses.values + refunds.values).filter { countedOn(it) in period }

    val categoryTotals = counted.groupBy(::categoryOf)
        .map { (category, transactions) -> CategoryTotal(category, spent(transactions), transactions.newestFirst()) }
        .sortedByDescending { it.total }
    val groupTotals = categoryTotals.groupBy { groups.getValue(it.category.groupId) }
        .map { (group, categories) -> GroupTotal(group, categories.sumOf { it.total }, categories) }
        .sortedByDescending { it.total }
    val byMonth = counted.groupBy { YearMonth.from(countedOn(it)) }

    return Overview(
        total = spent(counted),
        groups = groupTotals,
        months = period.months().map { MonthTotal(it, spent(byMonth[it].orEmpty())) },
    )
}

/** Refunds are subtracted, so this can fall below zero. */
private fun spent(transactions: List<Transaction>): BigDecimal =
    transactions.sumOf { if (it is Refund) -it.amountPLN else it.amountPLN }.setScale(2)
