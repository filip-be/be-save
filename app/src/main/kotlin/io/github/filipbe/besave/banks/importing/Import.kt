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
import io.github.filipbe.besave.banks.isSoonAfterLogin
import io.github.filipbe.besave.banks.missingnames.detailsIds
import io.github.filipbe.besave.banks.withAccount
import io.github.filipbe.besave.banks.withEnded
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.settings.triallog.Work
import io.github.filipbe.besave.transactions.PLN
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate

/** Banks may book late, so each import looks at some days again. */
private const val DAYS_AGAIN = 14L

/** Banks may move a payment to another day. Reading further back tells whether it is still where it was. */
private const val DAYS_MOVED = 14L

/** Most banks open no more than this without another login. */
private const val DAYS_ALWAYS_OPEN = 89L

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
                TrialLog.timed(Work.ReadAccount) { importFrom(account, connection.isSoonAfterLogin(now), now, today, userAddress) }
            } catch (_: SessionEndedException) {
                connections.change { it.withEnded(connection.sessionId, now) }
                return null // The User is asked to log in again instead.
            } catch (e: IOException) {
                failure = ImportFailure(connection.bank, e)
            }
        }
        return failure
    }

    private suspend fun importFrom(account: ConnectedAccount, isSoonAfterLogin: Boolean, now: Instant, today: LocalDate, userAddress: String?) {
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

        phone.change { ledger -> ledgerWith(bankTransactions + ledger.withKindsOfShops(account.id, report.transactions)) }
        // Without a new date of the last import, the next one looks at the same days again.
        if (report.hasUndated) throw UndatedException()
        // Later, some banks leave them out without an error.
        val isTooLate = since < today.minusDays(DAYS_ALWAYS_OPEN) && !isSoonAfterLogin
        val mayLackOlder = isTooLate || account.mayLackOlder && !readsAll
        connections.change { access ->
            access.withAccount(account.id) {
                it.copy(
                    importedOn = today,
                    readSince = startsOn,
                    mayLackOlder = mayLackOlder,
                    detailsIds = phone.ledger.detailsIds(it, report),
                    hasKindsOfShops = it.hasKindsOfShops || readsAll,
                )
            }
        }
        if (!account.hasKindsOfShops && !readsAll) readKindsOfShops(account, startsOn, today, userAddress)
    }

    /**
     * Reads everything again for the kinds of shops, which BeSave did not keep at first. The import itself has worked,
     * so if this does not, BeSave says nothing and tries again with the next one.
     */
    private suspend fun readKindsOfShops(account: ConnectedAccount, startsOn: LocalDate, today: LocalDate, userAddress: String?) {
        val report = try {
            bank.transactions(account.uid, startsOn, mayBeTooLongAgo = startsOn < today.minusDays(DAYS_ALWAYS_OPEN), userAddress)
        } catch (e: SessionEndedException) {
            throw e
        } catch (_: IOException) {
            return
        }
        phone.change { ledger -> ledgerWith(ledger.withKindsOfShops(account.id, report.transactions)) }
        connections.change { access -> access.withAccount(account.id) { it.copy(hasKindsOfShops = true) } }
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
