@file:UseSerializers(InstantAsText::class)

package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.banks.paymentServiceIn
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.byName
import io.github.filipbe.besave.categories.isActive
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.Version
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.splitting.shares
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
data class Merchant(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val name: String,
    /** For its next payments, or null if each of them needs a User. */
    val categoryId: String?,
    /** Its name does not say what was bought, so it has no Category. */
    val alwaysAsk: Boolean,
    /** The Merchant that this one was joined with, see [joinsAmong]. */
    val joinedTo: String?,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

/** A name of a Merchant at the banks. Each is a record of its own, so that Users who are offline can join different ones. */
@Serializable
data class MerchantName(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val name: String,
    /** Null if a User took the name out, so that it belongs to nobody. */
    val merchantId: String?,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

/** The same for every spelling that differs only in case, and on every phone. */
fun nameId(name: String) = idFrom(name.trim().lowercase())

/**
 * With whom each of the [merchants] was joined. Users who are offline can together join Merchants in a circle.
 * The join that closed it does not count, so that one of them stays.
 */
fun joinsAmong(merchants: Collection<Merchant>): Map<String, String> =
    merchants.sortedWith(latestLast).fold(emptyMap()) { joins, merchant ->
        val other = merchant.joinedTo
        if (other == null || endOf(other, joins) == merchant.id) joins else joins + (merchant.id to other)
    }

private fun endOf(id: String, joins: Map<String, String>) = generateSequence(id) { joins[it] }.last()

/** The Merchant called [id], or the one that it was joined with. */
fun Ledger.merchant(id: String): Merchant? = merchants[endOf(id, joins)]

/** Whose name [name] is at the banks, or null if BeSave does not know. */
fun Ledger.merchantNamed(name: String): Merchant? {
    val known = merchantNames[nameId(name)]
    val id = if (known != null) known.merchantId else paymentServiceIn(name)?.let(::nameId)
    return id?.let(::merchant)
}

/** Whether [name] belongs to nobody yet. */
fun Ledger.isNewName(name: String) = name.isNotBlank() && merchantNamed(name) == null

/** Whether each payment to [name], or from it, can be for something else. */
fun Ledger.alwaysAsks(name: String) = merchantNamed(name)?.alwaysAsk == true

/**
 * The Merchant of an [expense]. One from before there were Merchants has only a name, which is how the User called the
 * Merchant, and that is where [unsavedMerchants] get their ids from. It stays there whatever happens to the bank's name.
 */
fun Ledger.merchantOf(expense: Expense): Merchant? {
    val name = olderNameOf(expense)
    return expense.merchantId?.let(::merchant) ?: merchant(nameId(name)) ?: merchantNamed(name)
}

/** Whether an [expense], or a Part of it, was paid to this [merchant]. */
fun Ledger.isPaidTo(merchant: Merchant, expense: Expense) = (expense.shares + expense).any { merchantOf(it)?.id == merchant.id }

/** The Category that an Expense at the Merchant gets, or null if a User has to pick one. */
fun Ledger.usualCategoryId(merchantId: String?): String? = merchantId?.let(::merchant)?.categoryId?.takeIf(::isActive)

/** What the Users call the Merchant of an [expense] now. */
fun Ledger.merchantNameOf(expense: Expense): String {
    val name = olderNameOf(expense)
    val merchant = merchantOf(expense) ?: return name
    // An older one is called the same until a User saves it, and only the case of its name may differ.
    val isUnsaved = merchant !in merchantVersions && isSameName(merchant.name, name)
    return if (isUnsaved) name else merchant.nameFor(name)
}

/**
 * What to call a Merchant that the bank or a User called [name]. The name of a Payment Service can be a part of any
 * other. As long as no User has changed the service, the longer name says more, such as "PAYU*KINO MUZA".
 */
fun Merchant.nameFor(name: String): String = if (savedBy == BESAVE && paymentServiceIn(name) == this.name) name else this.name

/** What the User made of the bank's name, or that name itself. */
fun Ledger.olderNameOf(expense: Expense): String = expense.merchant.ifBlank { nameAtTheBank(expense) }

/** All that were not joined with another one. */
fun Ledger.sortedMerchants(): List<Merchant> =
    merchants.values.filter { it.id !in joins }.sortedWith(compareBy(byName) { it.name })

fun Ledger.merchantsIn(category: Category): List<Merchant> =
    merchants.values.filter { it.categoryId == category.id && it.id !in joins }.sortedWith(compareBy(byName) { it.name })

/** The Merchant that the Users, or else the banks, call [name]. */
fun Ledger.merchantCalled(name: String): Merchant? =
    sortedMerchants().find { isSameName(it.name, name) } ?: merchantNamed(name)

/** Those that the Users or the banks call something like [typed], the most used first. */
fun Ledger.findMerchants(typed: String): List<Merchant> {
    fun String.fits() = contains(typed.trim(), ignoreCase = true)
    val fitting = merchantNames.values.filter { it.name.fits() }.mapNotNull { merchantNamed(it.name)?.id }.toSet() + merchantCalled(typed)?.id
    val uses = expenses.values.flatMap { (it.shares + it).map { share -> merchantOf(share)?.id }.distinct() }.groupingBy { it }.eachCount()
    return sortedMerchants().filter { it.name.fits() || it.id in fitting }.sortedByDescending { uses[it.id] ?: 0 }
}

/** Whether nobody is called [name] yet. A Payment Service can be a part of it, see [nameFor]. */
fun Ledger.canAddMerchant(name: String): Boolean {
    val known = merchantCalled(name) ?: return name.isNotBlank()
    return !isSameName(known.name, name) && isSameName(known.nameFor(name), name)
}

/** The names of the [merchant] at the banks and in Orders, also those of others that were joined with it. */
fun Ledger.namesOf(merchant: Merchant): List<String> =
    (merchantNames.values.map { it.name } + bankTransactions.values.map { it.name } + orders.values.flatMap { it.sellers }.map { it.name })
        .distinctBy(::nameId)
        .filter { merchantNamed(it)?.id == merchant.id }
        .sortedWith(byName)
