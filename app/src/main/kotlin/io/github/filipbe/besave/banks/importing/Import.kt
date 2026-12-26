package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NbpRates
import io.github.filipbe.besave.banks.SessionEndedException
import io.github.filipbe.besave.banks.isImported
import io.github.filipbe.besave.banks.withAccount
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.transactions.PLN
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate

/** Banks may book late or change what they have reported, so each import looks at some days again. */
private const val DAYS_AGAIN = 14L

/** Why nothing came from one of the [bank]'s accounts. */
data class ImportFailure(val bank: String, val problem: String)

/** Adds what is new at the banks to the Ledger on the phone. A bank that fails does not stop the others. */
class Import(
    private val phone: PhoneLedger,
    private val connections: BankConnections,
    private val bank: EnableBanking,
    private val rates: NbpRates,
) {
    suspend fun run(now: Instant, today: LocalDate): List<ImportFailure> {
        val failures = connections.access.connections
            .filter { it.endsAt > now }
            .mapNotNull { importFrom(it, now, today) }
        connections.change { it.copy(importedAt = now) }
        return failures
    }

    private suspend fun importFrom(connection: BankConnection, now: Instant, today: LocalDate): ImportFailure? {
        var failure: ImportFailure? = null
        for (account in connection.accounts.filter { it.isImported }) {
            try {
                importFrom(account, today)
            } catch (_: SessionEndedException) {
                endNow(connection, now)
                return null // The User is asked to log in again instead.
            } catch (e: IOException) {
                failure = ImportFailure(connection.bank, e.message.orEmpty())
            }
        }
        return failure
    }

    private suspend fun importFrom(account: ConnectedAccount, today: LocalDate) {
        val startsOn = account.startsOn!!
        val from = maxOf(startsOn, account.importedOn?.minusDays(DAYS_AGAIN) ?: startsOn)
        val reported = account.uids.flatMap { bank.transactions(it, from, today) }

        val stored = phone.ledger.bankTransactions.values.filter { it.bankAccountId == account.id }
        val new = newBankTransactions(stored, reported, startsOn)
        val rates = ratesFor(new)
        val bankTransactions = toBankTransactions(new, account.id, stored.map { it.id }.toSet()) { it.amountInPLN(rates) }

        phone.add(ledgerWith(bankTransactions + bankTransactions.mapNotNull(phone.ledger::recognise)))
        connections.change { access -> access.withAccount(account.id) { it.copy(importedOn = today) } }
    }

    private suspend fun ratesFor(new: List<Reported>): Map<Pair<LocalDate, String>, BigDecimal?> = new
        .filter { it.currency != PLN }
        .map { it.paidOn to it.currency }
        .distinct()
        .associateWith { (day, currency) -> rates.rateBefore(day, currency) }

    private fun endNow(connection: BankConnection, now: Instant) = connections.change { access ->
        access.copy(connections = access.connections.map { if (it.sessionId == connection.sessionId) it.copy(endsAt = now) else it })
    }
}

/** Null if there is no rate, or if too little is left of it to be an amount in PLN. */
private fun Reported.amountInPLN(rates: Map<Pair<LocalDate, String>, BigDecimal?>): BigDecimal? {
    if (currency == PLN) return amount
    val rate = rates[paidOn to currency] ?: return null
    return (amount * rate).setScale(2, RoundingMode.HALF_UP).takeIf { it.signum() > 0 }
}
