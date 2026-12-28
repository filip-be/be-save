package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.categories.NameProblem
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.Version
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import java.time.Instant
import java.time.temporal.ChronoUnit

/** What is wrong with the new [name] of the [renamed] one. Several older ones may already share a name, and can keep it. */
fun Ledger.merchantNameProblem(name: String, renamed: Merchant): NameProblem? = when {
    name.isBlank() -> NameProblem.Missing
    isSameName(name, renamed.name) -> null
    else -> sortedMerchants().find { it.id != renamed.id && isSameName(it.name, name) }?.let { NameProblem.Taken(it.name, group = null) }
}

// Each function returns the new versions, to be added to the Ledger.

/** The [merchant] as it is, which is new to the Ledger only if nobody has saved it yet, see [unsavedMerchants]. */
fun Ledger.saved(merchant: Merchant) = Ledger(
    merchantVersions = setOf(merchant),
    merchantNameVersions = merchantNames.values.filter { it.merchantId == merchant.id }.toSet(),
)

fun Ledger.editMerchant(merchant: Merchant, name: String, categoryId: String?, alwaysAsk: Boolean, user: String, now: Instant) =
    // An earlier join is still there if it closed a circle, and does not count.
    saveMerchant(merchant.copy(name = name.trim(), categoryId = categoryId.takeUnless { alwaysAsk }, alwaysAsk = alwaysAsk, joinedTo = null), user, now)

/** From now on, [merchant] is [other]. Its names and Expenses stay as they are, and lead there. */
fun Ledger.joinMerchants(merchant: Merchant, other: Merchant, user: String, now: Instant) =
    saved(other) + saveMerchant(merchant.copy(joinedTo = other.id), user, now)

/** Afterwards, [name] belongs to nobody, and what is known about it does not count any more. */
fun Ledger.takeNameOut(name: String, user: String, now: Instant) =
    (merchantNamed(name)?.let(::saved) ?: Ledger()) + giveName(name, merchantId = null, user, now)

fun Ledger.giveName(name: String, merchantId: String?, user: String, now: Instant): Ledger {
    val before = merchantNames[nameId(name)]
    return Ledger(
        merchantNameVersions = setOf(
            MerchantName(nameId(name), newId(), before?.version, name.trim(), merchantId, user, savedAfter(before, now))
        )
    )
}

/** The first of [names] gives it its id. */
fun Ledger.addMerchant(names: List<String>, name: String, categoryId: String, user: String, now: Instant): Ledger {
    val merchant = Merchant(
        id = freeId(names.first()),
        version = newId(),
        replaces = null,
        name = name.trim(),
        categoryId = categoryId,
        alwaysAsk = false,
        joinedTo = null,
        savedBy = user,
        savedAt = savedAfter(null, now),
    )
    return names.distinctBy(::nameId).fold(Ledger(merchantVersions = setOf(merchant))) { all, each -> all + giveName(each, merchant.id, user, now) }
}

/** Another Merchant has the id of a name that was taken out of it. The next one is still the same on every phone. */
private fun Ledger.freeId(name: String): String =
    generateSequence(1) { it + 1 }.map { if (it == 1) nameId(name) else idFrom(nameId(name), it) }.first { it !in merchants }

private fun Ledger.saveMerchant(edited: Merchant, user: String, now: Instant): Ledger {
    val before = merchants.getValue(edited.id)
    val after = edited.copy(version = newId(), replaces = edited.version, savedBy = user, savedAt = savedAfter(before, now))
    return saved(before) + Ledger(merchantVersions = setOf(after))
}

private fun savedAfter(before: Version?, now: Instant) =
    if (before == null) now.truncatedTo(ChronoUnit.MILLIS) else listOf(before).nextSavedAt(before.id, now)
