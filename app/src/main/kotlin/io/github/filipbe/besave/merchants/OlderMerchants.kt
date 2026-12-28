package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.banks.PAYMENT_SERVICES
import io.github.filipbe.besave.banks.importing.nameAtTheBank
import io.github.filipbe.besave.banks.paymentServiceIn
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.transactions.Expense
import java.time.Instant

/**
 * The Merchants that nobody has saved yet: the Payment Services that BeSave knows, and those from before Users could
 * manage Merchants. Those are what the Users called them, so several names at the bank that a User corrected to one are
 * one Merchant. Each repeats the Users' last decision about it, so that it needs no work.
 *
 * They count as saved when that decision was made. So every phone that saves one later saves the same version, and it
 * never wins over what another User has decided since.
 */
fun Ledger.unsavedMerchants(): Ledger = paymentServices + olderMerchants()

private fun Ledger.olderMerchants(): Ledger {
    val savedMerchants = merchantVersions.map { it.id }.toSet()
    val savedNames = merchantNameVersions.map { it.id }.toSet()
    val decisions = decisionsToRepeat.filterIsInstance<Expense>().filter {
        it.merchantId == null && olderNameOf(it).isNotBlank() &&
            paymentServiceIn(nameAtTheBank(it)) == null && paymentServiceIn(olderNameOf(it)) == null
    }
    fun lastBy(name: (Expense) -> String) = decisions.filter { name(it).isNotBlank() }
        .groupBy { nameId(name(it)) }
        .mapValues { (_, about) -> about.maxWith(latestLast) }

    val merchants = lastBy(::olderNameOf)
    // A name that the bank sends goes where its last payment went, and any other to the Merchant called so.
    val names = merchants.mapValues { (_, decision) -> olderName(olderNameOf(decision), decision) } +
        lastBy(::nameAtTheBank).mapValues { (_, decision) -> olderName(nameAtTheBank(decision), decision) }
    return Ledger(
        merchantVersions = (merchants - savedMerchants).map { (id, decision) -> olderMerchant(id, decision) }.toSet(),
        merchantNameVersions = (names - savedNames).values.toSet(),
    )
}

private fun Ledger.olderMerchant(id: String, decision: Expense) = Merchant(
    id = id,
    version = idFrom("merchant", decision.version),
    replaces = null,
    name = olderNameOf(decision).trim(),
    categoryId = decision.categoryId,
    alwaysAsk = false,
    joinedTo = null,
    savedBy = decision.savedBy,
    savedAt = decision.savedAt,
)

private fun Ledger.olderName(name: String, decision: Expense) = MerchantName(
    id = nameId(name),
    version = idFrom("name", decision.version, name),
    replaces = null,
    name = name.trim(),
    merchantId = nameId(olderNameOf(decision)),
    savedBy = decision.savedBy,
    savedAt = decision.savedAt,
)

/** "Always ask me" is on from the start for them. */
private val paymentServices = PAYMENT_SERVICES.values.distinct().let { names ->
    Ledger(
        merchantVersions = names.map {
            Merchant(nameId(it), idFrom("merchant", it), null, it, categoryId = null, alwaysAsk = true, joinedTo = null, BESAVE, Instant.EPOCH)
        }.toSet(),
        merchantNameVersions = names.map { MerchantName(nameId(it), idFrom("name", it), null, it, nameId(it), BESAVE, Instant.EPOCH) }.toSet(),
    )
}
