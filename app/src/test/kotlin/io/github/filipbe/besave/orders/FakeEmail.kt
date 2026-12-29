package io.github.filipbe.besave.orders

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Base64
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** A made-up email, as Gmail keeps it. Without [results], Gmail found a valid signature of [signedBy]. */
data class FakeEmail(
    val from: String,
    val html: String,
    val arrivedOn: LocalDate,
    val subject: String = "Made up",
    val signedBy: String? = from.substringAfterLast('@').trim('>'),
    val messageId: String = "<${from.hashCode()}.${html.hashCode()}.$arrivedOn@example>",
    val results: List<String>? = null,
    val headers: List<Pair<String, String>> = emptyList(),
) {
    val arrivedAt: Instant = arrivedOn.atTime(LocalTime.NOON).atZone(POLAND).toInstant()

    fun toAnswer(): JsonObject = buildJsonObject {
        put("internalDate", "${arrivedAt.toEpochMilli()}")
        putJsonObject("payload") {
            put("mimeType", "multipart/alternative")
            putJsonArray("headers") {
                val all = (results ?: listOf(resultsFor(signedBy))).map { "Authentication-Results" to it } + headers + listOf("From" to from, "Subject" to subject, "Message-Id" to messageId)
                for ((name, value) in all) addJsonObject {
                    put("name", name)
                    put("value", value)
                }
            }
            putJsonArray("parts") {
                addJsonObject {
                    put("mimeType", "text/html")
                    putJsonObject("body") { put("data", Base64.getUrlEncoder().encodeToString(html.toByteArray())) }
                }
            }
        }
    }

    fun toJson() = toAnswer().toString()

    fun toEmail() = emailFrom(toAnswer())!!
}

/** What Gmail writes above everything else. */
fun resultsFor(signedBy: String?) = "mx.google.com;\r\n       " +
    (if (signedBy == null) "dkim=none" else "dkim=pass header.i=@$signedBy header.s=key1 header.b=AbC1dEf/") +
    ";\r\n       spf=pass (google.com: domain of bounce@example.com designates 192.0.2.1 as permitted sender) smtp.mailfrom=bounce@example.com"

/** One of Allegro's Orders: a seller, the price with the delivery, and the products. */
data class Basket(val seller: String, val price: String, val products: List<Triple<String, Int, String>>)

fun basket(seller: String, price: String, product: String = "Rzecz od $seller") = Basket(seller, price, listOf(Triple(product, 1, price)))

/** Allegro's email: structured data for each seller, and the paid amount only in the text. */
fun allegroEmail(paid: String, vararg baskets: Basket, day: LocalDate, from: String = "Allegro <powiadomienia@allegro.pl>"): FakeEmail {
    val orders = baskets.joinToString(",") { basket ->
        val offers = basket.products.joinToString(",") { (name, quantity, price) ->
            """{"@type":"Offer","itemOffered":{"@type":"Product","name":"$name"},"price":"$price","priceCurrency":"PLN","eligibleQuantity":{"@type":"QuantitativeValue","value":"$quantity"}}"""
        }
        """{"@context":"http://schema.org","@type":"Order","seller":{"@type":"Organization","name":"${basket.seller}"},
            "customer":{"@type":"Person","name":"Jan Zmyślony"},"orderNumber":"made-up","price":"${basket.price}","priceCurrency":"PLN","acceptedOffer":[$offers]}"""
    }
    val html = """<html><head><style>p { color: red }</style><script type="application/ld+json">[$orders]</script></head><body>
        <p>Cześć Jan,</p><div>kupiłeś, a sprzedający otrzymali Twoją wpłatę.</div>
        <table><tr><td>Razem z dostawą</td><td><span>$paid zł</span></td></tr></table>
        <h2>Płatność</h2><p>${paid.dropLast(3)},<span>${paid.takeLast(2)}&nbsp;zł</span></p><p>przekazana dzisiaj</p>
        <h2>Dane odbiorcy przesyłki</h2><p>Jan Zmyślony<br>ul. Wymyślona 1, 00-000 Nigdzie<br>+48 500 000 000</p></body></html>"""
    return FakeEmail(from, html, day, subject = "Kupiłeś i zapłaciłeś")
}

/** PayU's Payment Notice. */
fun payUNotice(paid: String, payee: String, day: LocalDate, description: String = "Zamówienie 12/3", from: String = "PayU <noreply@payu.com>") = FakeEmail(
    from,
    """<html><body><p>Dzień dobry,</p><p>zarejestrowaliśmy zlecenie płatności dla <b>$payee</b> (<a href="https://shop.example">https://shop.example</a>).</p>
        <p>Szczegóły operacji:</p><div>Numer transakcji: 1</div><div>Opis płatności: $description</div><div><b>Kwota:</b> $paid PLN</div>
        <div>Kwota po przewalutowaniu: -</div><div>Data transakcji: $day 10:00:00</div></body></html>""",
    day,
    subject = "Sprawdź status swojej płatności (1)",
)

/** PayU's email about money that goes back. */
fun payURefundNotice(refunded: String, paid: String, paidOn: LocalDate, day: LocalDate) = FakeEmail(
    "PayU <noreply@payu.com>",
    """<p>zleciliśmy zwrot Twojej płatności.</p><p>Szczegóły zwrotu:</p><p>Zwracana kwota: $refunded PLN<br>Data zwrotu: $day<br>Opis zwrotu: Uznanie 1</p>
        <p>Szczegóły płatności, której dotyczy zwrot:</p><p>Kwota płatności: $paid PLN<br>Data płatności: $paidOn<br>Odbiorca płatności: shop.example</p>""",
    day,
    subject = "PayU - Zwrot środków",
)

/** The email of a shop, in a layout of its own. */
fun shopEmail(paid: String, product: String, day: LocalDate, from: String = "Buty i spółka <sklep@buty.example>") =
    FakeEmail(from, "<h1>Dziękujemy</h1><script>steal()</script><img src=\"https://tracker.example/1.gif\"><p>$product</p><p>Razem: $paid zł</p>", day, subject = "Twoje zamówienie")
