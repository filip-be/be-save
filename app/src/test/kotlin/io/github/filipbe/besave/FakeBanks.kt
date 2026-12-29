package io.github.filipbe.besave

import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.Banks
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NbpRates
import io.github.filipbe.besave.banks.PublicAddress
import io.github.filipbe.besave.transactions.PLN
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.HttpUrl

/** A payment as the bank shows it. */
data class Payment(
    val amount: String,
    val name: String? = null,
    val reference: String? = null,
    val currency: String = PLN,
    val incoming: Boolean = false,
    val bookedOn: LocalDate? = TODAY,
    val paidOn: LocalDate? = null,
    val status: String = "BOOK",
    val otherAccount: String? = null,
    val text: List<String> = emptyList(),
    val address: List<String>? = null,
    /** Who the bank names only when asked about this one, or null if it cannot be asked. */
    val nameInDetails: String? = null,
    /** The code for it, such as 5411. */
    val kindOfShop: String? = null,
)

class FakeAccount(
    val name: String,
    val iban: String,
    /** Enable Banking says this too when it does not know. */
    val currency: String = "XXX",
    val hash: String = "hash of $iban",
) {
    val payments = mutableListOf<Payment>()

    /** Whether the User linked it to their application at Enable Banking. */
    var linked = true

    /** Whether the bank has blocked or closed it. */
    var closed = false
}

/** Without [LONGEST], banks refuse to go back further than this. */
private const val DAYS_OPEN = 90L
private const val LONGEST = "longest"

/**
 * Stands in for Enable Banking with the banks behind it, and for the National Bank of Poland, and refuses what their
 * documentation says they refuse. All data is made up.
 */
class FakeBanks : AutoCloseable {
    private val server = MockWebServer()

    val accounts = mutableMapOf<String, List<FakeAccount>>()

    /** The errors that banks answer with instead of transactions. */
    val errors = mutableMapOf<String, String>()

    /** The banks that refuse to go back further than [DAYS_OPEN], unless they are asked for no day. */
    val refuseLongAgo = mutableSetOf<String>()

    /** The banks whose logins are so old that they leave out what is older than [DAYS_OPEN]. */
    val leaveOutOlder = mutableSetOf<String>()

    /** The banks that never tell more about one payment. */
    val tellNoDetails = mutableSetOf<String>()

    /** The references of payments that the banks list, but cannot find when asked about them. */
    val notFound = mutableSetOf<String>()

    /** How many times the banks still answer about one payment before the connection breaks. */
    var detailsUntilBreak = Int.MAX_VALUE

    /** How often anyone asked about one payment. */
    var detailsAsked = 0
        private set

    var today: LocalDate = LocalDate.now()

    /** How often anyone asked for transactions. */
    var imports = 0
        private set

    /** What the phone hears when it asks for its address. */
    var address = "203.0.113.7"

    /** The addresses of Users that banks were told, with null for none. */
    val addressesSeen = mutableSetOf<String?>()

    /** Rates in PLN by currency, each published on a day. */
    val rates = mutableMapOf<String, Map<LocalDate, String>>()

    /** The open sessions, each with its bank. */
    val sessions = mutableMapOf<String, String>()
    var logins = 0
        private set

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request)
        }
        server.start()
    }

    fun on(phoneFolder: File) = Banks(
        connections = BankConnections(phoneFolder),
        bank = EnableBanking(server.url("/"), Dispatchers.Unconfined) { "token" },
        rates = NbpRates(server.url("/"), Dispatchers.Unconfined),
        publicAddress = PublicAddress(server.url("/address"), Dispatchers.Unconfined),
        certificate = { "certificate" },
    )

    /** What the browser brings back after a login on [page]. */
    fun logInOn(page: String): BankRedirect {
        val (bank, state) = page.removePrefix("https://login.example/").split("/")
        return BankRedirect(state, code = bank)
    }

    private fun answer(request: RecordedRequest): MockResponse {
        val path = request.url.pathSegments.filter { it.isNotEmpty() }
        return when {
            path == listOf("address") -> MockResponse(body = "$address\n")

            path == listOf("aspsps") -> json { putJsonArray("aspsps") { accounts.keys.forEach { add(buildJsonObject { put("name", it) }) } } }

            path == listOf("auth") -> startLogin(request.body!!.utf8())

            path == listOf("sessions") -> openSession(accounts.keys.first { "\"$it\"" in request.body!!.utf8() })

            path[0] == "sessions" -> {
                sessions -= path[1]
                json {}
            }

            path[0] == "accounts" -> {
                addressesSeen += request.headers["Psu-Ip-Address"]
                if (path.size == 4) details(path[1], path[3]) else transactions(path[1], request.url)
            }

            else -> rates(path[4], LocalDate.parse(path[5])..LocalDate.parse(path[6]), path[3])
        }
    }

    private fun startLogin(body: String): MockResponse {
        val state = Regex(""""state":"([^"]*)"""").find(body)!!.groupValues[1]
        val bank = accounts.keys.find { "\"$it\"" in body } ?: return refusal(422, "WRONG_ASPSP_PROVIDED")
        if (!Regex(""""valid_until":"[^".]*Z"""").containsMatchIn(body)) return refusal(422, "WRONG_REQUEST_PARAMETERS")
        return json { put("url", "https://login.example/$bank/$state") }
    }

    private fun openSession(bank: String): MockResponse {
        val session = "session${++logins}"
        sessions[session] = bank
        return json {
            put("session_id", session)
            putJsonArray("accounts") {
                accounts.getValue(bank).forEachIndexed { index, account ->
                    if (!account.linked) return@forEachIndexed
                    add(
                        buildJsonObject {
                            // Every session has its own uids.
                            put("uid", "$index-$session".takeUnless { account.closed })
                            put("identification_hash", account.hash)
                            put("currency", account.currency)
                            putJsonObject("account_id") { put("iban", account.iban) }
                            put("name", "JAN KOWALSKI")
                            put("details", account.name)
                        }
                    )
                }
            }
        }
    }

    private fun transactions(uid: String, url: HttpUrl): MockResponse {
        imports++
        val (index, session) = uid.split("-")
        val from = url.queryParameter("date_from")?.let(LocalDate::parse) ?: LocalDate.MIN
        val bank = sessions[session] ?: return refusal(401, "CLOSED_SESSION")
        errors[bank]?.let { return refusal(if (it == "ASPSP_RATE_LIMIT_EXCEEDED") 429 else 400, it) }
        if (from > today) return refusal(422, "DATE_FROM_IN_FUTURE")
        val open = today.minusDays(DAYS_OPEN)
        if (bank in refuseLongAgo && from < open && from != LocalDate.MIN) return refusal(400, "ASPSP_ERROR")
        if (url.queryParameter("strategy") != LONGEST) {
            if (from < open) return refusal(422, "WRONG_TRANSACTIONS_PERIOD")
        } else if (url.queryParameter("continuation_key") == null) {
            // Nothing yet, but there is more to ask for.
            return json {
                putJsonArray("transactions") {}
                put("continuation_key", "more")
            }
        }

        val payments = accounts.getValue(bank)[index.toInt()].payments
            .filter { it.bookedOn == null || it.bookedOn >= if (bank in leaveOutOlder) maxOf(from, open) else from }
        return json { putJsonArray("transactions") { payments.forEach { add(it.toJson(session)) } } }
    }

    private fun details(uid: String, detailsId: String): MockResponse {
        detailsAsked++
        if (detailsUntilBreak-- <= 0) return MockResponse(502)
        val (index, session) = uid.split("-")
        val bank = sessions[session] ?: return refusal(401, "CLOSED_SESSION")
        val payment = accounts.getValue(bank)[index.toInt()].payments.find { it.detailsId(session) == detailsId }
        if (bank in tellNoDetails) return refusal(400, "ASPSP_ERROR")
        if (payment == null || payment.reference in notFound) return refusal(404, "TRANSACTION_DOES_NOT_EXIST")
        return json { putJsonObject(if (payment.incoming) "debtor" else "creditor") { put("name", payment.nameInDetails) } }
    }

    private fun rates(currency: String, days: ClosedRange<LocalDate>, table: String): MockResponse {
        if (days.endInclusive > today) return MockResponse(400, body = "400 BadRequest - Błędny zakres dat / Invalid date range")
        val published = rates[currency].orEmpty().filterKeys { it in days }
        if (table != "a" || published.isEmpty()) return MockResponse(404)
        return json {
            putJsonArray("rates") {
                published.toSortedMap().forEach { (day, rate) ->
                    add(
                        buildJsonObject {
                            put("effectiveDate", day.toString())
                            put("mid", rate.toBigDecimal())
                        }
                    )
                }
            }
        }
    }

    override fun close() = server.close()
}

/** Another one in each session, and not made for a path. */
private fun Payment.detailsId(session: String) = "$session/$reference"

private fun Payment.toJson(session: String) = buildJsonObject {
    if (nameInDetails != null) put("transaction_id", detailsId(session))
    put("entry_reference", reference)
    put("merchant_category_code", kindOfShop)
    putJsonObject("transaction_amount") {
        put("currency", currency)
        put("amount", amount)
    }
    put("credit_debit_indicator", if (incoming) "CRDT" else "DBIT")
    put("status", status)
    put("booking_date", bookedOn?.toString())
    put("transaction_date", paidOn?.toString())
    val side = if (incoming) "debtor" else "creditor"
    putJsonObject(side) {
        put("name", name)
        address?.let { lines -> putJsonObject("postal_address") { putJsonArray("address_line") { lines.forEach { add(it) } } } }
    }
    otherAccount?.let { putJsonObject("${side}_account") { put("iban", it) } }
    putJsonArray("remittance_information") { text.forEach { add(it) } }
}

private fun json(content: JsonObjectBuilder.() -> Unit) =
    MockResponse(body = buildJsonObject(content).toString())

private fun refusal(code: Int, error: String) = MockResponse(code, body = """{"code":$code,"error":"$error","message":"private"}""")
