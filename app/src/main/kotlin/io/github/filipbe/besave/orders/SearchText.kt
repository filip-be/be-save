package io.github.filipbe.besave.orders

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** The Users' banks and shops count their days here. */
val POLAND: ZoneId = ZoneId.of("Europe/Warsaw")

/**
 * Finds the emails with an [amount] that arrived on these [days], in Gmail's search language. The [sender] is
 * a domain, or several as `(allegro.pl OR payu.com)`.
 */
fun searchText(amount: BigDecimal, days: ClosedRange<LocalDate>, sender: String? = null): String {
    // Gmail would take plain dates in Pacific time.
    val start = days.start.atStartOfDay(POLAND).toEpochSecond()
    val end = days.endInclusive.plusDays(1).atStartOfDay(POLAND).toEpochSecond()
    val anyAmount = spellings(amount).joinToString(" OR ", "(", ")") { "\"$it\"" }
    return listOfNotNull(sender?.let { "from:$it" }, anyAmount, "after:$start", "before:$end").joinToString(" ")
}

/** 1234.56 can also be 1234,56 or 1 234,56 or 1 234.56. */
private fun spellings(amount: BigDecimal): Set<String> {
    val grouped = "%,.2f".format(Locale.ROOT, amount.setScale(2, RoundingMode.HALF_UP)).replace(',', ' ')
    return listOf(grouped.replace(" ", ""), grouped).flatMap { listOf(it.replace('.', ','), it) }.toSet()
}
