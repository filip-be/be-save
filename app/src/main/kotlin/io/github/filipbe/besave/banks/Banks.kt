package io.github.filipbe.besave.banks

import io.github.filipbe.besave.banks.importing.Import
import io.github.filipbe.besave.banks.importing.ImportFailure
import io.github.filipbe.besave.banks.missingnames.NameSearch
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.newId
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

/** Banks allow no longer than this, whatever they say. */
private val LONGEST_CONNECTION = Duration.ofDays(180)

/** Leaves time for the request to arrive, because a bank refuses an end that is too late by a second. */
private val MARGIN = Duration.ofMinutes(1)

/** Signing out waits no longer than this for the banks. */
private val FAREWELL = 10.seconds

private const val LONGEST_REASON = 200

/** What Enable Banking says when the User gave up, on its own page or on the bank's. */
private val CANCELLED = setOf("Denied data sharing consent", "Cancelled by user")

/** What the browser brings back from the bank: a [code], or an [error] if the login did not work. */
data class BankRedirect(val state: String?, val code: String?, val error: String? = null, val errorDescription: String? = null) {
    val isCancelled get() = code == null &&
        (error == null || error == "access_denied" && (errorDescription.isNullOrBlank() || errorDescription in CANCELLED))

    /** Anyone could have written it, so it becomes one short line. */
    val reason get() = (errorDescription?.takeIf { it.isNotBlank() } ?: error.orEmpty())
        .replace(Regex("""[\s\p{C}]+"""), " ").trim().take(LONGEST_REASON)
}

/** The bank or Enable Banking ended the login. The message is what they said. */
class LoginRefusedException(reason: String) : IOException(reason)

/** Banks are known by their names only, so one with a new name has to be picked again to go on with what the login [renews]. */
class BankNotListedException(val renews: String?) : IOException("The bank is not in the list")

/** The banks that this phone reads for its User. */
class Banks(
    private val connections: BankConnections,
    private val bank: EnableBanking,
    private val rates: NbpRates,
    private val publicAddress: PublicAddress,
    /** The certificate to register with Enable Banking. */
    val certificate: () -> String,
) {
    val access get() = connections.access

    /** Call it once, before anything else. */
    fun open() = connections.open()

    fun register(applicationId: String) = connections.change { it.copy(applicationId = applicationId.trim()) }

    suspend fun available(): List<Bank> = bank.banks()

    /**
     * Returns the page where the User logs in to the bank called [name], for the first time or to renew the session
     * [renews]. After it, they may want the missing names [namesOf] a month.
     */
    suspend fun startLogin(name: String, now: Instant, renews: String? = null, namesOf: YearMonth? = null): String {
        val bankToday = available().find { it.name == name } ?: throw BankNotListedException(renews)
        val longest = bankToday.maximumConsentValidity?.let(Duration::ofSeconds) ?: LONGEST_CONNECTION
        val endsAt = (now + minOf(longest, LONGEST_CONNECTION) - MARGIN).truncatedTo(ChronoUnit.SECONDS)
        val login = PendingLogin(newId(), name, endsAt, renews, namesOf?.toString())
        val page = bank.startLogin(name, login.state, login.endsAt)
        connections.change { it.copy(login = login) }
        return page
    }

    /** The login that [redirect] answers, or null if this phone did not ask for it. */
    fun loginOf(redirect: BankRedirect) = access.login?.takeIf { it.state == redirect.state }

    /** Returns the new Bank Connection, or null if the User gave up. If it fails, earlier Bank Connections stay as they are. */
    suspend fun finishLogin(login: PendingLogin, redirect: BankRedirect, now: Instant): BankConnection? {
        connections.change { it.copy(login = null) }
        if (redirect.isCancelled) return null
        val code = redirect.code ?: throw LoginRefusedException(redirect.reason)

        val new = bank.connect(login, code, now)
        connections.change { it.copy(connections = it.connections.with(new, login.renews)) }
        return access.connections.last()
    }

    fun startImporting(accountId: String) = change(accountId) { it.copy(chosen = true) }

    fun pause(accountId: String, paused: Boolean) = change(accountId) { it.copy(paused = paused) }

    private fun change(accountId: String, change: (ConnectedAccount) -> ConnectedAccount) =
        connections.change { it.withAccount(accountId, change) }

    suspend fun import(phone: PhoneLedger, now: Instant, today: LocalDate): List<ImportFailure> =
        Import(phone, connections, bank, rates, publicAddress).run(now, today)

    suspend fun getNames(phone: PhoneLedger, month: YearMonth, now: Instant): BankProblem? =
        NameSearch(phone, connections, bank, publicAddress).run(month, now)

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
