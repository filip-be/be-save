@file:UseSerializers(InstantAsText::class, LocalDateAsText::class, AmountAsNumber::class)

package io.github.filipbe.besave.transactions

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

/** The Expense itself, or the one a Refund belongs to. */
fun Ledger.expenseOf(transaction: Transaction): Expense = when (transaction) {
    is Expense -> transaction
    is Refund -> expenses.getValue(transaction.expenseId)
}

/** A Refund shares the Category of its Expense. */
fun Ledger.categoryOf(transaction: Transaction) = categories.getValue(expenseOf(transaction).categoryId)

fun Iterable<Transaction>.newestFirst() =
    sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.addedAt })

fun Iterable<Transaction>.total(): BigDecimal = sumOf { it.amountPLN }.setScale(2)
