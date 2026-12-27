package io.github.filipbe.besave.banks.missingnames

import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.NameRequests
import io.github.filipbe.besave.banks.importing.Report
import io.github.filipbe.besave.banks.isImported
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import java.time.Instant
import java.time.YearMonth

/** What the bank calls those of the [account] that still wait without a name. The latest [report] has the last word. */
fun Ledger.detailsIds(account: ConnectedAccount, report: Report): Map<String, String> {
    val reported = report.transactions.filter { it.reference != null }.groupBy { it.reference }
    return toReview.values
        .filter { it.bankAccountId == account.id && it.name.isEmpty() && it.id !in account.unknownNames }
        .mapNotNull { nameless ->
            // With one reference for several payments, nobody knows which is which.
            val detailsId = reported[nameless.reference]?.singleOrNull()?.detailsId ?: account.detailsIds[nameless.id]
            detailsId?.let { nameless.id to it }
        }.toMap()
}

/** Those of [month] whose names the bank may tell when asked. */
fun Ledger.namelessIn(month: YearMonth, account: ConnectedAccount): List<BankTransaction> =
    toReview.values.filter { YearMonth.from(it.date) == month && it.name.isEmpty() && it.id in account.detailsIds }

/** After a login, the list has to be read before anything can be asked. */
val ConnectedAccount.canAskForNames get() =
    isImported && readSince != null && nameRequests in setOf(NameRequests.Welcome, NameRequests.LastTry)

val ConnectedAccount.needsLoginForNames get() = isImported && nameRequests == NameRequests.NeedLogin

/** How many names of [month] are missing in those accounts of an open connection that are [concerned]. */
fun Ledger.missingNames(month: YearMonth, connection: BankConnection, now: Instant, concerned: (ConnectedAccount) -> Boolean): Int =
    if (connection.endsAt <= now) 0 else connection.accounts.filter(concerned).sumOf { namelessIn(month, it).size }

/** The new version is the same on every phone, and counts as saved before any User's decision. */
fun BankTransaction.named(name: String): BankTransaction {
    val content = copy(version = "", replaces = version, name = name, savedAt = savedAt.plusMillis(1))
    return content.copy(version = idFrom(content))
}
