package io.github.filipbe.besave.banks

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.banks.importing.Reported
import io.github.filipbe.besave.transactions.Direction
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.time.LocalDate
import java.util.Base64
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EnableBankingTest {
    private val server = MockWebServer()
    private lateinit var bank: EnableBanking
    private val login = PendingLogin("my-state", "ING", Instant.parse("2027-06-01T00:00:00Z"))

    @Before
    fun start() {
        server.start()
        bank = EnableBanking(server.url("/")) { "my-token" }
    }

    @After
    fun stop() = server.close()

    @Test
    fun `lists Polish banks for personal accounts`() = runTest {
        answer(
            """
            {"aspsps": [
              {"name": "PKO BP", "country": "PL", "psu_types": ["personal", "business"], "maximum_consent_validity": 15552000, "logo": "?"},
              {"name": "Alior", "country": "PL"},
              {"name": "Dla firm", "country": "PL", "psu_types": ["business"]}
            ]}
            """
        )

        assertEquals(listOf("Alior" to null, "PKO BP" to 15_552_000L), bank.banks().map { it.name to it.maximumConsentValidity })

        val request = server.takeRequest()
        assertEquals("GET /aspsps?country=PL HTTP/1.1", request.requestLine)
        assertEquals("Bearer my-token", request.headers["Authorization"])
    }

    @Test
    fun `starts a login at the bank`() = runTest {
        answer("""{"url": "https://bank.example/login", "authorization_id": "1"}""")

        assertEquals("https://bank.example/login", bank.startLogin("ING", "my-state", login.endsAt))

        val request = server.takeRequest()
        assertEquals("POST /auth HTTP/1.1", request.requestLine)
        assertEquals(
            """{"access":{"valid_until":"2027-06-01T00:00:00Z"},"aspsp":{"name":"ING","country":"PL"},""" +
                """"state":"my-state","redirect_url":"$BANK_REDIRECT","psu_type":"personal"}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `connects every open account`() = runTest {
        answer(
            """
            {"session_id": "s1", "access": {"valid_until": "2027-05-01T12:00:00.123456+00:00"}, "accounts": [
              {"uid": "u1", "identification_hash": "h1", "account_id": {"iban": "PL 10 0000 0000 0000 0000 0000 0001"},
               "name": "JAN KOWALSKI", "details": "Konto osobiste", "currency": "PLN"},
              {"uid": "u3", "identification_hash": "h2", "account_id": {"iban": null, "other": {"identification": "777"}}, "name": "JAN KOWALSKI", "currency": "XXX"},
              {"uid": null, "identification_hash": "h3"}
            ]}
            """
        )

        val connection = bank.connect(login, "my-code", NOON)

        assertEquals("""{"code":"my-code"}""", server.takeRequest().body?.utf8())
        assertEquals("s1", connection.sessionId)
        assertEquals(Instant.parse("2027-05-01T12:00:00.123456Z"), connection.endsAt)
        val (everyday, other) = connection.accounts
        assertEquals("u1" to "PLN", everyday.uid to everyday.currency)
        assertEquals("Konto osobiste" to "10000000000000000000000001", everyday.name to everyday.number)
        assertEquals("JAN KOWALSKI" to "777", other.name to other.number)
        assertEquals(null, other.currency)
    }

    @Test
    fun `gives an account the same id in every session`() = runTest {
        val ids = (1..2).map {
            answer("""{"session_id": "s$it", "accounts": [{"uid": "u$it", "identification_hash": "h1"}]}""")
            val connection = bank.connect(login, "my-code", NOON)
            assertEquals("Without an end, what was asked for counts", login.endsAt, connection.endsAt)
            connection.accounts.single().id
        }
        assertEquals(1, ids.toSet().size)
    }

    @Test
    fun `ends a session`() = runTest {
        answer("""{"message": "OK"}""")
        bank.disconnect("s1")
        assertEquals("DELETE /sessions/s1 HTTP/1.1", server.takeRequest().requestLine)
    }

    @Test
    fun `reads all pages of transactions`() = runTest {
        answer(
            """
            {"continuation_key": "more", "transactions": [{
              "entry_reference": "r1", "transaction_amount": {"currency": "EUR", "amount": "20.5"},
              "credit_debit_indicator": "DBIT", "status": "BOOK",
              "booking_date": "2026-12-02", "value_date": "2026-12-01", "transaction_date": "2026-11-30",
              "creditor": {"name": " Hotel "}, "creditor_account": {"iban": "DE1"}, "debtor": {"name": "JAN KOWALSKI"},
              "remittance_information": ["Karta", " ", "Berlin"], "bank_transaction_code": {"code": "?"}
            }]}
            """
        )
        answer(
            """
            {"continuation_key": null, "transactions": [{
              "transaction_amount": {"currency": "PLN", "amount": "5000"}, "credit_debit_indicator": "CRDT", "status": "BOOK",
              "booking_date": null, "value_date": "2026-12-03T00:00:00", "debtor": {"name": "Pracodawca"}, "remittance_information": null
            }]}
            """
        )

        val (hotel, salary) = bank.transactions("u1", LocalDate.parse("2026-12-01"), mayBeTooLongAgo = false, userAddress = null).transactions

        assertEquals("GET /accounts/u1/transactions?date_from=2026-12-01&strategy=default HTTP/1.1", server.takeRequest().requestLine)
        assertEquals("GET /accounts/u1/transactions?date_from=2026-12-01&strategy=default&continuation_key=more HTTP/1.1", server.takeRequest().requestLine)
        assertEquals(
            Reported(
                reference = "r1",
                direction = Direction.Out,
                amount = "20.50".toBigDecimal(),
                currency = "EUR",
                bookedOn = LocalDate.parse("2026-12-02"),
                paidOn = LocalDate.parse("2026-11-30"),
                name = "Hotel",
                otherAccount = "DE1",
                description = "Karta\nBerlin",
            ),
            hotel,
        )
        assertEquals(Direction.In to "Pracodawca", salary.direction to salary.name)
        assertEquals(LocalDate.parse("2026-12-03") to LocalDate.parse("2026-12-03"), salary.bookedOn to salary.paidOn)
        assertEquals(null, salary.reference)
    }

    @Test
    fun `tells the bank that the User is present, on every page`() = runTest {
        answer("""{"transactions": [], "continuation_key": "more"}""")
        repeat(2) { answer("""{"transactions": []}""") }

        bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = "203.0.113.7")
        repeat(2) {
            val headers = server.takeRequest().headers
            assertEquals("203.0.113.7" to "BeSave", headers["Psu-Ip-Address"] to headers["Psu-User-Agent"])
        }

        bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null)
        assertTrue(server.takeRequest().headers.names().none { it.startsWith("Psu-", ignoreCase = true) })
    }

    @Test
    fun `leaves out what is not booked yet, which may have no day`() = runTest {
        answer(
            """
            {"transactions": [
              {"transaction_amount": {"currency": "PLN", "amount": "5"}, "credit_debit_indicator": "DBIT", "status": "PDNG"},
              {"transaction_amount": {"currency": "PLN", "amount": "7"}, "credit_debit_indicator": "DBIT", "status": "BOOK",
               "booking_date": "2026-12-02"}
            ]}
            """
        )

        assertEquals("7.00", bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null).transactions.single().amount.toString())
    }

    @Test
    fun `asks for the earliest transactions, over pages that can be empty`() = runTest {
        answer("""{"transactions": [], "continuation_key": "more"}""")
        answer("""{"transactions": [${payment("2026-12-02")}, ${payment("2026-11-20")}]}""")

        val report = bank.transactions("u1", LocalDate.parse("2026-01-01"), mayBeTooLongAgo = true, userAddress = null)

        assertEquals(2, report.transactions.size)
        assertEquals("The bank showed nothing older", LocalDate.parse("2026-11-20"), report.completeSince)
        assertEquals("GET /accounts/u1/transactions?date_from=2026-01-01&strategy=longest HTTP/1.1", server.takeRequest().requestLine)
        assertEquals("more", server.takeRequest().url.queryParameter("continuation_key"))
    }

    @Test
    fun `asks for the earliest transactions if the bank refuses the time`() = runTest {
        answer("""{"code": 422, "error": "WRONG_TRANSACTIONS_PERIOD"}""", status = 422)
        answer("""{"transactions": []}""")

        assertTrue(bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null).transactions.isEmpty())

        server.takeRequest()
        assertEquals("longest", server.takeRequest().url.queryParameter("strategy"))
    }

    @Test
    fun `asks for no day if the bank refuses one long ago`() = runTest {
        answer("""{"code": 400, "error": "ASPSP_ERROR"}""", status = 400)
        answer("""{"transactions": [${payment("2025-12-02")}, ${payment("2026-11-20")}]}""")

        val report = bank.transactions("u1", LocalDate.parse("2026-01-01"), mayBeTooLongAgo = true, userAddress = null)

        assertEquals(LocalDate.parse("2026-01-01"), report.completeSince)
        server.takeRequest()
        assertEquals("GET /accounts/u1/transactions?strategy=longest HTTP/1.1", server.takeRequest().requestLine)
    }

    @Test
    fun `tells of a booked transaction without a day`() = runTest {
        answer("""{"transactions": [${payment("2026-12-02")}, {"transaction_amount": {"currency": "PLN", "amount": "5"}, "credit_debit_indicator": "DBIT", "status": "BOOK"}]}""")

        val report = bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null)

        assertEquals(1, report.transactions.size)
        assertTrue(report.hasUndated)
    }

    @Test
    fun `connects nothing without an account to read`() {
        answer("""{"session_id": "s1", "accounts": []}""")
        val unlinked = assertThrows(BankException::class.java) { runTest { bank.connect(login, "my-code", NOON) } }
        assertEquals(NO_ACCOUNTS_ADDED, unlinked.error)

        answer("""{"session_id": "s1", "accounts": [{"uid": null, "identification_hash": "h1"}]}""")
        assertThrows(NoOpenAccountException::class.java) { runTest { bank.connect(login, "my-code", NOON) } }
    }

    @Test
    fun `tells an ended session from other refusals, and repeats nothing private`() {
        for (error in listOf("EXPIRED_SESSION", "WRONG_SESSION_STATUS", "SESSION_DOES_NOT_EXIST", "ACCOUNT_DOES_NOT_EXIST")) {
            answer("""{"code": 401, "message": "Session of JAN KOWALSKI", "error": "$error"}""", status = 401)
            assertThrows(SessionEndedException::class.java) { runTest { bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null) } }
        }

        answer("""{"code": 400, "message": "JAN KOWALSKI", "error": "ASPSP_ERROR"}""", status = 400)
        val refusal = assertThrows(BankException::class.java) { runTest { bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null) } }
        assertEquals("Enable Banking answered 400 ASPSP_ERROR", refusal.message)

        answer("<html>", status = 502)
        val failure = assertThrows(BankException::class.java) { runTest { bank.banks() } }
        assertEquals("Enable Banking answered 502", failure.message)

        answer("""{"transactions": [{"name": "JAN KOWALSKI"}]}""")
        val nonsense = assertThrows(IOException::class.java) { runTest { bank.transactions("u1", TODAY, mayBeTooLongAgo = false, userAddress = null) } }
        assertFalse(nonsense.stackTraceToString().contains("KOWALSKI"))
    }

    @Test
    fun `signs a token that is valid for five minutes`() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val now = Instant.parse("2026-12-25T12:00:00Z")

        val token = bankToken("my-application", now) { content ->
            Signature.getInstance("SHA256withRSA").run {
                initSign(keys.private)
                update(content)
                sign()
            }
        }

        val (header, claims, signature) = token.split(".")
        assertEquals("""{"typ":"JWT","alg":"RS256","kid":"my-application"}""", decode(header).decodeToString())
        assertEquals(
            """{"iss":"enablebanking.com","aud":"api.enablebanking.com","iat":${now.epochSecond},"exp":${now.epochSecond + 300}}""",
            decode(claims).decodeToString(),
        )
        Signature.getInstance("SHA256withRSA").run {
            initVerify(keys.public)
            update("$header.$claims".toByteArray())
            assertTrue(verify(decode(signature)))
        }
    }

    private fun payment(day: String) =
        """{"transaction_amount": {"currency": "PLN", "amount": "7"}, "credit_debit_indicator": "DBIT", "status": "BOOK", "booking_date": "$day"}"""

    private fun decode(text: String) = Base64.getUrlDecoder().decode(text)

    private fun answer(body: String, status: Int = 200) = server.enqueue(MockResponse(status, body = body.trimIndent()))
}
