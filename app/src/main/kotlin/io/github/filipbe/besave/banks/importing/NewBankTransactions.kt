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
    /** See [BankTransaction.merchantCategoryCode]. */
    val merchantCategoryCode: String? = null,
    /** What the bank calls it when asked for more, or null if it cannot be asked. It may change, so it stays the last one here. */
    val detailsId: String? = null,
)

/** What the bank reports about an account. */
data class Report(
    val transactions: List<Reported>,
    /** The day since which the bank left nothing out. */
    val completeSince: LocalDate,
    /** Whether the bank also reported something without a day, which BeSave cannot import. */
    val hasUndated: Boolean = false,
)

/**
 * What the bank booked [since] a day and is not among the [stored] Bank Transactions of the same Bank Account.
 *
 * Each stored one explains one that the bank reports with the same amount and direction, so that BeSave always has as
 * many equal payments as the bank. A bank may use one reference for several of them. It may also correct a booking day
 * or change a reference later, so what is left over then needs only the same reference or the same day.
 */
fun newBankTransactions(stored: Collection<BankTransaction>, report: Report, since: LocalDate): List<Reported> {
    val unexplained = stored.toMutableList()

    fun List<Reported>.unlessStored(isSame: (BankTransaction, Reported) -> Boolean) = filterNot { new ->
        unexplained.remove(unexplained.find { it.isLike(new) && isSame(it, new) })
    }
    return report.transactions
        .unlessStored { old, new -> old.reference == new.reference && old.bookedOn == new.bookedOn && old.hasDetailsOf(new) }
        .unlessStored { old, new -> old.hasReferenceOf(new) && old.bookedOn == new.bookedOn }
        .filter { it.amount.signum() != 0 && it.bookedOn >= since }
        .unlessStored { old, new -> old.hasReferenceOf(new) && old.bookedOn >= report.completeSince }
        .unlessStored { old, new -> old.bookedOn == new.bookedOn && isSameName(old.name, new.name) }
        .unlessStored { old, new -> old.bookedOn == new.bookedOn }
}

fun BankTransaction.isLike(new: Reported) =
    amount.compareTo(new.amount) == 0 && currency == new.currency && direction == new.direction

fun BankTransaction.hasReferenceOf(new: Reported) = reference != null && reference == new.reference

private fun BankTransaction.hasDetailsOf(new: Reported) =
    name == new.name && otherAccount == new.otherAccount && description == new.description && date == new.paidOn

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
    // Banks may list equal payments in any order, and the first one gets the first id.
    return new.sortedBy { it.toString() }.map { reported ->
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
            merchantCategoryCode = reported.merchantCategoryCode,
        )
        content.copy(version = idFrom(content))
    }
}

/** Equal payments with one reference, or without any, are told apart only by how many there are. */
private fun Reported.ids(bankAccountId: String): Sequence<String> = generateSequence(1) { it + 1 }.map { count ->
    idFrom(bankAccountId, reference ?: name, direction, amount, currency, bookedOn, count)
}
