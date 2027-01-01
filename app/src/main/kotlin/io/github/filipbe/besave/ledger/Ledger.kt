package io.github.filipbe.besave.ledger

import io.github.filipbe.besave.banks.BankAccount
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.STARTING_DATE_ID
import io.github.filipbe.besave.banks.StartingDate
import io.github.filipbe.besave.banks.importing.findDecisionsToRepeat
import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.CategoryGroup
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.MerchantName
import io.github.filipbe.besave.merchants.joinsAmong
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.merchants.unsavedMerchants
import io.github.filipbe.besave.orders.Order
import io.github.filipbe.besave.orders.latestOrders
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.splitting.shares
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
    @SerialName("merchants") val merchantVersions: Set<Merchant> = emptySet(),
    @SerialName("merchantNames") val merchantNameVersions: Set<MerchantName> = emptySet(),
    @SerialName("expenses") val expenseVersions: Set<Expense> = emptySet(),
    @SerialName("refunds") val refundVersions: Set<Refund> = emptySet(),
    @SerialName("incomes") val incomeVersions: Set<Income> = emptySet(),
    @SerialName("ownTransfers") val ownTransferVersions: Set<OwnTransfer> = emptySet(),
    @SerialName("bankTransactions") val bankTransactionVersions: Set<BankTransaction> = emptySet(),
    @SerialName("bankAccounts") val bankAccountVersions: Set<BankAccount> = emptySet(),
    @SerialName("startingDates") val startingDateVersions: Set<StartingDate> = emptySet(),
    @SerialName("orders") val orderVersions: Set<Order> = emptySet(),
) {
    /** Transactions of every kind together with Bank Transactions. */
    val datedVersions: List<Dated> by lazy {
        listOf(expenseVersions, refundVersions, incomeVersions, ownTransferVersions, bankTransactionVersions).flatten()
    }

    // What the Ledger says now, by id.

    val groups by lazy { groupVersions.latest() }

    val categories by lazy { categoryVersions.latest() }

    private val unsaved by lazy { unsavedMerchants() }

    /** Also those that nobody has saved yet, and those that were joined with another one. */
    val merchants by lazy { (merchantVersions + unsaved.merchantVersions).latest() }

    val merchantNames by lazy { (merchantNameVersions + unsaved.merchantNameVersions).latest() }

    /** The id of the Merchant that each one was joined with. */
    val joins by lazy { joinsAmong(merchants.values) }

    val bankAccounts by lazy { bankAccountVersions.latest() }

    /** Null until a User imports for the first time. */
    val startingDate by lazy { startingDateVersions.latest()[STARTING_DATE_ID] }

    /**
     * A Transaction made from a Bank Transaction has the same id, and so has every later decision about it.
     * Only the latest one counts, whatever its kind, so nothing is ever counted twice.
     */
    private val counting by lazy {
        val outdated = expensesOfOtherOrders()
        datedVersions.filterNot { it is Expense && it in outdated }.latest()
    }

    /**
     * Phones that are offline can find different Orders for one payment. What BeSave made of one that no longer counts
     * goes away, unless money came back for it and BeSave made nothing of the Order that counts.
     */
    private fun expensesOfOtherOrders(): Set<Expense> {
        val (current, others) = expenseVersions.filter { it.savedBy == BESAVE && it.orderVersion != null }
            .partition { it.orderVersion == orders[it.id]?.version }
        if (others.isEmpty()) return emptySet()
        val refunded = datedVersions.latest().values.filterIsInstance<Refund>().filter { !it.deleted }.map { it.expenseId }.toSet()
        val kept = refunded - current.map { it.id }.toSet()
        return others.filter { it.id !in kept }.toSet()
    }

    /** Leaves out an Expense whose new Category has not arrived yet. */
    val expenses by lazy { counting.only<Expense>().filterValues { !it.deleted && it.shares.all { share -> share.categoryId in categories } } }

    /** Leaves out Refunds whose Expense is deleted or has not arrived yet. */
    val refunds by lazy { counting.only<Refund>().filterValues { !it.deleted && it.expenseId in expenses } }

    /** Leaves out an Income whose new Category has not arrived yet. */
    val incomes by lazy { counting.only<Income>().filterValues { !it.deleted && it.categoryId in categories } }

    val ownTransfers by lazy { counting.only<OwnTransfer>().filterValues { !it.deleted } }

    /** What the Users decided and BeSave may do again. */
    val decisionsToRepeat: List<Transaction> by lazy { findDecisionsToRepeat() }

    // Found at once, because a whole year of Bank Transactions can wait.

    val decisionsByName by lazy { decisionsToRepeat.groupBy { nameId(nameAtTheBank(it)) } }

    val decisionsByAccount by lazy { decisionsToRepeat.groupBy { bankTransactions[it.id]?.otherAccount } }

    /** What the banks reported, whatever was decided about it later. */
    val bankTransactions by lazy { bankTransactionVersions.latest() }

    /** What emails say about Bank Transactions, by their ids. */
    val orders by lazy { latestOrders() }

    /** The Bank Transactions that wait for a Review. */
    val toReview by lazy { counting.only<BankTransaction>().filterValues { !it.dismissed } }

    val size get() =
        groupVersions.size + categoryVersions.size + merchantVersions.size + merchantNameVersions.size +
            bankAccountVersions.size + startingDateVersions.size + orderVersions.size + datedVersions.size

    operator fun plus(other: Ledger) = Ledger(
        groupVersions + other.groupVersions,
        categoryVersions + other.categoryVersions,
        merchantVersions + other.merchantVersions,
        merchantNameVersions + other.merchantNameVersions,
        expenseVersions + other.expenseVersions,
        refundVersions + other.refundVersions,
        incomeVersions + other.incomeVersions,
        ownTransferVersions + other.ownTransferVersions,
        bankTransactionVersions + other.bankTransactionVersions,
        bankAccountVersions + other.bankAccountVersions,
        startingDateVersions + other.startingDateVersions,
        orderVersions + other.orderVersions,
    )

    operator fun minus(other: Ledger) = Ledger(
        groupVersions - other.groupVersions,
        categoryVersions - other.categoryVersions,
        merchantVersions - other.merchantVersions,
        merchantNameVersions - other.merchantNameVersions,
        expenseVersions - other.expenseVersions,
        refundVersions - other.refundVersions,
        incomeVersions - other.incomeVersions,
        ownTransferVersions - other.ownTransferVersions,
        bankTransactionVersions - other.bankTransactionVersions,
        bankAccountVersions - other.bankAccountVersions,
        startingDateVersions - other.startingDateVersions,
        orderVersions - other.orderVersions,
    )
}

private inline fun <reified V : Version> Map<String, Version>.only(): Map<String, V> =
    values.filterIsInstance<V>().associateBy { it.id }

/** A part of the Ledger with only these versions. */
fun ledgerWith(versions: Iterable<Dated>) = Ledger(
    expenseVersions = versions.filterIsInstance<Expense>().toSet(),
    refundVersions = versions.filterIsInstance<Refund>().toSet(),
    incomeVersions = versions.filterIsInstance<Income>().toSet(),
    ownTransferVersions = versions.filterIsInstance<OwnTransfer>().toSet(),
    bankTransactionVersions = versions.filterIsInstance<BankTransaction>().toSet(),
    orderVersions = versions.filterIsInstance<Order>().toSet(),
)
