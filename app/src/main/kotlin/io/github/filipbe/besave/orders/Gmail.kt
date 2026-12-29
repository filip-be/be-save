package io.github.filipbe.besave.orders

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.settings.triallog.Work
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Together longer than a minute, because Gmail counts what one User may ask for each minute. */
private val WAITS = listOf(1, 2, 4, 8, 16, 32).map { it.seconds }

/** Disconnecting waits no longer than this for Google. */
private val FAREWELL = 10.seconds

private const val UNAUTHORIZED = 401
private const val NOT_FOUND = 404

/** What BeSave makes of an answer that is longer than [LONGEST_ANSWER], in bytes. Pictures and other files are never in it. */
private const val TOO_LARGE = 413
private const val LONGEST_ANSWER = 10_000_000L
private const val TOO_MANY_REQUESTS = 429
private val TOO_FAST = setOf("rateLimitExceeded", "userRateLimitExceeded")

enum class GmailState {
    NotConnected,
    Connected,

    /** The User had allowed it, but Google wants to ask them again. */
    Ended,
}

/** The User has to allow BeSave to read their mail first, or again. */
class GmailNotAllowedException : IOException("Gmail is not connected")

/** Gmail refused. The [reason] is its code, which contains no private data. */
class GmailException(val status: Int, reason: String) : IOException("Gmail answered $status $reason".trim())

/** The [reason] contains no private data either. */
class NonsenseException(reason: String) : IOException("The answer from Gmail makes no sense: $reason")

/** The mailbox of this phone's User. BeSave remembers only whether it is connected, and Google the rest. */
class Gmail(
    folder: File,
    private val access: GmailAccess,
    private val url: HttpUrl,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val http = OkHttpClient()

    /** Exists while Gmail is connected. */
    private val marker = File(folder, "gmail-connected")

    var state by mutableStateOf(GmailState.NotConnected)
        private set

    /** Call it once, before anything else. */
    fun open() {
        if (marker.exists()) state = GmailState.Connected
    }

    /** Returns Google's page where the User allows it, or null if that is not needed. */
    suspend fun connect(): PendingIntent? = access.page().also { if (it == null) remember() }

    /** Takes the User back from Google's page, and returns whether they allowed it. */
    fun finishConnecting(answer: Intent?): Boolean = access.isAllowed(answer).also { if (it) remember() }

    private fun remember() {
        marker.createNewFile()
        state = GmailState.Connected
    }

    /** Finds out whether Gmail really answers, or whether the permission has ended. */
    suspend fun check() {
        try {
            get<JsonObject>("profile", "fields" to "historyId") // Says nothing about the User or their emails.
        } catch (_: GmailNotAllowedException) {
            // The state says so now.
        }
    }

    /** Stops reading at once. It fails if the permission could not be ended at Google too. */
    suspend fun disconnect() {
        if (state == GmailState.NotConnected) return
        marker.delete()
        state = GmailState.NotConnected
        withTimeoutOrNull(FAREWELL) { revoke() } ?: throw IOException("Google did not answer")
    }

    private suspend fun revoke() {
        val token = access.token() ?: return
        val answer = send(urlOf("profile", "fields" to "emailAddress"), token)
        if (answer.status == UNAUTHORIZED) return // The User has already ended it at Google.
        access.revoke(answer.read<ProfileAnswer>().emailAddress)
    }

    /** The ids of all emails that [searchText] finds, except spam and what is in the trash. */
    suspend fun search(searchText: String): List<String> {
        val ids = mutableListOf<String>()
        var next: String? = null
        do {
            val page: MessagesAnswer = TrialLog.timed(Work.SearchGmail) { get("messages", "q" to searchText, "pageToken" to next) }
            ids += page.messages.map { it.id }
            next = page.nextPageToken
        } while (!next.isNullOrEmpty())
        return ids
    }

    /** Null if the email is gone, or if BeSave cannot make anything of it, such as one that is far too long. */
    suspend fun read(id: String): Email? = try {
        val answer: JsonObject = TrialLog.timed(Work.ReadEmail) { get("messages/$id", "format" to "full", "fields" to "internalDate,payload") }
        emailFrom(answer) ?: throw NonsenseException("no email")
    } catch (e: GmailException) {
        if (e.status == NOT_FOUND || e.status == TOO_LARGE) null else throw e
    } catch (_: NonsenseException) {
        null
    }

    private suspend inline fun <reified T> get(path: String, vararg query: Pair<String, String?>): T {
        val target = urlOf(path, *query)
        for (wait in WAITS) {
            val answer = ask(target)
            if (!answer.isTemporary) return answer.read()
            delay(wait)
        }
        return ask(target).read()
    }

    private suspend fun ask(target: HttpUrl): Answer {
        val token = findToken()
        val answer = send(target, token)
        if (answer.status != UNAUTHORIZED) return answer
        // Google Play services do not notice at once that a token is no longer valid.
        access.forget(token)
        return send(target, findToken())
    }

    private suspend fun findToken(): String {
        val token = if (state == GmailState.NotConnected) null else access.token()
        if (state == GmailState.NotConnected) throw GmailNotAllowedException() // Maybe just now.
        state = if (token == null) GmailState.Ended else GmailState.Connected
        return token ?: throw GmailNotAllowedException()
    }

    private fun urlOf(path: String, vararg query: Pair<String, String?>): HttpUrl =
        url.newBuilder().addPathSegments("gmail/v1/users/me/$path").apply {
            for ((name, value) in query) if (value != null) addQueryParameter(name, value)
        }.build()

    private suspend fun send(target: HttpUrl, token: String): Answer = runInterruptible(io) {
        try {
            http.newCall(Request.Builder().url(target).header("Authorization", "Bearer $token").build()).execute()
                .use { if (it.body.source().request(LONGEST_ANSWER + 1)) Answer(TOO_LARGE, "") else Answer(it.code, it.body.string()) }
        } catch (e: IOException) {
            throw NoConnectionException(e)
        }
    }
}

private class Answer(val status: Int, val body: String) {
    /** Gmail's code for why it refused. */
    val reason: String by lazy {
        val refusal = runCatching { json.decodeFromString<RefusalAnswer>(body) }.getOrNull()
        refusal?.error?.errors?.firstOrNull()?.reason.orEmpty()
    }

    val isTemporary get() = status == TOO_MANY_REQUESTS || status >= 500 || reason in TOO_FAST

    /** Says nothing about the answer itself, because it holds the User's private data. */
    inline fun <reified T> read(): T {
        if (status != 200) throw GmailException(status, reason)
        if (isNestedTooDeeply(body)) throw NonsenseException("too deep")
        return try {
            json.decodeFromString<T>(body)
        } catch (e: IllegalArgumentException) {
            throw NonsenseException(e::class.simpleName.orEmpty())
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

// The answers, as far as BeSave needs them.

@Serializable
private data class MessagesAnswer(val messages: List<MessageAnswer> = emptyList(), val nextPageToken: String? = null)

@Serializable
private data class MessageAnswer(val id: String)

@Serializable
private data class ProfileAnswer(val emailAddress: String)

@Serializable
private data class RefusalAnswer(val error: ErrorAnswer)

@Serializable
private data class ErrorAnswer(val errors: List<ReasonAnswer> = emptyList())

@Serializable
private data class ReasonAnswer(val reason: String? = null)
