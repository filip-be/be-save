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
 * manage Merchants. Such a one repeats the Users' last decision about its name, so that it needs no work.
 *
 * They count as saved when that decision was made. So every phone that saves one later saves the same version, and it
 * never wins over what another User has decided since.
 */
fun Ledger.unsavedMerchants(): Ledger = paymentServices + olderMerchants()

private fun Ledger.olderMerchants(): Ledger {
    val saved = merchantNameVersions.map { it.id }.toSet()
    fun isFree(name: String) = name.isNotBlank() && nameId(name) !in saved && paymentServiceIn(name) == null

    val lastDecisions = decisionsToRepeat.filterIsInstance<Expense>()
        .filter { it.merchantId == null && isFree(nameAtTheBank(it)) }
        .groupBy { nameId(nameAtTheBank(it)) }
        .mapValues { (_, decisions) -> decisions.maxWith(latestLast) }
    // What the User made of the bank's name is a name of that Merchant too, because its Expenses have only that one.
    val corrected = lastDecisions.values.filter { isFree(it.merchant) && nameId(it.merchant) !in lastDecisions }

    return Ledger(
        merchantVersions = lastDecisions.values.map { olderMerchant(nameAtTheBank(it), it) }.toSet(),
        merchantNameVersions = (lastDecisions.values.map { olderName(nameAtTheBank(it), it) } + corrected.map { olderName(it.merchant, it) }).toSet(),
    )
}

private fun olderMerchant(bankName: String, decision: Expense) = Merchant(
    id = nameId(bankName),
    version = idFrom("merchant", decision.version),
    replaces = null,
    name = decision.merchant.ifBlank { bankName }.trim(),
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
    merchantId = nameId(nameAtTheBank(decision)),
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
