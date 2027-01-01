package io.github.filipbe.besave.orders

import io.github.filipbe.besave.ledger.idFrom
import java.time.Instant
import java.time.LocalDate
import java.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What Gmail calls itself in the headers that it adds. */
private const val GMAIL = "mx.google.com"

// More than any email about a payment has.
private const val MOST_PARTS = 200
private const val LONGEST_TEXT = 2_000_000
private const val DEEPEST_JSON = 200

private val COMMENT = Regex("""\([^()]*\)""")

/**
 * An email, only in memory. Whoever wrote it can put anything into it, so it is never more than text.
 * It is no data class, so that it cannot end up in a log.
 */
class Email(
    val arrivedOn: LocalDate,
    /** From top to bottom. */
    private val headers: List<Pair<String, String>>,
    val html: String?,
    val plain: String?,
) {
    val from get() = header("From").orEmpty()
    val subject get() = header("Subject").orEmpty()

    /** The same in every mailbox, and it gives nothing of the email away. */
    val source get() = idFrom("email", header("Message-ID") ?: headers)

    /** Whether it says that someone at [domain] sent it. Anyone can write that. */
    fun claimsToBeFrom(domain: String) = isWithin(senderDomain(), domain)

    /** Whether Gmail confirms that someone at [domain] sent it, and that nobody changed it on the way. */
    fun isFrom(domain: String) = claimsToBeFrom(domain) && signingDomains().any { isWithin(it, domain) }

    private fun headers(name: String) = headers.filter { it.first.equals(name, ignoreCase = true) }.map { cleanLine(it.second) }

    private fun header(name: String) = headers(name).firstOrNull()

    private fun senderDomain(): String {
        // The name before the address can look like another address.
        val address = headers("From").singleOrNull().orEmpty().substringAfterLast('<')
        return address.substringAfterLast('@', "").trim(' ', '>').lowercase()
    }

    /** The domains whose signature (DKIM) Gmail found valid. */
    private fun signingDomains(): List<String> {
        // A sender can add such headers too, but Gmail puts its own above them.
        val results = headers("Authentication-Results")
            .find { it.substringBefore(';').trim().equals(GMAIL, ignoreCase = true) }
            // Some of it comes from the sender, such as the address for bounces. In quotes, that could look like another result.
            ?.takeUnless { '"' in it || '\\' in it }
            ?.replace(COMMENT, "")
            ?.takeUnless { '(' in it || ')' in it } ?: return emptyList()
        return results.split(';').map { it.trim().split(' ') }
            .filter { it.first() == "dkim=pass" }
            .mapNotNull { result -> result.find { it.startsWith("header.i=") || it.startsWith("header.d=") } }
            .map { it.substringAfter('=').substringAfterLast('@').lowercase() }
    }
}

/** `mail.payu.com` is within `payu.com`, but `payu.com.example.pl` is not. */
private fun isWithin(domain: String, expected: String) = domain == expected || domain.endsWith(".$expected")

/** Reads what Gmail answers, or returns null if that makes no sense. */
fun emailFrom(answer: JsonObject): Email? {
    val payload = answer["payload"] as? JsonObject ?: return null
    val arrivedAt = answer.text("internalDate")?.toLongOrNull() ?: return null
    var html: String? = null
    var plain: String? = null
    val parts = ArrayDeque(listOf(payload))
    var count = 0
    while (parts.isNotEmpty() && count++ < MOST_PARTS) {
        val part = parts.removeFirst()
        if (part.text("filename").isNullOrEmpty()) {
            if (html == null && part.text("mimeType") == "text/html") html = part.content()
            if (plain == null && part.text("mimeType") == "text/plain") plain = part.content()
        }
        parts.addAll(0, (part["parts"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>())
    }
    return Email(
        arrivedOn = Instant.ofEpochMilli(arrivedAt).atZone(POLAND).toLocalDate(),
        headers = (payload["headers"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().map { it.text("name").orEmpty() to it.text("value").orEmpty() },
        html = html,
        plain = plain,
    )
}

private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

/** Gmail has decoded it, whatever the sender used. */
private fun JsonObject.content(): String? = try {
    (get("body") as? JsonObject)?.text("data")?.let { Base64.getUrlDecoder().decode(it).decodeToString().take(LONGEST_TEXT) }
} catch (_: IllegalArgumentException) {
    null
}

/** Reading JSON like that would need more memory than a thread has. */
fun isNestedTooDeeply(json: String): Boolean {
    var depth = 0
    return json.any {
        if (it == '[' || it == '{') depth++ else if (it == ']' || it == '}') depth--
        depth > DEEPEST_JSON
    }
}
