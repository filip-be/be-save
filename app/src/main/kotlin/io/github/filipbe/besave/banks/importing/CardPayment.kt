package io.github.filipbe.besave.banks.importing

import java.time.DateTimeException
import java.time.LocalDate

/** What a bank writes about a card payment only in its text. */
data class CardPayment(val shop: String, val paidOn: LocalDate? = null)

/** Such as `SHOP Z1234 K.1 POL 12,34 PLN 2026-01-02 123456------1234 HOLDER CITY`, as BNP Paribas writes it. */
private val WITH_DETAILS = Regex("""(.+?) [A-Z]{3} \d[\d ]*,\d{2} [A-Z]{3} (\d{4}-\d{2}-\d{2}) \d{6}[-*Xx]+\d{4}\b.*""")

/** The number of a chain's branch, and of the till in it. Without them, all branches are one Merchant. */
private val BRANCH = Regex("""( [A-Z]?\d{3,})?( K\.\d+)?$""")

/** Finds a card payment in what the bank wrote, or returns null rather than guess from a text of another form. */
fun cardPaymentIn(lines: List<String>): CardPayment? =
    lines.firstNotNullOfOrNull(::withDetails) ?: lines.firstNotNullOfOrNull { afterItsKind(it, lines) }

private fun withDetails(line: String): CardPayment? {
    val (shop, day) = WITH_DETAILS.matchEntire(line)?.destructured ?: return null
    val paidOn = try {
        LocalDate.parse(day)
    } catch (_: DateTimeException) {
        return null
    }
    return CardPayment(shop.replace(BRANCH, ""), paidOn)
}

/** Alior writes the kind of a payment twice, once with the shop behind it: `Transakcja kartą debetową, SHOP PL`. */
private fun afterItsKind(line: String, lines: List<String>): CardPayment? = lines
    .firstNotNullOfOrNull { kind -> line.removePrefix("$kind,").takeIf { it != line && it.isNotBlank() } }
    ?.let { CardPayment(it.trim()) }
