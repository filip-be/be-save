package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.isSimilarName
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.transactions.Direction
import java.time.YearMonth

/** All waiting Bank Transactions of one Merchant or Payer, which a User decides at once. */
data class JointReview(
    val id: String,
    /** Null for a Payer and for a new Merchant. One that BeSave knows waits if it has no Category to give, such as a retired one. */
    val merchant: Merchant?,
    val name: String,
    val direction: Direction,
    /** The newest one comes first. */
    val bankTransactions: List<BankTransaction>,
)

/** What waits for a Review, in the order in which the Users see it. */
data class Reviews(
    /** Those that decide the most come first. */
    val joint: List<JointReview>,
    /** What has to be decided one by one, the newest first. */
    val single: Map<YearMonth, List<BankTransaction>>,
)

fun Ledger.findReviews(): Reviews {
    val waiting = toReview.values.sortedByDescending { it.date }
    val paidNames = waiting.filter { it.direction == Direction.Out }.map { nameId(it.name) }.toSet()

    /** Money from someone whom the Users also pay is probably a Refund, and each Refund belongs to its own Expense. */
    fun isFromMerchant(it: BankTransaction) = it.direction == Direction.In && (nameId(it.name) in paidNames || merchantNamed(it.name) != null)

    val (single, joint) = waiting.partition { it.name.isBlank() || it.amountPLN == null || alwaysAsks(it.name) || isFromMerchant(it) }
    return Reviews(
        joint = joint.groupBy { idFrom(it.direction, merchantNamed(it.name)?.id ?: it.name.trim().lowercase()) }
            .map { (id, bankTransactions) ->
                val newest = bankTransactions.first()
                val merchant = merchantNamed(newest.name)
                JointReview(id, merchant, merchant?.name ?: newest.name, newest.direction, bankTransactions)
            }
            .sortedByDescending { it.bankTransactions.size }, // Of equally many, the newest stays first.
        single = single.groupBy { YearMonth.from(it.date) },
    )
}

/** Those of other new names that may mean the same Merchant as [review]. Only a User can tell. */
fun Reviews.similarTo(review: JointReview): List<JointReview> =
    joint.filter { it.direction == Direction.Out && it.merchant == null && it.id != review.id && isSimilarName(it.name, review.name) }
