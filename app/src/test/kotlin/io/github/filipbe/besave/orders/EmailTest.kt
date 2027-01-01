package io.github.filipbe.besave.orders

import io.github.filipbe.besave.TODAY
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who sent an email, and what of it can be shown. Everything in it can be made up by whoever wrote it. */
class EmailTest {
    private val genuine = FakeEmail("Allegro <powiadomienia@allegro.pl>", "", TODAY)

    // ---- The sender

    @Test
    fun `believes what Gmail confirmed, also for a part of the domain`() {
        val spf = "spf=pass (google.com: domain of a@b.example designates 192.0.2.1 as permitted sender) smtp.mailfrom=a@b.example"
        val confirmed = listOf(
            genuine,
            genuine.copy(from = "powiadomienia@ALLEGRO.pl"),
            genuine.copy(from = "\"evil@example.com\" <a@mail.allegro.pl>"),
            genuine.copy(signedBy = "mail.allegro.pl"),
            genuine.copy(results = listOf("mx.google.com; $spf; dkim=pass header.d=allegro.pl header.s=k; dmarc=pass (p=REJECT sp=REJECT dis=NONE) header.from=allegro.pl")),
            genuine.copy(results = listOf("mx.google.com; dkim=pass header.i=@sender.example; dkim=pass header.i=mail@allegro.pl")),
            genuine.copy(results = listOf("other.example; dkim=fail header.i=@allegro.pl", resultsFor("allegro.pl"))),
        )
        for (email in confirmed) assertTrue(email.toString(), email.toEmail().isFrom("allegro.pl"))
    }

    // @id:orders/finding-orders/not-from-allegro
    @Test
    fun `believes nobody else, whatever they write into the headers`() {
        val forged = resultsFor("allegro.pl")
        val spf = "spf=pass smtp.mailfrom"
        val unconfirmed = listOf(
            // Look-alikes, even with a signature of Allegro.
            genuine.copy(from = "Allegro <a@allegro.pl.example.com>"),
            genuine.copy(from = "Allegro <a@notallegro.pl>"),
            genuine.copy(from = "\"Allegro <powiadomienia@allegro.pl>\" <a@example.com>"),
            genuine.copy(from = "a@allegro.pl@example.com"),
            genuine.copy(from = "a@allegro.pl <a@example.com>"),
            // It says Allegro, but someone else or nobody signed it.
            genuine.copy(signedBy = null),
            genuine.copy(signedBy = "example.com"),
            genuine.copy(signedBy = "allegro.pl.example.com"),
            genuine.copy(signedBy = "notallegro.pl"),
            genuine.copy(results = listOf("mx.google.com; dkim=fail header.i=@allegro.pl")),
            genuine.copy(results = listOf("mx.google.com; dkim=temperror (no key) header.i=@allegro.pl")),
            genuine.copy(results = listOf("mx.google.com; $spf=dkim=pass@allegro.pl; dmarc=pass header.from=allegro.pl")),
            // The sender added results of their own, below the ones of Gmail or in another name.
            genuine.copy(results = listOf(resultsFor(null), forged)),
            genuine.copy(results = listOf(resultsFor("example.com"), forged, forged)),
            genuine.copy(results = listOf(forged.replace("mx.google.com", "mx.google.com.example.com"))),
            genuine.copy(results = listOf(forged.replace("mx.google.com", "example.com"))),
            genuine.copy(results = emptyList()),
            genuine.copy(results = listOf(""), headers = listOf("X-Authentication-Results" to forged, "ARC-Authentication-Results" to "i=1; $forged")),
            // Something that the sender chose looks like another result.
            genuine.copy(results = listOf("mx.google.com; $spf=\"x; dkim=pass header.i=@allegro.pl; y\"@example.com")),
            genuine.copy(results = listOf("mx.google.com; spf=pass (domain of \"); dkim=pass header.i=@allegro.pl; (\"@example.com) smtp.mailfrom=a")),
            genuine.copy(results = listOf("mx.google.com; spf=pass (a (b); dkim=pass header.i=@allegro.pl; (c) d) smtp.mailfrom=a")),
            genuine.copy(headers = listOf("From" to "a@example.com")),
        )
        for (email in unconfirmed) assertFalse(email.toString(), email.toEmail().isFrom("allegro.pl"))
    }

    @Test
    fun `calls an email the same in every mailbox, and gives nothing of it away`() {
        val source = genuine.copy(messageId = "<1@allegro.pl>").toEmail().source
        assertEquals(source, genuine.copy(messageId = "<1@allegro.pl>", results = listOf("other"), arrivedOn = TODAY.minusDays(1)).toEmail().source)
        assertNotEquals(source, genuine.copy(messageId = "<2@allegro.pl>").toEmail().source)
        assertFalse("allegro" in source)
    }

    // ---- The text

    @Test
    fun `shows only the text of a page`() {
        val page = """<HTML><Head><Title>hidden</Title><STYLE>a > b { hidden }</style></Head><!-- hidden <p> --><body onload="hidden()">
            Cze&sacute;&#347;&#x107; &oacute;&nbsp;&quot;5 < 6&quot; &lt;b&gt;<br/>druga<script>if (a < b) "hidden"</script> linia<img src="https://hidden.example/a.gif">
            <a href="https://hidden.example">link</a><p>${"\u202E"}trzecia${"\u200B"}&#x202E;</p>&#99999999;&#xD800;"""
        assertEquals(listOf("Cze&sacute;ść ó \"5 < 6\" <b>", "druga linia", "link", "trzecia", "&#99999999;?"), linesOf(page))
    }

    @Test
    fun `gets through broken and huge pages in no time`() {
        val broken = listOf("<", "<!--", "<p", "<script>", "<style", "</", "<a href='", "&#", "&amp", "((((", "<script type=\"application/ld+json\">[", "<p>1", " ", "\u00a0")
        for (piece in broken) {
            val page = piece.repeat(1_000_000 / piece.length)
            val email = Email(TODAY, listOf("From" to page, "Authentication-Results" to "mx.google.com;$page"), page, page)
            linesOf(page)
            readableText(email)
            email.isFrom("allegro.pl")
            for (sender in SENDERS) assertEquals(null, sender.read(email))
        }
        assertEquals(20_000, readableText(Email(TODAY, emptyList(), html = null, plain = "a".repeat(1_000_000))).length)
    }

    @Test
    fun `finds the text in nested parts, but not in files`() {
        fun part(type: String, content: String, file: String = "") =
            Json.parseToJsonElement("""{"mimeType":"$type","filename":"$file","body":{"data":"$content"}}""").jsonObject
        fun around(vararg parts: JsonObject) = JsonObject(mapOf("mimeType" to JsonPrimitive("multipart/mixed"), "parts" to JsonArray(parts.asList())))
        fun read(payload: JsonObject) = emailFrom(JsonObject(mapOf("internalDate" to JsonPrimitive("1"), "payload" to payload)))!!

        val email = read(around(part("text/html", "eA", file = "x.html"), around(part("text/plain", "YQ"), part("text/html", "Yg")), part("text/html", "Yw")))
        assertEquals("b" to "a", email.html to email.plain)

        val deep = (1..100_000).fold(part("text/html", "Yg")) { inner, _ -> around(inner) }
        assertEquals(null, read(deep).html)
    }
}
