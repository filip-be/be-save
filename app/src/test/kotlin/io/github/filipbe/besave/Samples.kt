package io.github.filipbe.besave

import io.github.filipbe.besave.banks.BankAccount
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.PLN
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val YESTERDAY_NOON: Instant = Instant.parse("2026-12-24T12:00:00Z")
val NOON: Instant = Instant.parse("2026-12-25T12:00:00Z")
val TODAY: LocalDate = LocalDate.parse("2026-12-25")

fun expense(
    amount: String,
    date: LocalDate = TODAY,
    categoryId: String = "ubrania-i-obuwie",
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

fun part(amount: String, categoryId: String, merchant: String = "", id: String = newId()) =
    Part(id, amount.toBigDecimal(), categoryId, merchant, note = "")

fun Expense.dividedInto(vararg parts: Part) = copy(categoryId = null, onlyThis = true, parts = parts.asList())

fun refund(amount: String, of: Expense, date: LocalDate = TODAY, savedAt: Instant = YESTERDAY_NOON, part: Part? = null) = Refund(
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
    partId = part?.id,
)

fun income(
    amount: String,
    date: LocalDate = TODAY,
    categoryId: String = "wynagrodzenie",
    payer: String = "",
    by: String = "Anna",
    savedAt: Instant = YESTERDAY_NOON,
) = Income(
    id = newId(),
    version = newId(),
    replaces = null,
    addedAt = savedAt,
    amountPLN = amount.toBigDecimal(),
    date = date,
    categoryId = categoryId,
    payer = payer,
    note = "",
    savedBy = by,
    savedAt = savedAt,
    deleted = false,
)

fun bankAccount(name: String, number: String? = null, id: String = newId(), by: String = "Anna") =
    BankAccount(id, newId(), replaces = null, bank = "ING", name = name, number = number, savedBy = by, savedAt = YESTERDAY_NOON)

/** A payment as an import saves it, a day before anyone decides about it. */
fun bankTransaction(
    amount: String,
    name: String = "",
    direction: Direction = Direction.Out,
    day: LocalDate = TODAY.minusDays(2),
    reference: String? = newId(),
    amountPLN: String? = amount,
    currency: String = PLN,
    bankAccount: BankAccount? = null,
    otherAccount: String? = null,
    description: String = "",
) = BankTransaction(
    id = newId(),
    version = newId(),
    replaces = null,
    addedAt = day.atStartOfDay().toInstant(ZoneOffset.UTC),
    bankAccountId = bankAccount?.id ?: "account",
    reference = reference,
    direction = direction,
    amount = amount.toBigDecimal(),
    currency = currency,
    amountPLN = amountPLN?.toBigDecimal(),
    date = day,
    bookedOn = day,
    name = name,
    otherAccount = otherAccount,
    description = description,
    dismissed = false,
    savedBy = BESAVE,
    savedAt = day.atStartOfDay().toInstant(ZoneOffset.UTC),
)

/** The starter Categories with these Transactions and Bank Transactions. */
fun ledgerOf(vararg versions: Dated) = starterLedger + ledgerWith(versions.asList())

fun Expense.toDraft() = Ledger().toDraft(this)

/** What the edit form saves, if the User says that it goes from now on. */
fun Ledger.editExpense(expense: Expense, draft: ExpenseDraft, user: String, now: Instant) = decide(expense, newExpense(draft, user, now), now)
