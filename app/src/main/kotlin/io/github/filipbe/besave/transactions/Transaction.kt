@file:UseSerializers(InstantAsText::class, LocalDateAsText::class, AmountAsNumber::class)

package io.github.filipbe.besave.transactions

import io.github.filipbe.besave.banks.BankAccount
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.ledger.AmountAsNumber
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.merchants.merchantNameOf
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

sealed interface Transaction : Dated {
    /** Always above zero and with two decimals, also for a Refund. */
    val amountPLN: BigDecimal
    val date: LocalDate
    val direction: Direction
    val deleted: Boolean

    /** The User decided this for one alone, so BeSave does not repeat it. */
    val onlyThis: Boolean
}

/** Which way the money went, as the Users see it. */
enum class Direction { Out, In }

@Serializable
data class Expense(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    override val amountPLN: BigDecimal,
    override val date: LocalDate,
    val categoryId: String,
    /** What the Merchant was called when this version was saved, see [merchantNameOf]. */
    val merchant: String,
    val note: String,
    override val savedBy: String,
    override val savedAt: Instant,
    override val deleted: Boolean,
    /** Null if it has no Merchant, or if it is from before there were any. */
    val merchantId: String? = null,
    override val onlyThis: Boolean = false,
) : Transaction {
    override val direction get() = Direction.Out
}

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
) : Transaction {
    override val direction get() = Direction.In

    /** It is never repeated either, but it says that the next money from the same name may be a Refund too. */
    override val onlyThis get() = false
}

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
    override val onlyThis: Boolean = false,
) : Transaction {
    override val direction get() = Direction.In
}

/** One side of the money's way. The other one, at the other bank, is an Own Transfer of its own. */
@Serializable
data class OwnTransfer(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    override val amountPLN: BigDecimal,
    override val date: LocalDate,
    override val direction: Direction,
    val otherSide: String,
    override val savedBy: String,
    override val savedAt: Instant,
    override val deleted: Boolean,
    override val onlyThis: Boolean = false,
) : Transaction

/** All that Users can see and open, in no particular order. */
val Ledger.transactions: List<Transaction> get() = expenses.values + refunds.values + incomes.values + ownTransfers.values

fun Ledger.expenseOf(refund: Refund): Expense = expenses.getValue(refund.expenseId)

/** A Refund shares the Category of its Expense. Only an Own Transfer has none. */
fun Ledger.categoryOf(transaction: Transaction): Category? = when (transaction) {
    is Expense -> categories.getValue(transaction.categoryId)
    is Refund -> categoryOf(expenseOf(transaction))
    is Income -> categories.getValue(transaction.categoryId)
    is OwnTransfer -> null
}

/** The Merchant, the Payer or whoever the bank named, or empty if there is none. */
fun Ledger.otherSideOf(transaction: Transaction): String = when (transaction) {
    is Expense -> merchantNameOf(transaction)
    is Refund -> merchantNameOf(expenseOf(transaction))
    is Income -> transaction.payer
    is OwnTransfer -> transaction.otherSide
}

/** The Bank Account it was imported from, or null if a User typed it in. */
fun Ledger.bankAccountOf(transaction: Transaction): BankAccount? =
    bankTransactions[transaction.id]?.let { bankAccounts[it.bankAccountId] }

fun Iterable<Transaction>.newestFirst() =
    sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.addedAt })

fun Iterable<Transaction>.total(): BigDecimal = sumOf { it.amountPLN }.setScale(2)
