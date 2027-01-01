package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.splitting.isDivided
import java.time.Instant

/** Who an Expense was paid to, in a form that a User has filled in. */
class Payee(
    /** What the bank or an Order calls them. Empty if a User typed the Expense in, or if nobody says. */
    val bankName: String,
    /** What the User picked, or typed in to add a new one. */
    val typed: String,
    /** Null if it is a new one. */
    val merchant: Merchant?,
    /** Whether the decision can say something about [bankName], and not only about [merchant]. */
    val teachesName: Boolean,
    /** Whether [bankName] belongs to [merchant] from now on, unless the decision is for only one Expense. */
    val getsName: Boolean,
    /** The User picked the known [merchant] for a new [bankName], and not for a single payment, so that it belongs there in any case. */
    val isAgreed: Boolean,
    /** The Merchant that would lose [bankName], or null if it belongs to nobody. */
    val takesFrom: Merchant?,
)

/**
 * Reads the [expense] that is to replace [before], which is null for a new one that a User typed in. It already has the
 * id of its Merchant if the User picked a known one, and only a name if they added it. And it is already for only this one
 * if the User decided it separately from the others that wait with the same name. If several share the payment, [name] is
 * the one that it is about.
 */
fun Ledger.payeeOf(expense: Expense, before: Dated?, name: String? = null): Payee {
    val bankName = (name ?: bankTransactions[before?.id]?.let(::nameOf)).orEmpty().trim()
    val owner = merchantNamed(bankName)
    val earlier = if (before is Expense) merchantOf(before) else owner
    val typed = expense.merchant.ifBlank { bankName }.trim()
    val merchant = expense.merchantId?.let(::merchant) ?: when {
        expense.merchant.isBlank() -> owner
        // BeSave does not join a new name by itself, not even with a Merchant that is called the same.
        owner == null && isSameName(typed, bankName) -> null
        else -> merchantCalled(typed)
    }

    // A new name is decided in its Review. A later edit of one Expense does not make up for it.
    val teachesName = bankName.isEmpty() || !alwaysAsks(bankName) && (owner != null || before !is Expense)
    val isOther = merchant == null || merchant.id != owner?.id && (before !is Expense || merchant.id != earlier?.id)
    val getsName = bankName.isNotEmpty() && teachesName && isOther
    // After only this one, what was an Own Transfer is still one the next time.
    val isAgreed = getsName && owner == null && merchant != null && expense.merchantId != null && before !is OwnTransfer && !expense.onlyThis
    return Payee(bankName, typed, merchant, teachesName, getsName, isAgreed, takesFrom = owner.takeIf { getsName })
}

/**
 * The [expense] at its Merchant, and what else has to be saved. If it is [onlyThis] one, a Merchant that BeSave knows
 * keeps its Category, and gets the bank's name only if [Payee.isAgreed]. One that the User added is new to it.
 */
fun Ledger.payTo(payee: Payee, expense: Expense, onlyThis: Boolean, user: String, now: Instant): Pair<Expense, Ledger> {
    val nothingNew = Pair(expense.copy(merchant = payee.typed, merchantId = null), Ledger())
    if (payee.typed.isEmpty()) return nothingNew
    // One from before there were Merchants is saved as it was, so that the next payments still go there after only this one.
    val kept = payee.takesFrom?.takeIf { onlyThis }?.let(::saved) ?: Ledger()
    val names = listOfNotNull(payee.bankName.takeIf { payee.getsName && !onlyThis }, payee.typed)

    if (payee.merchant == null) {
        val isUndecided = (onlyThis || !payee.teachesName) && (payee.bankName.isEmpty() || isSameName(payee.typed, payee.bankName))
        // What is divided does not say what the next payment is for.
        if (isUndecided || expense.isDivided) return nothingNew.first to kept
        // The first name gives a Merchant its id. A name that belonged to another one is not where this one began.
        val firstNames = if (payee.takesFrom != null) names.reversed() else names
        val added = addMerchant(firstNames, payee.typed, expense.categoryId, user, now)
        return expense.copy(merchant = payee.typed, merchantId = added.merchantVersions.single().id) to added + kept
    }

    val merchant = payee.merchant
    val name = merchant.nameFor(payee.typed)
    // A Payment Service that nobody has changed is found by the longer name, until a User takes that out.
    if (merchant.savedBy == BESAVE && name == payee.typed && !payee.getsName) return nothingNew
    val getsCategory = !onlyThis && !merchant.alwaysAsk && merchant.categoryId != expense.categoryId
    val changes = kept + saved(merchant) +
        (if (payee.isAgreed || payee.getsName && !onlyThis) giveName(payee.bankName, merchant.id, user, now) else Ledger()) +
        (if (getsCategory) editMerchant(merchant, merchant.name, expense.categoryId, alwaysAsk = false, user, now) else Ledger())
    return expense.copy(merchant = name, merchantId = merchant.id) to changes
}
