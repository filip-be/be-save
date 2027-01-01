package io.github.filipbe.besave.orders

import android.app.PendingIntent
import android.content.Intent
import io.github.filipbe.besave.ledger.NoConnectionException
import java.io.IOException
import java.time.LocalDate
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GmailTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val google = FakeAccess()
    private lateinit var gmail: Gmail

    @Before
    fun start() {
        server.start()
        gmail = gmail()
        gmail.open()
        assertEquals(GmailState.NotConnected, gmail.state)
    }

    private fun gmail() = Gmail(folder.root, google, server.url("/"), Dispatchers.Unconfined)

    @After
    fun stop() = server.close()

    @Test
    fun `finds the emails on all pages, also after an empty one`() = runTest {
        gmail.connect()
        answer("""{"messages":[{"id":"a","threadId":"1"},{"id":"b","threadId":"1"}],"nextPageToken":"2"}""")
        answer("""{"resultSizeEstimate":3,"nextPageToken":"3"}""")
        answer("""{"messages":[{"id":"c","threadId":"2"}]}""")

        assertEquals(listOf("a", "b", "c"), gmail.search("\"1,00\""))

        val requests = List(3) { server.takeRequest() }
        assertEquals("/gmail/v1/users/me/messages", requests[0].url.encodedPath)
        assertEquals("Bearer token1", requests[0].headers["Authorization"])
        assertEquals(List(3) { "\"1,00\"" }, requests.map { it.url.queryParameter("q") })
        assertEquals(listOf(null, "2", "3"), requests.map { it.url.queryParameter("pageToken") })
    }

    @Test
    fun `finds nothing`() = runTest {
        gmail.connect()
        answer("""{"resultSizeEstimate":0}""")
        assertEquals(emptyList<String>(), gmail.search("x"))
    }

    @Test
    fun `reads an email, with its day as it is in Poland`() = runTest {
        gmail.connect()
        val data = Base64.getUrlEncoder().withoutPadding().encodeToString("<p>Zażółć ÿ?</p>".toByteArray())
        answer("""{"internalDate":"1798153200000","payload":{"mimeType":"text/html","headers":[{"name":"from","value":"Sklep <a@b.example>"}],"body":{"data":"$data"}}}""")

        val email = gmail.read("a")!! // It came at 23:00 on Christmas Eve in London.
        assertEquals(LocalDate.parse("2026-12-25"), email.arrivedOn)
        assertEquals("Sklep <a@b.example>" to listOf("Zażółć ÿ?"), email.from to waysToRead(email).first())
        assertEquals("GET /gmail/v1/users/me/messages/a?format=full&fields=internalDate%2Cpayload HTTP/1.1", server.takeRequest().requestLine)
    }

    @Test
    fun `leaves out an email that is gone, too long or makes no sense`() = runTest {
        gmail.connect()
        answer(404)
        answer(" ".repeat(10_000_001))
        answer("""{"internalDate":"yesterday","payload":{}}""")
        answer("""{"payload":[]}""")
        answer("not JSON")
        answer("[".repeat(1_000_000))
        repeat(6) { assertNull(gmail.read("a")) }

        // A part that makes no sense is only left out.
        answer("""{"internalDate":"1","payload":{"headers":[1],"parts":[1,{"mimeType":"text/html","body":{"data":"ż"}}]}}""")
        assertNull(gmail.read("a")!!.html)

        answer(403, """{"error":{"errors":[{"reason":"accessNotConfigured"}]}}""")
        assertEquals("Gmail answered 403 accessNotConfigured", fails { gmail.read("a") }.message)
    }

    @Test
    fun `gets a new token if Gmail no longer takes the old one`() = runTest {
        gmail.connect()
        answer(401)
        answer("""{"messages":[{"id":"a"}]}""")

        assertEquals(listOf("a"), gmail.search("x"))
        assertEquals(listOf("Bearer token1", "Bearer token2"), List(2) { server.takeRequest().headers["Authorization"] })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `waits and asks again if Gmail is busy or BeSave asked too much`() = runTest {
        gmail.connect()
        answer(429)
        answer(503)
        answer(403, """{"error":{"errors":[{"domain":"usageLimits","reason":"userRateLimitExceeded"}]}}""")
        answer("""{"messages":[{"id":"a"}]}""")

        assertEquals(listOf("a"), gmail.search("x"))
        assertEquals(7_000, currentTime)
    }

    @Test
    fun `gives up on a page rather than leave it out, and says nothing private`() = runTest {
        gmail.connect()
        answer("""{"messages":[{"id":"a"}],"nextPageToken":"2"}""")
        answer(403, """{"error":{"message":"private","errors":[{"message":"private","reason":"accessNotConfigured"}]}}""")
        assertEquals("Gmail answered 403 accessNotConfigured", fails { gmail.search("x") }.message)

        repeat(7) { answer(500, "private") }
        assertEquals("Gmail answered 500", fails { gmail.search("x") }.message)

        answer("private")
        assertFalse("private" in fails { gmail.search("x") }.message!!)
    }

    @Test
    fun `tells a broken connection from a refusal`() = runTest {
        gmail.connect()
        server.close()
        assertTrue(fails { gmail.search("x") } is NoConnectionException)
        assertEquals(GmailState.Connected, gmail.state)
    }

    @Test
    fun `notices that the permission ended, and goes on once it is back`() = runTest {
        gmail.connect()
        google.allowed = false
        gmail.check()
        assertEquals(GmailState.Ended, gmail.state)
        assertTrue(fails { gmail.search("x") } is GmailNotAllowedException)

        gmail.connect()
        assertEquals(GmailState.Connected, gmail.state)
    }

    @Test
    fun `notices during a search that the User ended the permission at Google`() = runTest {
        gmail.connect()
        google.onForget = { google.allowed = false }
        answer(401)
        assertTrue(fails { gmail.search("x") } is GmailNotAllowedException)
        assertEquals(GmailState.Ended, gmail.state)
    }

    @Test
    fun `remembers the connection, but not after it ended`() = runTest {
        gmail.connect()
        val later = gmail().also { it.open() }
        assertEquals(GmailState.Connected, later.state)

        answer("""{"emailAddress":"anna@gmail.example"}""")
        later.disconnect()
        assertEquals(listOf("anna@gmail.example"), google.revoked)
        assertTrue(folder.root.list()!!.isEmpty())
    }

    @Test
    fun `stops reading at once, even if Google cannot be told`() = runTest {
        for (failure in listOf<suspend () -> Unit>({ throw NoConnectionException(Exception()) }, { awaitCancellation() })) {
            gmail.connect()
            google.onToken = failure
            fails { gmail.disconnect() }
            assertEquals(GmailState.NotConnected, gmail.state)

            google.onToken = {}
            assertTrue(fails { gmail.search("x") } is GmailNotAllowedException)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `has nothing to end if the permission is already over`() = runTest {
        gmail.connect()
        google.allowed = false
        gmail.disconnect()
        google.allowed = true
        gmail.connect()
        answer(401)
        gmail.disconnect()
        assertEquals(emptyList<String>(), google.revoked)
    }

    @Test
    fun `a check that ends late does not bring the connection back`() = runTest {
        gmail.connect()
        google.onToken = {
            google.onToken = { google.allowed = false }
            gmail.disconnect()
            google.allowed = true
        }
        gmail.check()
        assertEquals(GmailState.NotConnected, gmail.state)
    }

    private suspend fun fails(work: suspend () -> Unit): IOException {
        val failure = runCatching { work() }.exceptionOrNull()
        return failure as? IOException ?: throw AssertionError("It did not fail as it should", failure)
    }

    private fun answer(body: String) = server.enqueue(MockResponse(body = body))

    private fun answer(code: Int, body: String = "") = server.enqueue(MockResponse(code, body = body))
}

/** Gives numbered tokens, a new one after each [forget]. */
private class FakeAccess : GmailAccess {
    var allowed = true
    var onToken: suspend () -> Unit = {}
    var onForget = {}
    val revoked = mutableListOf<String>()
    private var tokens = 1

    override suspend fun token(): String? {
        onToken()
        return "token$tokens".takeIf { allowed }
    }

    override suspend fun page(): PendingIntent? = null.also { allowed = true }

    override fun isAllowed(answer: Intent?) = allowed

    override suspend fun forget(token: String) {
        assertEquals("token$tokens", token)
        tokens++
        onForget()
    }

    override suspend fun revoke(address: String) {
        revoked += address
    }
}
