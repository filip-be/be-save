package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.merchantToPay
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.isSimilarName
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.income.IncomeDraft
import io.github.filipbe.besave.transactions.income.newIncome
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth

/** All waiting Bank Transactions of one Merchant or Payer, which a User decides at once. Several sellers can share one of them. */
data class JointReview(
    val id: String,
    /** Null for a Payer and for a new Merchant. One that BeSave knows waits if it has no Category to give, such as a retired one. */
    val merchant: Merchant?,
    val name: String,
    val direction: Direction,
    /** The newest one comes first. */
    val bankTransactions: List<BankTransaction>,
    /** What the banks and Orders call them, that of the newest first. */
    val names: List<String>,
)

fun JointReview.isAbout(seller: Seller) = names.any { isSameName(it, seller.name) }

/** How much of a [bankTransaction] the Merchant or Payer got or sent. Null if there is no amount in PLN. */
fun Ledger.amountIn(review: JointReview, bankTransaction: BankTransaction): BigDecimal? {
    val sellers = sellersSharing(bankTransaction)
    if (sellers.isEmpty()) return bankTransaction.amountPLN
    return sellers.filter(review::isAbout).sumOf { it.amountPLN }
}

/** What a User says that all of a [JointReview] are, in a form that begins with the [first] of them. */
fun jointDecision(first: BankTransaction, decision: Decision, categoryId: String?, name: String, merchantId: String?, user: String, now: Instant): Transaction {
    val amount = first.amountPLN!!.toPlainString()
    return when (decision) {
        Decision.Expense -> newExpense(ExpenseDraft(amount, first.date, categoryId, name, merchantId = merchantId), user, now)
        Decision.Income -> newIncome(IncomeDraft(amount, first.date, categoryId, name), user, now)
        Decision.OwnTransfer -> newOwnTransfer(OwnTransferDraft(amount, first.date, first.name), first.direction, user, now)
        Decision.Refund -> error("Refunds are decided one by one")
    }
}

/** What waits for a Review, in the order in which the Users see it. */
data class Reviews(
    /** Those that decide the most come first. */
    val joint: List<JointReview>,
    /** What has to be decided one by one, the newest first. */
    val single: Map<YearMonth, List<BankTransaction>>,
)

fun Ledger.findReviews(): Reviews {
    val waiting = toReview.values.sortedByDescending { it.date }
    val paidNames = waiting.filter { it.direction == Direction.Out }.map { nameId(nameOf(it)) }.toSet()

    /** Money from someone whom the Users also pay is probably a Refund, and each Refund belongs to its own Expense. */
    fun isFromMerchant(it: BankTransaction) =
        it.direction == Direction.In && (nameId(nameOf(it)) in paidNames || merchantNamed(nameOf(it)) != null)

    /** The names that a decision is missing for, or none if it has to be decided by itself. */
    fun undecidedNames(it: BankTransaction): List<String> {
        val sellers = sellersSharing(it).map { seller -> seller.name }
        val names = sellers.ifEmpty { listOf(nameOf(it)) }
        val isSingle = it.amountPLN == null || names.any { name -> name.isBlank() || alwaysAsks(name) } || isFromMerchant(it)
        return if (isSingle) emptyList() else if (sellers.isEmpty()) names else names.filter { name -> merchantToPay(name) == null }
    }

    val names = waiting.map { it to undecidedNames(it) }
    return Reviews(
        joint = names.flatMap { (bankTransaction, names) -> names.map { bankTransaction to it } }
            .groupBy { (it, name) -> idFrom(it.direction, merchantNamed(name)?.id ?: name.trim().lowercase()) }
            .map { (id, about) ->
                val (newest, name) = about.first()
                val merchant = merchantNamed(name)
                JointReview(
                    id, merchant, merchant?.name ?: name, newest.direction,
                    bankTransactions = about.map { it.first }.distinct(),
                    names = about.map { it.second }.distinctBy(::nameId),
                )
            }
            .sortedByDescending { it.bankTransactions.size }, // Of equally many, the newest stays first.
        single = names.filter { (_, names) -> names.isEmpty() }.map { (it) -> it }.groupBy { YearMonth.from(it.date) },
    )
}

/** Those of other new names that may mean the same Merchant as [review]. Only a User can tell. */
fun Reviews.similarTo(review: JointReview): List<JointReview> =
    joint.filter { it.direction == Direction.Out && it.merchant == null && it.id != review.id && isSimilarName(it.name, review.name) }
