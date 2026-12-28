package io.github.filipbe.besave

import android.app.PendingIntent
import android.content.Intent
import io.github.filipbe.besave.orders.Gmail
import io.github.filipbe.besave.orders.GmailAccess
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest

/** An email as far as a search looks at it. [text] holds its amounts as they are written there. */
data class Email(val from: String, val text: String, val arrivedOn: LocalDate)

/** Stands in for Google's permission and for a mailbox at Gmail, which gives only one result on a page. */
class FakeGmail : GmailAccess, AutoCloseable {
    private val server = MockWebServer()

    val emails = mutableListOf<Email>()

    /** What Google does when asked for a token or a page, instead of answering. */
    var failure: IOException? = null

    /** What Google waits for before it gives a token. */
    var delay: CompletableDeferred<Unit>? = null

    /** Whether the User has given the permission, and Google has not ended it. */
    var allowed = false

    /** Google's page. Without one, the User allows it at once. */
    var page: PendingIntent? = null

    /** How many requests Gmail still answers before it refuses. */
    var requestsUntilRefusal = Int.MAX_VALUE

    /** The addresses for which BeSave ended the permission. */
    val revoked = mutableListOf<String>()

    /** What was searched for. */
    val searches = mutableListOf<String>()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request)
        }
        server.start()
    }

    fun on(phoneFolder: File) = Gmail(phoneFolder, this, server.url("/"), Dispatchers.Unconfined)

    override suspend fun token(): String? {
        delay?.await()
        failure?.let { throw it }
        return "token".takeIf { allowed }
    }

    override suspend fun page(): PendingIntent? {
        failure?.let { throw it }
        return page.also { if (it == null) allowed = true }
    }

    override fun isAllowed(answer: Intent?) = (answer != null).also { allowed = it }

    override suspend fun forget(token: String) {}

    override suspend fun revoke(address: String) {
        revoked += address
        allowed = false
    }

    private fun answer(request: RecordedRequest): MockResponse {
        if (requestsUntilRefusal-- <= 0) return MockResponse(403, body = """{"error":{"message":"private","errors":[{"reason":"accessNotConfigured"}]}}""")
        val path = request.url.encodedPath.removePrefix("/gmail/v1/users/me/")
        return when {
            path == "profile" -> MockResponse(body = """{"emailAddress":"anna@gmail.example"}""")
            path == "messages" -> search(request.url.queryParameter("q")!!, request.url.queryParameter("pageToken")?.toInt() ?: 0)
            else -> {
                val arrivedAt = emails[path.removePrefix("messages/").toInt()].arrivedOn.atTime(12, 0).atZone(ZoneId.of("Europe/Warsaw")).toInstant()
                MockResponse(body = """{"internalDate":"${arrivedAt.toEpochMilli()}"}""")
            }
        }
    }

    private fun search(text: String, page: Int): MockResponse {
        searches += text
        val from = Regex("from:(\\S+)").find(text)?.groupValues?.get(1).orEmpty()
        val amounts = Regex("\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
        val (after, before) = listOf("after", "before").map { Instant.ofEpochSecond(Regex("$it:(\\d+)").find(text)!!.groupValues[1].toLong()) }
        val ids = emails.indices.filter { id ->
            val email = emails[id]
            val arrivedAt = email.arrivedOn.atTime(12, 0).atZone(ZoneId.of("Europe/Warsaw")).toInstant()
            from in email.from && amounts.any { it in email.text } && arrivedAt >= after && arrivedAt < before
        }
        if (ids.isEmpty()) return MockResponse(body = """{"resultSizeEstimate":0}""")
        val next = if (page < ids.lastIndex) ""","nextPageToken":"${page + 1}"""" else ""
        return MockResponse(body = """{"messages":[{"id":"${ids[page]}","threadId":"1"}]$next}""")
    }

    override fun close() = server.close()
}
