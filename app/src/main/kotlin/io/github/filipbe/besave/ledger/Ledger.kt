package io.github.filipbe.besave.ledger

import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.CategoryGroup
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Refund
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * All versions of everything the Users track, or a part of them, such as one file or one change.
 * Versions never change, so merging two Ledgers means keeping the versions of both.
 */
@Serializable
data class Ledger(
    @SerialName("groups") val groupVersions: Set<CategoryGroup> = emptySet(),
    @SerialName("categories") val categoryVersions: Set<Category> = emptySet(),
    @SerialName("expenses") val expenseVersions: Set<Expense> = emptySet(),
    @SerialName("refunds") val refundVersions: Set<Refund> = emptySet(),
    @SerialName("incomes") val incomeVersions: Set<Income> = emptySet(),
) {
    // What the Ledger says now, by id.

    val groups by lazy { groupVersions.latest() }

    val categories by lazy { categoryVersions.latest() }

    /** Leaves out an Expense whose new Category has not arrived yet. */
    val expenses by lazy { expenseVersions.latest().filterValues { !it.deleted && it.categoryId in categories } }

    /** Leaves out Refunds whose Expense is deleted or has not arrived yet. */
    val refunds by lazy { refundVersions.latest().filterValues { !it.deleted && it.expenseId in expenses } }

    /** Leaves out an Income whose new Category has not arrived yet. */
    val incomes by lazy { incomeVersions.latest().filterValues { !it.deleted && it.categoryId in categories } }

    val size
        get() = groupVersions.size + categoryVersions.size + expenseVersions.size + refundVersions.size + incomeVersions.size

    operator fun plus(other: Ledger) = Ledger(
        groupVersions + other.groupVersions,
        categoryVersions + other.categoryVersions,
        expenseVersions + other.expenseVersions,
        refundVersions + other.refundVersions,
        incomeVersions + other.incomeVersions,
    )

    operator fun minus(other: Ledger) = Ledger(
        groupVersions - other.groupVersions,
        categoryVersions - other.categoryVersions,
        expenseVersions - other.expenseVersions,
        refundVersions - other.refundVersions,
        incomeVersions - other.incomeVersions,
    )
}
