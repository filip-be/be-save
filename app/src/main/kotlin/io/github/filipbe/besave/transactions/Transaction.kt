@file:UseSerializers(InstantAsText::class, LocalDateAsText::class, AmountAsNumber::class)

package io.github.filipbe.besave.transactions

import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.AmountAsNumber
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.ledger.Version
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

sealed interface Transaction : Version {
    /** When its first version was saved. Unlike [date], it never changes. */
    val addedAt: Instant

    /** Always above zero and with two decimals, also for a Refund. */
    val amountPLN: BigDecimal
    val date: LocalDate
    val deleted: Boolean
}

@Serializable
data class Expense(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    override val amountPLN: BigDecimal,
    override val date: LocalDate,
    val categoryId: String,
    val merchant: String,
    val note: String,
    override val savedBy: String,
    override val savedAt: Instant,
    override val deleted: Boolean,
) : Transaction

@Serializable
data class Refund(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    val expenseId: String,
    override val amountPLN: BigDecimal,
    override val date: LocalDate,
    override val savedBy: String,
    override val savedAt: Instant,
    override val deleted: Boolean,
) : Transaction

@Serializable
data class Income(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    override val amountPLN: BigDecimal,
    override val date: LocalDate,
    val categoryId: String,
    val payer: String,
    val note: String,
    override val savedBy: String,
    override val savedAt: Instant,
    override val deleted: Boolean,
) : Transaction

/** All that Users can see and open, in no particular order. */
val Ledger.transactions: List<Transaction> get() = expenses.values + refunds.values + incomes.values

fun Ledger.expenseOf(refund: Refund): Expense = expenses.getValue(refund.expenseId)

/** A Refund shares the Category of its Expense. */
fun Ledger.categoryOf(transaction: Transaction): Category = categories.getValue(
    when (transaction) {
        is Expense -> transaction.categoryId
        is Refund -> expenseOf(transaction).categoryId
        is Income -> transaction.categoryId
    }
)

/** The Merchant or the Payer, or empty if the User left it out. */
fun Ledger.otherSideOf(transaction: Transaction): String = when (transaction) {
    is Expense -> transaction.merchant
    is Refund -> expenseOf(transaction).merchant
    is Income -> transaction.payer
}

fun Iterable<Transaction>.newestFirst() =
    sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.addedAt })

fun Iterable<Transaction>.total(): BigDecimal = sumOf { it.amountPLN }.setScale(2)
