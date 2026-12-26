package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.transactions.Direction
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset

/** A booked movement of money as the bank reports it today, before BeSave knows whether it is new. */
data class Reported(
    val reference: String?,
    val direction: Direction,
    val amount: BigDecimal,
    val currency: String,
    val bookedOn: LocalDate,
    val paidOn: LocalDate,
    val name: String,
    val otherAccount: String?,
    val description: String,
)

/** A bank may use one reference for several movements, such as a transfer and its fee, or both sides of an exchange. */
private data class Key(
    val reference: String,
    val direction: Direction,
    val amount: BigDecimal,
    val currency: String,
    val bookedOn: LocalDate,
)

private val Reported.key get() = reference?.let { Key(it, direction, amount, currency, bookedOn) }
private val BankTransaction.key get() = reference?.let { Key(it, direction, amount, currency, bookedOn) }

/**
 * What the bank [reported] and is not among the [stored] Bank Transactions of the same Bank Account.
 *
 * Banks may change a reference later. So a stored one whose reference is no longer reported explains one with
 * a new reference and the same day, amount and direction. It explains only one, so that equal payments stay separate.
 */
fun newBankTransactions(stored: Collection<BankTransaction>, reported: List<Reported>, startsOn: LocalDate): List<Reported> {
    val relevant = reported.filter { it.amount.signum() != 0 && it.bookedOn >= startsOn }
    val storedKeys = stored.mapNotNull { it.key }.toSet()
    val reportedKeys = relevant.mapNotNull { it.key }.toSet()

    val unknown = relevant.filter { it.key == null || it.key !in storedKeys }.distinctBy { it.key ?: Any() }
    val unexplained = stored.filter { it.key == null || it.key !in reportedKeys }.toMutableList()

    fun isExplained(new: Reported, isSame: (BankTransaction) -> Boolean): Boolean {
        val explanation = unexplained.find { it.isLike(new) && isSame(it) }
        return unexplained.remove(explanation)
    }
    return unknown
        .filterNot { new -> isExplained(new) { isSameName(it.name, new.name) } }
        .filterNot { new -> isExplained(new) { true } }
}

private fun BankTransaction.isLike(new: Reported) =
    bookedOn == new.bookedOn && amount.compareTo(new.amount) == 0 && currency == new.currency && direction == new.direction

/**
 * Turns [new] ones into Bank Transactions, the same ones on every phone.
 * They count as saved when their booking day began, so any User's decision is later than any phone's import.
 */
fun toBankTransactions(
    new: List<Reported>,
    bankAccountId: String,
    stored: Set<String>,
    amountPLN: (Reported) -> BigDecimal?,
): List<BankTransaction> {
    val taken = stored.toMutableSet()
    return new.map { reported ->
        val start = reported.bookedOn.atStartOfDay().toInstant(ZoneOffset.UTC)
        val content = BankTransaction(
            id = reported.ids(bankAccountId).first(taken::add),
            version = "",
            replaces = null,
            addedAt = start,
            bankAccountId = bankAccountId,
            reference = reported.reference,
            direction = reported.direction,
            amount = reported.amount,
            currency = reported.currency,
            amountPLN = amountPLN(reported),
            date = reported.paidOn,
            bookedOn = reported.bookedOn,
            name = reported.name,
            otherAccount = reported.otherAccount,
            description = reported.description,
            dismissed = false,
            savedBy = BESAVE,
            savedAt = start,
        )
        content.copy(version = idFrom(content))
    }
}

/** Equal payments without a reference are told apart only by how many there are. */
private fun Reported.ids(bankAccountId: String): Sequence<String> = generateSequence(1) { it + 1 }.map { count ->
    idFrom(bankAccountId, reference ?: name, direction, amount, currency, bookedOn, count)
}
