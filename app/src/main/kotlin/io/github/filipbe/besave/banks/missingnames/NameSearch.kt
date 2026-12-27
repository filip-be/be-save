package io.github.filipbe.besave.banks.missingnames

import io.github.filipbe.besave.banks.BANK_REFUSED
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankException
import io.github.filipbe.besave.banks.BankProblem
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NameRequests
import io.github.filipbe.besave.banks.PublicAddress
import io.github.filipbe.besave.banks.SessionEndedException
import io.github.filipbe.besave.banks.UNKNOWN_TRANSACTION
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.isSoonAfterLogin
import io.github.filipbe.besave.banks.withAccount
import io.github.filipbe.besave.banks.withEnded
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import java.io.IOException
import java.time.Instant
import java.time.YearMonth

/** Asks the banks for the names that they left out, and saves each one as it arrives. */
class NameSearch(
    private val phone: PhoneLedger,
    private val connections: BankConnections,
    private val bank: EnableBanking,
    private val publicAddress: PublicAddress,
) {
    /** Returns the first problem. A bank that has one does not stop the others. */
    suspend fun run(month: YearMonth, now: Instant): BankProblem? {
        val userAddress = publicAddress.find()
        return connections.access.connections
            .filter { it.endsAt > now }
            .mapNotNull { ask(it, month, now, userAddress) }
            .firstOrNull()
    }

    private suspend fun ask(connection: BankConnection, month: YearMonth, now: Instant, userAddress: String?): BankProblem? {
        val isSoonAfterLogin = connection.isSoonAfterLogin(now)
        for (account in connection.accounts.filter { it.canAskForNames }) {
            try {
                ask(account, month, userAddress, isSoonAfterLogin)
            } catch (_: SessionEndedException) {
                connections.change { it.withEnded(connection.sessionId, now) }
                return null // The User is asked to log in again instead.
            } catch (e: IOException) {
                val isRefusal = e is BankException && e.error in setOf(BANK_REFUSED, UNKNOWN_TRANSACTION)
                if (!isRefusal) return BankProblem.NamesNotFound(connection.bank, e)

                // Not from [account], because the bank may have told some names since.
                val isFinal = isSoonAfterLogin && connections.access.connections.flatMap { it.accounts }
                    .any { it.id == account.id && it.nameRequests == NameRequests.LastTry }
                change(account) { it.copy(nameRequests = if (isFinal) NameRequests.Refused else NameRequests.NeedLogin) }
                return BankProblem.NamesRefused(connection.bank, isFinal)
            }
        }
        return null
    }

    private suspend fun ask(account: ConnectedAccount, month: YearMonth, userAddress: String?, isSoonAfterLogin: Boolean) {
        // The ids are new then too, so another login would not help with a payment that the bank cannot find.
        val isLastTry = isSoonAfterLogin && account.nameRequests == NameRequests.LastTry
        for (bankTransaction in phone.ledger.namelessIn(month, account)) {
            val name = nameOf(bankTransaction, account, userAddress, isLastTry)
            if (name != null) {
                val named = bankTransaction.named(name)
                phone.add(ledgerWith(listOfNotNull(named, phone.ledger.recognise(named))))
            }
            change(account) {
                it.copy(
                    detailsIds = it.detailsIds - bankTransaction.id,
                    unknownNames = if (name == null) it.unknownNames + bankTransaction.id else it.unknownNames,
                    nameRequests = NameRequests.Welcome,
                )
            }
        }
    }

    /** Null if the bank does not know it either. */
    private suspend fun nameOf(bankTransaction: BankTransaction, account: ConnectedAccount, userAddress: String?, isLastTry: Boolean): String? = try {
        bank.nameOf(account.detailsIds.getValue(bankTransaction.id), account.uid, bankTransaction.direction, userAddress)
    } catch (e: BankException) {
        if (e.error != UNKNOWN_TRANSACTION || !isLastTry) throw e
        null
    }

    private fun change(account: ConnectedAccount, change: (ConnectedAccount) -> ConnectedAccount) =
        connections.change { it.withAccount(account.id, change) }
}
