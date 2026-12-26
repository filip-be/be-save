package io.github.filipbe.besave

import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Refund
import java.time.Instant
import java.time.LocalDate

val YESTERDAY_NOON: Instant = Instant.parse("2026-12-24T12:00:00Z")
val NOON: Instant = Instant.parse("2026-12-25T12:00:00Z")
val TODAY: LocalDate = LocalDate.parse("2026-12-25")

fun expense(
    amount: String,
    date: LocalDate = TODAY,
    categoryId: String = "ubrania",
    by: String = "Anna",
    savedAt: Instant = YESTERDAY_NOON,
    id: String = newId(),
) = Expense(
    id = id,
    version = newId(),
    replaces = null,
    addedAt = savedAt,
    amountPLN = amount.toBigDecimal(),
    date = date,
    categoryId = categoryId,
    merchant = "",
    note = "",
    savedBy = by,
    savedAt = savedAt,
    deleted = false,
)

fun refund(amount: String, of: Expense, date: LocalDate = TODAY, savedAt: Instant = YESTERDAY_NOON) = Refund(
    id = newId(),
    version = newId(),
    replaces = null,
    addedAt = savedAt,
    expenseId = of.id,
    amountPLN = amount.toBigDecimal(),
    date = date,
    savedBy = "Anna",
    savedAt = savedAt,
    deleted = false,
)

/** The starter Categories with these Expenses and Refunds. */
fun ledgerOf(expenses: List<Expense>, refunds: List<Refund> = emptyList()) =
    starterLedger + Ledger(expenseVersions = expenses.toSet(), refundVersions = refunds.toSet())

fun ledgerOf(vararg expenses: Expense) = ledgerOf(expenses.toList())
