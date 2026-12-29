@file:UseSerializers(InstantAsText::class, LocalDateAsText::class)

package io.github.filipbe.besave.banks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.ledger.replace
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json

private val IMPORT_EVERY = Duration.ofHours(6)
private val RENEW_BEFORE = Duration.ofDays(7)

/** Some banks show older payments, or tell more about them, only this soon after a login. */
private val SOON_AFTER_LOGIN = Duration.ofHours(1)

/** What this phone needs to reach its User's banks. */
@Serializable
data class BankAccess(
    /** What Enable Banking calls the User's application, or null until they register it. */
    val applicationId: String? = null,
    val login: PendingLogin? = null,
    val connections: List<BankConnection> = emptyList(),
    val importedAt: Instant? = null,
)

/** A login that the User has begun in the browser. Only an answer with the same [state] belongs to it. */
@Serializable
data class PendingLogin(
    val state: String,
    val bank: String,
    val endsAt: Instant,
    /** The session of the Bank Connection to renew, or null for a new one. */
    val renews: String? = null,
    /** The month, such as 2026-11, whose missing names the User wants after it. */
    val namesOf: String? = null,
)

@Serializable
data class BankConnection(
    val bank: String,
    val sessionId: String,
    val loggedInAt: Instant,
    val endsAt: Instant,
    val accounts: List<ConnectedAccount>,
    /** Whether the User has renewed it, and the bank did not return the accounts that are still here. */
    val isLeftBehind: Boolean = false,
)

@Serializable
data class ConnectedAccount(
    /** The id of its Bank Account. */
    val id: String,
    /** What Enable Banking calls it in this session. */
    val uid: String,
    /** Null if the bank does not say. */
    val currency: String? = null,
    /** The bank's own name for it. */
    val name: String,
    val number: String?,
    /** Whether the User wants to import from it. */
    val chosen: Boolean = false,
    val paused: Boolean = false,
    /** The day of the last import that worked. */
    val importedOn: LocalDate? = null,
    /** The Starting Date of that import. Everything since then has been read. */
    val readSince: LocalDate? = null,
    /** Whether the login was too long ago for the bank to show payments that old, which it does not say. */
    val mayLackOlder: Boolean = false,
    /** What the bank calls those Bank Transactions without a name that it may tell more about, by their ids. */
    val detailsIds: Map<String, String> = emptyMap(),
    /** The ids of those Bank Transactions whose names the bank does not know either. */
    val unknownNames: Set<String> = emptySet(),
    val nameRequests: NameRequests = NameRequests.Welcome,
    /** Whether everything was read since BeSave keeps the kinds of shops, see [BankTransaction.merchantCategoryCode]. */
    val hasKindsOfShops: Boolean = false,
)

/** How the bank reacts when BeSave asks about single payments. */
enum class NameRequests {
    Welcome,

    /** The bank refused, and a new login may help. */
    NeedLogin,

    /** The User has logged in since. A refusal soon after that is final. */
    LastTry,
    Refused,
}

val ConnectedAccount.isImported get() = chosen && !paused

fun BankConnection.isSoonAfterLogin(now: Instant) = now <= loggedInAt + SOON_AFTER_LOGIN

/** Whether the User has to log in again soon, so that imports go on. */
fun BankConnection.needsRenewal(now: Instant) = endsAt < now + RENEW_BEFORE && accounts.any { it.isImported }

fun BankAccess.isImportDue(now: Instant): Boolean {
    val isRecent = importedAt != null && importedAt in now - IMPORT_EVERY..now
    return !isRecent && hasImports(now)
}

fun BankAccess.hasImports(now: Instant) = connections.any { it.endsAt > now && it.accounts.any(ConnectedAccount::isImported) }

/**
 * Adds a connection that a login has just opened. Accounts that were already connected move into it with everything
 * the User chose for them, and a connection that has none left goes away. The one that the login [renews] may keep some.
 */
fun List<BankConnection>.with(new: BankConnection, renews: String? = null): List<BankConnection> {
    val known = flatMap { it.accounts }.associateBy { it.id }
    val accounts = new.accounts.map { account -> known[account.id]?.loggedInAgain(account) ?: account }
    val others = map { old ->
        old.copy(
            accounts = old.accounts.filter { account -> accounts.none { it.id == account.id } },
            isLeftBehind = old.isLeftBehind || old.sessionId == renews,
        )
    }
    return others.filter { old -> old.accounts.any { it.chosen } } + new.copy(accounts = accounts)
}

private fun ConnectedAccount.loggedInAgain(new: ConnectedAccount): ConnectedAccount {
    val account = copy(uid = new.uid, currency = new.currency)
    if (!mayLackOlder && nameRequests != NameRequests.NeedLogin) return account
    return account.copy(
        // Reads everything again, also because the bank may call its payments something else after a login.
        readSince = null,
        detailsIds = emptyMap(),
        mayLackOlder = false,
        nameRequests = if (nameRequests == NameRequests.NeedLogin) NameRequests.LastTry else nameRequests,
    )
}

/** The bank ended the session early, so that the User is asked to log in again. */
fun BankAccess.withEnded(sessionId: String, now: Instant) =
    copy(connections = connections.map { if (it.sessionId == sessionId) it.copy(endsAt = now) else it })

fun BankAccess.withAccount(id: String, change: (ConnectedAccount) -> ConnectedAccount) = copy(
    connections = connections.map { connection ->
        connection.copy(accounts = connection.accounts.map { if (it.id == id) change(it) else it })
    }
)

/** Keeps the phone's [BankAccess] in its own file. It never becomes part of the Ledger. */
class BankConnections(folder: File) {
    private val file = File(folder, "bank-connections.json")

    var access by mutableStateOf(BankAccess())
        private set

    /** Reads the file. Call it once, before anything else. */
    @Synchronized
    fun open() {
        if (file.exists()) access = json.decodeFromString(file.readText())
    }

    @Synchronized
    fun change(edit: (BankAccess) -> BankAccess) {
        val changed = edit(access)
        if (changed == access) return
        replace(file, json.encodeToString(changed))
        access = changed
    }
}

private val json = Json { ignoreUnknownKeys = true }
