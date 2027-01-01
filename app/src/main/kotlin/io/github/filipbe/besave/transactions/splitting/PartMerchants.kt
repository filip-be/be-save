package io.github.filipbe.besave.transactions.splitting

import io.github.filipbe.besave.banks.reviewing.isAtSameMerchant
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.Payee
import io.github.filipbe.besave.merchants.merchantNameOf
import io.github.filipbe.besave.merchants.payTo
import io.github.filipbe.besave.merchants.payeeOf
import io.github.filipbe.besave.orders.sellerOfPart
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Part
import java.time.Instant

/** What the own Merchant of a [part] is called now, or empty if it has none. */
fun Ledger.ownMerchantName(expense: Expense, part: Part) =
    if (part.merchant.isBlank()) "" else merchantNameOf(expense.shareOf(part))

/** This [part] of the [expense] in the version [before], or null if the User has changed who got it or what for. */
private fun Ledger.unchanged(before: Dated?, expense: Expense, part: Part): Part? {
    val earlier = (before as? Expense)?.parts?.find { it.id == part.id } ?: return null
    // To go along with the whole Expense is something else than to have the same Merchant of its own.
    val isOwnAsBefore = earlier.merchant.isBlank() == part.merchant.isBlank()
    return earlier.takeIf { it.categoryId == part.categoryId && isOwnAsBefore && isAtSameMerchant(before.shareOf(it), expense.shareOf(part)) }
}

/** Who gets this [part] of its own, or null if it goes to the Merchant of the whole [expense]. */
private fun Ledger.payeeOf(before: Dated?, expense: Expense, part: Part): Payee? {
    if (part.merchant.isBlank()) return null
    val seller = sellerOfPart(before?.id, part.id)
    // As long as it went along with the whole Expense, it said nothing about its seller.
    val earlier = (before as? Expense)?.parts?.find { it.id == part.id }?.let { before.shareOf(it.copy(merchant = it.merchant.ifBlank { seller })) }
    return payeeOf(expense.shareOf(part), earlier, name = seller)
}

/** What a [part], which replaces something in [before], would change about the next payments. */
data class PartSurprise(
    /** Who the next payments are from: the known Merchant, or a seller that belonged to another one until now. */
    val name: String,
    /** Where the money of that seller goes from now on, if that is another Merchant. */
    val merchant: String?,
)

/** Null if the next payments stay as they are, or if there were none before. */
fun Ledger.surpriseIn(before: Dated?, expense: Expense, part: Part): PartSurprise? {
    if (unchanged(before, expense, part) != null) return null
    val payee = payeeOf(before, expense, part) ?: return null
    val usual = payee.merchant?.categoryId
    return when {
        payee.takesFrom != null -> PartSurprise(payee.bankName, payee.typed)
        usual != null && usual != part.categoryId -> PartSurprise(payee.merchant.name, merchant = null)
        else -> null
    }
}

/** The Merchant that this [part] has of its own, or null if it has none or a new one. */
fun Ledger.merchantOf(before: Dated?, expense: Expense, part: Part): Merchant? = payeeOf(before, expense, part)?.merchant

/**
 * The divided [expense] with each Part at its Merchant, and what else has to be saved. A new Merchant gets the Category
 * of its Part. One that BeSave knows keeps its own, unless the User said that the Part, by its id, goes [fromNowOn].
 */
fun Ledger.payParts(before: Dated?, expense: Expense, fromNowOn: Set<String>, user: String, now: Instant): Pair<Expense, Ledger> {
    var taught = Ledger()
    val parts = expense.parts.map { part ->
        val known = this + taught // Two Parts can have the same new Merchant.
        val unchanged = known.unchanged(before, expense, part)
        if (unchanged != null) return@map part.copy(merchant = unchanged.merchant, merchantId = unchanged.merchantId)
        val payee = known.payeeOf(before, expense, part) ?: return@map part
        val onlyThis = known.surpriseIn(before, expense, part) != null && part.id !in fromNowOn
        val (paid, merchants) = known.payTo(payee, expense.shareOf(part), onlyThis, user, now)
        taught += merchants
        part.copy(merchant = paid.merchant, merchantId = paid.merchantId)
    }
    return expense.copy(parts = parts) to taught
}
