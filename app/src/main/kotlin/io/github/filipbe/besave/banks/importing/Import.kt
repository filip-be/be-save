package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NbpRates
import io.github.filipbe.besave.banks.PublicAddress
import io.github.filipbe.besave.banks.SessionEndedException
import io.github.filipbe.besave.banks.hasImports
import io.github.filipbe.besave.banks.isImported
import io.github.filipbe.besave.banks.missingnames.detailsIds
import io.github.filipbe.besave.banks.withAccount
import io.github.filipbe.besave.banks.withEnded
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.transactions.PLN
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Banks may book late, so each import looks at some days again. */
private const val DAYS_AGAIN = 14L

/** Banks may move a payment to another day. Reading further back tells whether it is still where it was. */
private const val DAYS_MOVED = 14L

/** Most banks open no more than this without another login. */
private const val DAYS_ALWAYS_OPEN = 89L

/** Some banks show older payments only this soon after a login, and then leave them out without an error. */
private val SOON_AFTER_LOGIN = Duration.ofHours(1)

/** What went wrong with one of the [bank]'s accounts. */
data class ImportFailure(val bank: String, val reason: IOException)

/** Everything else was imported. */
class UndatedException : IOException("The bank reported a payment without a day")

/** Adds what is new at the banks to the Ledger on the phone. A bank that fails does not stop the others. */
class Import(
    private val phone: PhoneLedger,
    private val connections: BankConnections,
    private val bank: EnableBanking,
    private val rates: NbpRates,
    private val publicAddress: PublicAddress,
) {
    suspend fun run(now: Instant, today: LocalDate): List<ImportFailure> {
        val userAddress = if (connections.access.hasImports(now)) publicAddress.find() else null
        val failures = connections.access.connections
            .filter { it.endsAt > now }
            .mapNotNull { importFrom(it, now, today, userAddress) }
        connections.change { it.copy(importedAt = now) }
        return failures
    }

    private suspend fun importFrom(connection: BankConnection, now: Instant, today: LocalDate, userAddress: String?): ImportFailure? {
        var failure: ImportFailure? = null
        for (account in connection.accounts.filter { it.isImported }) {
            try {
                importFrom(account, connection.loggedInAt, now, today, userAddress)
            } catch (_: SessionEndedException) {
                connections.change { it.withEnded(connection.sessionId, now) }
                return null // The User is asked to log in again instead.
            } catch (e: IOException) {
                failure = ImportFailure(connection.bank, e)
            }
        }
        return failure
    }

    private suspend fun importFrom(account: ConnectedAccount, loggedInAt: Instant, now: Instant, today: LocalDate, userAddress: String?) {
        val startsOn = phone.ledger.startingDate?.day ?: return
        val readsAll = account.readSince == null || startsOn < account.readSince
        // The phone's clock may have been ahead.
        val lastImport = account.importedOn?.takeUnless { readsAll }?.coerceAtMost(today)
        val since = maxOf(startsOn, lastImport?.minusDays(DAYS_AGAIN) ?: startsOn)
        // Enable Banking refuses a day that is still to come in UTC, and this one never is.
        val from = since.minusDays(DAYS_MOVED)
        val mayBeTooLongAgo = lastImport == null || from < today.minusDays(DAYS_ALWAYS_OPEN)
        val report = bank.transactions(account.uid, from, mayBeTooLongAgo, userAddress)

        val stored = phone.ledger.bankTransactions.values.filter { it.bankAccountId == account.id }
        val new = newBankTransactions(stored, report, since)
        val rates = ratesFor(new, now)
        val bankTransactions = toBankTransactions(new, account.id, stored.map { it.id }.toSet()) { it.amountInPLN(rates) }

        phone.add(ledgerWith(bankTransactions + bankTransactions.mapNotNull(phone.ledger::recognise)))
        // Without a new date of the last import, the next one looks at the same days again.
        if (report.hasUndated) throw UndatedException()
        val isTooLate = since < today.minusDays(DAYS_ALWAYS_OPEN) && now > loggedInAt + SOON_AFTER_LOGIN
        val mayLackOlder = isTooLate || account.mayLackOlder && !readsAll
        connections.change { access ->
            access.withAccount(account.id) {
                it.copy(
                    importedOn = today,
                    readSince = startsOn,
                    mayLackOlder = mayLackOlder,
                    detailsIds = phone.ledger.detailsIds(it, report),
                )
            }
        }
    }

    private suspend fun ratesFor(new: List<Reported>, now: Instant): Map<Pair<LocalDate, String>, BigDecimal?> = new
        .filter { it.currency != PLN }
        .map { it.paidOn to it.currency }
        .distinct()
        .associateWith { (day, currency) -> rates.rateBefore(day, currency, now) }
}

/** Null if there is no rate, or if too little is left of it to be an amount in PLN. */
private fun Reported.amountInPLN(rates: Map<Pair<LocalDate, String>, BigDecimal?>): BigDecimal? {
    if (currency == PLN) return amount
    val rate = rates[paidOn to currency] ?: return null
    return (amount * rate).setScale(2, RoundingMode.HALF_UP).takeIf { it.signum() > 0 }
}
