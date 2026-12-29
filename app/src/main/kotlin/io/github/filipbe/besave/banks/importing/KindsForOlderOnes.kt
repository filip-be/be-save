package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.transactions.Transaction
import java.time.temporal.ChronoUnit

/**
 * New versions of those Bank Transactions of a Bank Account that have no kind of shop, where [reported] leaves no doubt
 * about it. They decide nothing, so whatever was made of a Bank Transaction before has to go on counting.
 */
fun Ledger.withKindsOfShops(bankAccountId: String, reported: List<Reported>): List<BankTransaction> {
    val byDay = reported.groupBy { it.bookedOn }
    val decisions = datedVersions.filterIsInstance<Transaction>().groupBy { it.id }
    return bankTransactions.values
        .filter { it.bankAccountId == bankAccountId && it.merchantCategoryCode == null && !it.dismissed }
        .mapNotNull { old ->
            val codes = byDay[old.bookedOn].orEmpty().filter(old::isSurely).map { it.merchantCategoryCode }.distinct()
            codes.singleOrNull()?.let(old::withKindOfShop)?.takeUnless { new ->
                decisions[old.id].orEmpty().any { it.savedAt in old.savedAt..new.savedAt }
            }
        }
}

/** A bank may use one reference for several payments, so the names must not say something else. */
private fun BankTransaction.isSurely(new: Reported) = isLike(new) &&
    (isSameName(name, new.name) || hasReferenceOf(new) && (name.isEmpty() || new.name.isEmpty()))

/**
 * The same version on every phone. It counts as saved right after the one that it replaces, and before what BeSave makes
 * of that by itself, which is a millisecond later.
 */
private fun BankTransaction.withKindOfShop(code: String): BankTransaction {
    val content = copy(version = "", replaces = version, merchantCategoryCode = code, savedAt = savedAt.plus(1, ChronoUnit.MICROS))
    return content.copy(version = idFrom(content))
}
