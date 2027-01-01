package io.github.filipbe.besave.transactions.splitting

import io.github.filipbe.besave.banks.reviewing.isAtSameMerchant
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.merchantNameOf
import io.github.filipbe.besave.merchants.payTo
import io.github.filipbe.besave.merchants.payeeOf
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

/** The Merchant that this [part] has of its own, or null if it has none or a new one. */
private fun Ledger.merchantOf(expense: Expense, part: Part): Merchant? =
    if (part.merchant.isBlank()) null else payeeOf(expense.shareOf(part), before = null).merchant

/** A Merchant whose next payments get another Category than this [part], which replaces something in [before]. */
fun Ledger.surprisedBy(before: Dated?, expense: Expense, part: Part): Merchant? =
    if (unchanged(before, expense, part) != null) null else merchantOf(expense, part)?.takeIf { it.categoryId != null && it.categoryId != part.categoryId }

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
        if (part.merchant.isBlank()) return@map part
        val onlyThis = known.surprisedBy(before, expense, part) != null && part.id !in fromNowOn
        val share = expense.shareOf(part)
        val (paid, merchants) = known.payTo(known.payeeOf(share, before = null), share, onlyThis, user, now)
        taught += merchants
        part.copy(merchant = paid.merchant, merchantId = paid.merchantId)
    }
    return expense.copy(parts = parts) to taught
}
