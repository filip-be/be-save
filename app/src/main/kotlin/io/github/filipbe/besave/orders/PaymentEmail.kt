package io.github.filipbe.besave.orders

import java.math.BigDecimal
import java.time.LocalDate

/** The marketplace that writes itself about who got the money. */
const val ALLEGRO = "Allegro"

private const val LONGEST_NAME = 200
private val AMOUNT = Regex("""(\d{1,3}(?:[ .,]\d{3})+|\d{1,9})[.,](\d{2}) ?(?:PLN|zł)""")
private const val LABEL = """(?:\b(?:tel|telefon|kom|phone|mail|e-mail)\b[.:]* ?)?"""

/** An email address, or a number with at least nine digits, however they are grouped. */
private val CONTACT = Regex("""(?i)$LABEL(?:\S+@\S+|[+(]*\d(?:[ .()/-]{0,2}\d){8,})""")

/** A street or a postcode, and what follows. */
private val ADDRESS = Regex("""(?i)[ ,]*\b(?:ul\.|ulica |\d{2}-\d{3} \p{L}).*""")

/** What an email of Allegro or a Payment Service says about one payment. */
data class PaymentEmail(val amountPLN: BigDecimal, val sellers: List<Seller>, val refundOf: OriginalPayment? = null)

/** Who writes about payments: the Payment Service that the bank names, its domain, and how to [read] what it writes. */
class Sender(val service: String, val domain: String, private val read: (Email) -> PaymentEmail?) {
    /** Null if BeSave does not understand it. */
    fun read(email: Email): PaymentEmail? = read.invoke(email)
        ?.takeIf { it.amountPLN.signum() > 0 && it.sellers.all { seller -> seller.name.isNotBlank() } }
}

val SENDERS = listOf(
    Sender("PayU", "payu.com") { inLines(it, ::readPayURefund) ?: inLines(it, ::readPayU) },
    Sender("Przelewy24", "przelewy24.pl") { inLines(it, ::readPrzelewy24) },
    Sender("Tpay", "tpay.com") { inLines(it, ::readTpay) },
    Sender("Autopay", "autopay.pl") { inLines(it, ::readAutopay) },
    Sender(ALLEGRO, "allegro.pl", ::readAllegro),
)

private fun inLines(email: Email, read: (List<String>) -> PaymentEmail?) = waysToRead(email).firstNotNullOfOrNull(read)

// The Payment Notices. Each service has one layout, in Polish and mostly in English too.

private fun readPayU(lines: List<String>): PaymentEmail? {
    val payee = lines.after("zarejestrowaliśmy zlecenie płatności dla ", "We have registered your payment for ") ?: return null
    // The website follows in brackets.
    val name = if ("(http" in payee) payee.substringBefore("(http") else payee.removeSuffix(".")
    return notice(lines.after("Kwota:", "Amount:"), fee = null, name, lines.after("Opis płatności:", "Payment description:"))
}

/** Only known in Polish. */
private fun readPayURefund(lines: List<String>): PaymentEmail? {
    val refunded = amountIn(lines.after("Zwracana kwota:")) ?: return null
    val paid = amountIn(lines.after("Kwota płatności:")) ?: return null
    val date = lines.after("Data płatności:")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return null
    return PaymentEmail(refunded, emptyList(), OriginalPayment(paid, date))
}

private fun readPrzelewy24(lines: List<String>) = notice(
    amount = lines.after("Kwota transakcji:", "Transaction amount:"),
    fee = lines.after("Dodatkowe opłaty:", "Additional fees:"),
    payee = lines.after("Odbiorca wpłaty:", "Payee:"),
    description = lines.after("Opis:", "Description:"),
)

/** Only known in Polish. */
private fun readTpay(lines: List<String>): PaymentEmail? {
    val booked = lines.after("Poprawnie zaksięgowano płatność za: ") ?: return null
    return notice(
        amount = lines.after("Kwota transakcji:"),
        fee = lines.after("Dodatkowe opłaty:"),
        payee = booked.substringAfterLast(" w: ", "").removeSuffix("."),
        description = booked.substringBeforeLast(" w: "),
    )
}

/** Only known in Polish. */
private fun readAutopay(lines: List<String>) = notice(lines.after("Łączna kwota:"), fee = null, lines.after("Odbiorca:"), description = null)

private fun notice(amount: String?, fee: String?, payee: String?, description: String?): PaymentEmail? {
    val paid = (amountIn(amount) ?: return null) + (amountIn(fee) ?: BigDecimal("0.00"))
    val items = listOfNotNull(description?.let { withoutContacts(it).replace(ADDRESS, "") }?.takeIf { it.any(Char::isLetter) }?.let { Item(it) })
    return PaymentEmail(paid, listOf(Seller(withoutContacts(payee ?: return null), paid, items)))
}

/**
 * What follows one of the [labels], in the same line or else in the next one. Null if there is no such label, or if it
 * is there twice with something else, because a shop can write anything into a description.
 */
private fun List<String>.after(vararg labels: String): String? = labels.firstNotNullOfOrNull { label ->
    indices.filter { this[it].startsWith(label.trim(), ignoreCase = true) }
        .map { index -> this[index].drop(label.trim().length).trim().ifEmpty { getOrNull(index + 1).orEmpty() } }
        .distinct().singleOrNull()
}

/** 1234,56 zł or 1 234.56 PLN. Null if it is anything else, such as another currency. */
fun amountIn(text: String?): BigDecimal? {
    val (whole, decimals) = AMOUNT.matchEntire(text.orEmpty())?.destructured ?: return null
    return BigDecimal(whole.filter(Char::isDigit) + "." + decimals)
}

/** An email address or a phone number in a [text] has no place in the Ledger. BeSave leaves out those that it recognises. */
fun withoutContacts(text: String) = cleanLine(text.take(LONGEST_NAME).replace(CONTACT, " "))

fun nameFrom(text: String) = cleanLine(withoutEntities(text)).take(LONGEST_NAME).trim()
