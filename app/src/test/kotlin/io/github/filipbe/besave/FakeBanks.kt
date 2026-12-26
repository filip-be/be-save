package io.github.filipbe.besave

import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.Banks
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NbpRates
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

/** A payment as the bank shows it. */
data class Payment(
    val amount: String,
    val name: String? = null,
    val reference: String? = null,
    val currency: String = PLN,
    val incoming: Boolean = false,
    val bookedOn: LocalDate = TODAY,
    val paidOn: LocalDate? = null,
    val status: String = "BOOK",
    val otherAccount: String? = null,
    val text: String = "",
)

class FakeAccount(val name: String, val iban: String) {
    val payments = mutableListOf<Payment>()
}

/** Stands in for Enable Banking with the banks behind it, and for the National Bank of Poland. All data is made up. */
class FakeBanks : AutoCloseable {
    private val server = MockWebServer()

    val accounts = mutableMapOf<String, List<FakeAccount>>()

    /** Banks that do not answer. */
    val down = mutableSetOf<String>()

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
            path == listOf("aspsps") -> json { putJsonArray("aspsps") { accounts.keys.forEach { add(buildJsonObject { put("name", it) }) } } }

            path == listOf("auth") -> {
                val body = request.body!!.utf8()
                val state = Regex(""""state":"([^"]*)"""").find(body)!!.groupValues[1]
                val bank = accounts.keys.first { "\"$it\"" in body }
                json { put("url", "https://login.example/$bank/$state") }
            }

            path == listOf("sessions") -> openSession(accounts.keys.first { "\"$it\"" in request.body!!.utf8() })

            path[0] == "sessions" -> {
                sessions -= path[1]
                json {}
            }

            path[0] == "accounts" -> transactions(path[1], LocalDate.parse(request.url.queryParameter("date_from")))

            else -> rates(path[4], LocalDate.parse(path[5])..LocalDate.parse(path[6]), path[3])
        }
    }

    private fun openSession(bank: String): MockResponse {
        val session = "session${++logins}"
        sessions[session] = bank
        return json {
            put("session_id", session)
            putJsonArray("accounts") {
                accounts.getValue(bank).forEach { account ->
                    add(
                        buildJsonObject {
                            // Every session has its own uids.
                            put("uid", "${account.iban}-$session")
                            put("identification_hash", "hash of ${account.iban}")
                            putJsonObject("account_id") { put("iban", account.iban) }
                            put("name", "JAN KOWALSKI")
                            put("details", account.name)
                        }
                    )
                }
            }
        }
    }

    private fun transactions(uid: String, from: LocalDate): MockResponse {
        val (iban, session) = uid.split("-")
        val bank = sessions[session] ?: return refusal(401, "CLOSED_SESSION")
        if (bank in down) return refusal(400, "ASPSP_ERROR")

        val payments = accounts.getValue(bank).first { it.iban == iban }.payments.filter { it.bookedOn >= from }
        return json { putJsonArray("transactions") { payments.forEach { add(it.toJson()) } } }
    }

    private fun rates(currency: String, days: ClosedRange<LocalDate>, table: String): MockResponse {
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

private fun Payment.toJson() = buildJsonObject {
    put("entry_reference", reference)
    putJsonObject("transaction_amount") {
        put("currency", currency)
        put("amount", amount)
    }
    put("credit_debit_indicator", if (incoming) "CRDT" else "DBIT")
    put("status", status)
    put("booking_date", bookedOn.toString())
    put("transaction_date", paidOn?.toString())
    val side = if (incoming) "debtor" else "creditor"
    putJsonObject(side) { put("name", name) }
    otherAccount?.let { putJsonObject("${side}_account") { put("iban", it) } }
    putJsonArray("remittance_information") { add(text) }
}

private fun json(content: JsonObjectBuilder.() -> Unit) =
    MockResponse(body = buildJsonObject(content).toString())

private fun refusal(code: Int, error: String) = MockResponse(code, body = """{"code":$code,"error":"$error","message":"private"}""")
