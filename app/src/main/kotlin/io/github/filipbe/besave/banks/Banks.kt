package io.github.filipbe.besave.banks

import io.github.filipbe.besave.banks.importing.Import
import io.github.filipbe.besave.banks.importing.ImportFailure
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.newId
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

/** Banks allow no longer than this, whatever they say. */
private val LONGEST_CONNECTION = Duration.ofDays(180)

/** Leaves time for the request to arrive, because a bank refuses an end that is too late by a second. */
private val MARGIN = Duration.ofMinutes(1)

/** Signing out waits no longer than this for the banks. */
private val FAREWELL = 10.seconds

/** What the browser brings back from the bank: a [code], or nothing if the login did not work. */
data class BankRedirect(val state: String?, val code: String?)

/** The banks that this phone reads for its User. */
class Banks(
    private val connections: BankConnections,
    private val bank: EnableBanking,
    private val rates: NbpRates,
    /** The certificate to register with Enable Banking. */
    val certificate: () -> String,
) {
    val access get() = connections.access

    /** Call it once, before anything else. */
    fun open() = connections.open()

    fun register(applicationId: String) = connections.change { it.copy(applicationId = applicationId.trim()) }

    suspend fun available(): List<Bank> = bank.banks()

    /** Returns the page where the User logs in to the bank called [name], for the first time or to renew. */
    suspend fun startLogin(name: String, now: Instant): String {
        val longest = available().find { it.name == name }?.maximumConsentValidity?.let(Duration::ofSeconds)
        val login = PendingLogin(newId(), name, endsAt = now + minOf(longest ?: LONGEST_CONNECTION, LONGEST_CONNECTION) - MARGIN)
        val page = bank.startLogin(name, login.state, login.endsAt)
        connections.change { it.copy(login = login) }
        return page
    }

    /** The login that [redirect] answers, or null if this phone did not ask for it. */
    fun loginOf(redirect: BankRedirect) = access.login?.takeIf { it.state == redirect.state }

    /** Returns the new Bank Connection, or null if the User did not log in. */
    suspend fun finishLogin(login: PendingLogin, code: String?): BankConnection? {
        connections.change { it.copy(login = null) }
        if (code == null) return null

        val new = bank.connect(login, code)
        connections.change { it.copy(connections = it.connections.with(new)) }
        return access.connections.last()
    }

    fun startImporting(accountId: String, startsOn: LocalDate) = change(accountId) { it.copy(startsOn = startsOn) }

    fun pause(accountId: String, paused: Boolean) = change(accountId) { it.copy(paused = paused) }

    private fun change(accountId: String, change: (ConnectedAccount) -> ConnectedAccount) =
        connections.change { it.withAccount(accountId, change) }

    suspend fun import(phone: PhoneLedger, now: Instant, today: LocalDate): List<ImportFailure> =
        Import(phone, connections, bank, rates).run(now, today)

    /** Forgets the Bank Connections at once. Without a connection to the internet, they end by themselves later. */
    suspend fun disconnect() {
        val forgotten = access.connections
        connections.change { BankAccess(applicationId = it.applicationId) }
        withTimeoutOrNull(FAREWELL) {
            for (connection in forgotten) {
                try {
                    bank.disconnect(connection.sessionId)
                } catch (_: IOException) {
                    // Nobody can use it any more, because only this phone knew it.
                }
            }
        }
    }
}
