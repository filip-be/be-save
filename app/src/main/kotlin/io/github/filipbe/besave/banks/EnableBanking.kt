package io.github.filipbe.besave.banks

import io.github.filipbe.besave.banks.importing.Report
import io.github.filipbe.besave.banks.importing.Reported
import io.github.filipbe.besave.banks.importing.cardPaymentIn
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.transactions.Direction
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The page docs/banks/login.html, which leads back to the app. Enable Banking accepts only web addresses. */
const val BANK_REDIRECT = "https://filip-be.github.io/be-save/banks/login.html"

/** Codes such as 5411. */
private val CATEGORY_CODE = Regex("""\d{4}""")

private const val COUNTRY = "PL"

/** What Enable Banking gives in place of a currency if the bank reports none, or if the account has several. */
private const val NO_CURRENCY = "XXX"

const val NO_ACCOUNTS_ADDED = "NO_ACCOUNTS_ADDED"
const val RATE_LIMIT_EXCEEDED = "ASPSP_RATE_LIMIT_EXCEEDED"
const val BANK_REFUSED = "ASPSP_ERROR"
const val UNKNOWN_TRANSACTION = "TRANSACTION_DOES_NOT_EXIST"
const val ACTION_REQUIRED = "ASPSP_PSU_ACTION_REQUIRED"
private const val WRONG_PERIOD = "WRONG_TRANSACTIONS_PERIOD"

/** An account's id is valid only within its session, so an unknown one needs a new login too. */
private val ENDED_SESSION = setOf(
    "CLOSED_SESSION",
    "EXPIRED_SESSION",
    "REVOKED_SESSION",
    "WRONG_SESSION_STATUS",
    "SESSION_DOES_NOT_EXIST",
    "ACCOUNT_DOES_NOT_EXIST",
)

/** Enable Banking or the bank behind it refused. The [error] is its code, which contains no private data. */
open class BankException(status: Int, val error: String) : IOException("Enable Banking answered $status $error".trim())

/** The Bank Connection is over, and the User has to log in again. */
class SessionEndedException(status: Int, error: String) : BankException(status, error)

/** The bank has blocked or closed every account that the User allowed BeSave to read. */
class NoOpenAccountException : IOException("All accounts are blocked or closed")

/** Reads the User's accounts through Enable Banking, which opens them with a [token] signed on this phone. */
class EnableBanking(
    private val url: HttpUrl,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val token: () -> String,
) {
    // Enable Banking asks the bank while the phone waits, and some banks are slow.
    private val http = OkHttpClient.Builder().readTimeout(Duration.ofSeconds(60)).build()

    /** The banks in Poland. */
    suspend fun banks(): List<Bank> {
        val answer: BanksAnswer = send(request("aspsps") { addQueryParameter("country", COUNTRY) })
        return answer.aspsps.filter { it.psuTypes == null || "personal" in it.psuTypes }.sortedBy { it.name.lowercase() }
    }

    /** Returns the page where the User logs in. It leads back to [BANK_REDIRECT] with the same [state]. */
    suspend fun startLogin(bank: String, state: String, endsAt: Instant): String {
        val body = buildJsonObject {
            putJsonObject("access") { put("valid_until", endsAt.toString()) }
            putJsonObject("aspsp") {
                put("name", bank)
                put("country", COUNTRY)
            }
            put("state", state)
            put("redirect_url", BANK_REDIRECT)
            put("psu_type", "personal")
        }
        return send<LoginAnswer>(request("auth").post(body)).url
    }

    /**
     * Opens the Bank Connection that the User allowed at the bank. Enable Banking leaves out accounts that are not
     * linked in its Control Panel, and may answer with none at all.
     */
    suspend fun connect(login: PendingLogin, code: String, now: Instant): BankConnection {
        val session: SessionAnswer = send(request("sessions").post(buildJsonObject { put("code", code) }))
        if (session.accounts.isEmpty()) throw BankException(200, NO_ACCOUNTS_ADDED)
        val open = session.accounts.filter { it.uid != null }
        if (open.isEmpty()) throw NoOpenAccountException()
        return BankConnection(
            bank = login.bank,
            sessionId = session.sessionId,
            loggedInAt = now,
            endsAt = session.access?.validUntil?.let { OffsetDateTime.parse(it).toInstant() } ?: login.endsAt,
            accounts = open.map { account ->
                ConnectedAccount(
                    id = account.id(),
                    uid = account.uid!!,
                    currency = account.currency?.takeIf { it.isNotBlank() && it != NO_CURRENCY },
                    name = account.label(),
                    number = account.accountId?.number(),
                )
            },
        )
    }

    suspend fun disconnect(sessionId: String) {
        send(request("sessions/$sessionId").delete()) {}
    }

    /**
     * Everything the bank booked since [from]. If that [mayBeTooLongAgo], or turns out to be, Enable Banking looks for
     * the earliest day that the bank still shows, which may take it more requests.
     *
     * The [userAddress] tells the bank that the User is present, and is null if it is not known.
     */
    suspend fun transactions(uid: String, from: LocalDate, mayBeTooLongAgo: Boolean, userAddress: String?): Report {
        if (mayBeTooLongAgo) return sinceEarliest(uid, from, userAddress)
        return try {
            allPages(uid, from, strategy = "default", userAddress)
        } catch (e: BankException) {
            if (e.error != WRONG_PERIOD) throw e
            sinceEarliest(uid, from, userAddress)
        }
    }

    private suspend fun sinceEarliest(uid: String, from: LocalDate, userAddress: String?): Report {
        val report = try {
            allPages(uid, from, strategy = "longest", userAddress)
        } catch (e: BankException) {
            if (e.error != BANK_REFUSED) throw e
            // Some banks refuse a day too long ago, but give all they have if asked for no day.
            allPages(uid, from = null, strategy = "longest", userAddress)
        }
        // The bank does not say how far back it went, except by what it reports.
        val earliest = report.transactions.minOfOrNull { it.bookedOn } ?: from
        return report.copy(completeSince = maxOf(from, earliest))
    }

    private suspend fun allPages(uid: String, from: LocalDate?, strategy: String, userAddress: String?): Report {
        val transactions = mutableListOf<TransactionAnswer>()
        var next: String? = null
        do {
            val page: TransactionsAnswer = send(
                request("accounts/$uid/transactions") {
                    from?.let { addQueryParameter("date_from", it.toString()) }
                    addQueryParameter("strategy", strategy)
                    next?.let { addQueryParameter("continuation_key", it) }
                }.fromUserAt(userAddress)
            )
            // The others can still change, and may not even have a day yet.
            transactions += page.transactions.orEmpty().filter { it.status == "BOOK" }
            next = page.continuationKey // A page can be empty and still have a next one.
        } while (!next.isNullOrEmpty())
        val reported = understand { transactions.map { it.toReported() } }
        return Report(reported.filterNotNull(), completeSince = from ?: LocalDate.MIN, hasUndated = null in reported)
    }

    /** Who else was part of one payment, which some banks tell only when asked about it, or null if the bank does not know. */
    suspend fun nameOf(detailsId: String, uid: String, direction: Direction, userAddress: String?): String? {
        val details: DetailsAnswer = send(request("accounts/$uid/transactions") { addPathSegment(detailsId) }.fromUserAt(userAddress))
        return (if (direction == Direction.Out) details.creditor else details.debtor)?.label()
    }

    private fun request(path: String, query: HttpUrl.Builder.() -> Unit = {}) = Request.Builder()
        .url(url.newBuilder().addPathSegments(path).apply(query).build())
        .header("Authorization", "Bearer ${token()}")

    /** Enable Banking wants both headers or none. */
    private fun Request.Builder.fromUserAt(address: String?) =
        if (address == null) this else header("Psu-Ip-Address", address).header("Psu-User-Agent", "BeSave")

    private fun Request.Builder.post(body: JsonObject) =
        header("Content-Type", "application/json").post(body.toString().toByteArray().toRequestBody())

    private suspend inline fun <reified T> send(request: Request.Builder): T =
        send(request) { answer -> understand { json.decodeFromString<T>(answer) } }

    private suspend fun <T> send(request: Request.Builder, read: (String) -> T): T = runInterruptible(io) {
        http.newCall(request.build()).execute().use { response ->
            val answer = response.body.string()
            if (!response.isSuccessful) throw refusal(response.code, answer)
            read(answer)
        }
    }
}

private fun refusal(status: Int, answer: String): BankException {
    val refusal = runCatching { json.decodeFromString<RefusalAnswer>(answer) }.getOrNull()
    val error = refusal?.error ?: refusal?.code.orEmpty()
    return if (error in ENDED_SESSION) SessionEndedException(status, error) else BankException(status, error)
}

/** Says nothing about the answer itself, because it holds the User's private data. */
private inline fun <T> understand(read: () -> T): T = try {
    read()
} catch (e: RuntimeException) {
    throw IOException("The answer from Enable Banking makes no sense: ${e::class.simpleName}")
}

@OptIn(ExperimentalSerializationApi::class)
private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    namingStrategy = JsonNamingStrategy.SnakeCase
}

// The answers, as far as BeSave needs them. Whatever a bank may leave out can be null.

@Serializable
data class Bank(
    val name: String,
    /** In seconds. */
    val maximumConsentValidity: Long? = null,
    val psuTypes: List<String>? = null,
)

@Serializable
private data class BanksAnswer(val aspsps: List<Bank>)

@Serializable
private data class LoginAnswer(val url: String)

@Serializable
private data class RefusalAnswer(val error: String? = null, val code: String? = null)

@Serializable
private data class SessionAnswer(val sessionId: String, val accounts: List<AccountAnswer>, val access: AccessAnswer? = null)

@Serializable
private data class AccessAnswer(val validUntil: String? = null)

@Serializable
private data class AccountAnswer(
    /** Null if nothing can be read, such as when the bank has blocked or closed the account. */
    val uid: String? = null,
    val identificationHash: String? = null,
    val accountId: AccountIdAnswer? = null,
    /** Usually the holder's name. */
    val name: String? = null,
    val details: String? = null,
    val product: String? = null,
    val currency: String? = null,
) {
    /** The hash is the same in every session, also of another User. */
    fun id() = idFrom(identificationHash ?: accountId?.number() ?: uid)

    fun label() = listOf(details, product, name, accountId?.number()).firstOrNull { !it.isNullOrBlank() }.orEmpty()
}

@Serializable
private data class AccountIdAnswer(val iban: String? = null, val other: OtherIdAnswer? = null) {
    fun number() = (iban ?: other?.identification)?.takeIf { it.isNotBlank() }?.let(::accountNumber)
}

@Serializable
private data class OtherIdAnswer(val identification: String? = null)

@Serializable
private data class TransactionsAnswer(val transactions: List<TransactionAnswer>? = null, val continuationKey: String? = null)

@Serializable
private data class AmountAnswer(val currency: String, val amount: String)

@Serializable
private data class PartyAnswer(val name: String? = null, val postalAddress: AddressAnswer? = null) {
    /** ING gives the name only as the first line of the address. */
    fun label() = (listOf(name) + postalAddress?.addressLine.orEmpty().take(1)).firstOrNull { !it.isNullOrBlank() }?.trim()
}

@Serializable
private data class AddressAnswer(val addressLine: List<String>? = null)

@Serializable
private data class DetailsAnswer(val creditor: PartyAnswer? = null, val debtor: PartyAnswer? = null)

@Serializable
private data class TransactionAnswer(
    val entryReference: String? = null,
    val transactionAmount: AmountAnswer,
    val creditDebitIndicator: String,
    val status: String? = null,
    val bookingDate: String? = null,
    val valueDate: String? = null,
    val transactionDate: String? = null,
    val creditor: PartyAnswer? = null,
    val creditorAccount: AccountIdAnswer? = null,
    val debtor: PartyAnswer? = null,
    val debtorAccount: AccountIdAnswer? = null,
    val remittanceInformation: List<String>? = null,
    val transactionId: String? = null,
    val merchantCategoryCode: String? = null,
) {
    /** Null if it has no day. */
    fun toReported(): Reported? {
        val bookedOn = (bookingDate ?: valueDate ?: transactionDate)?.toDay() ?: return null
        val direction = when (creditDebitIndicator) {
            "DBIT" -> Direction.Out
            "CRDT" -> Direction.In
            else -> error("Neither in nor out")
        }
        val text = remittanceInformation.orEmpty().filter { it.isNotBlank() }.map { it.trim() }
        val card = cardPaymentIn(text)
        val (party, account) = if (direction == Direction.Out) creditor to creditorAccount else debtor to debtorAccount
        return Reported(
            reference = entryReference?.takeIf { it.isNotBlank() },
            direction = direction,
            // The Ledger keeps two decimals, and only a few far-off currencies have three.
            amount = BigDecimal(transactionAmount.amount).abs().setScale(2, RoundingMode.HALF_UP),
            currency = transactionAmount.currency,
            bookedOn = bookedOn,
            paidOn = transactionDate?.toDay() ?: card?.paidOn ?: bookedOn,
            name = party?.label() ?: card?.shop.orEmpty(),
            otherAccount = account?.number(),
            description = text.joinToString("\n"),
            merchantCategoryCode = merchantCategoryCode?.trim()?.takeIf(CATEGORY_CODE::matches),
            detailsId = transactionId?.takeIf { it.isNotBlank() },
        )
    }
}

/** Some banks add a time to a day. */
private fun String.toDay() = LocalDate.parse(take(10))
