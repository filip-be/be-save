package io.github.filipbe.besave.transactions

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

const val PLN = "PLN"

private val AMOUNT = Regex("""-?\d{1,9}([.,]\d*)?""")

/** Reads what a User typed, with a comma or a dot, or returns null if it is not a number. */
fun parseAmount(text: String): BigDecimal? {
    val compact = text.filterNot { it.isWhitespace() }
    return if (AMOUNT.matches(compact)) compact.replace(',', '.').removeSuffix(".").toBigDecimal() else null
}

fun amountProblem(amount: BigDecimal?): AmountProblem? = when {
    amount == null -> AmountProblem.NotANumber
    amount.signum() <= 0 -> AmountProblem.NotAboveZero
    amount.stripTrailingZeros().scale() > 2 -> AmountProblem.TooManyDecimals
    else -> null
}

/** Amounts in the Ledger always have two decimals. */
fun BigDecimal.toLedgerAmount(): BigDecimal = setScale(2, RoundingMode.UNNECESSARY)

fun BigDecimal.formatPLN(locale: Locale = Locale.getDefault()): String = formatIn(PLN, locale)

fun BigDecimal.formatIn(currency: String, locale: Locale = Locale.getDefault()): String =
    String.format(locale, "%,.2f %s", this, currency)
