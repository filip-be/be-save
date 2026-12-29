package io.github.filipbe.besave.orders

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.paymentServiceIn
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.isNewName
import io.github.filipbe.besave.merchants.isSimilarName
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.PLN
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The days on which Allegro or a Payment Service writes about it. Money back can take days to arrive. */
val BankTransaction.noticeDays: ClosedRange<LocalDate>
    get() = date.minusDays(if (direction == Direction.In) 14 else 3)..date.plusDays(1)

/** The days on which a shop writes about it. Some write only when they send the goods. */
val BankTransaction.shopEmailDays: ClosedRange<LocalDate> get() = date.minusDays(3)..date.plusDays(14)

/** Who may have written about it. Only PayU's emails about money back are known, and nobody writes more than an Order says already. */
fun Ledger.sendersAbout(bankTransaction: BankTransaction): List<Sender> {
    val order = orders[bankTransaction.id]
    if (bankTransaction.currency != PLN || order != null && !order.namesOnlyAllegro) return emptyList()
    val name = nameOf(bankTransaction)
    val senders = SENDERS.filter { name.isBlank() || it.service == paymentServiceIn(name) }
    return when (bankTransaction.direction) {
        Direction.Out -> senders
        Direction.In -> senders.filter { name.isNotBlank() && it.service == "PayU" }
    }
}

/** Whether only the email of a shop can say what was bought. */
fun Ledger.needsShopEmail(bankTransaction: BankTransaction): Boolean {
    val name = nameOf(bankTransaction)
    return bankTransaction.direction == Direction.Out && bankTransaction.currency == PLN &&
        orders[bankTransaction.id]?.saysWhatWasBought != true && (name.isBlank() || isNewName(name) || alwaysAsks(name))
}

fun PaymentEmail.fits(bankTransaction: BankTransaction) =
    amountPLN.compareTo(bankTransaction.amount) == 0 && (refundOf != null) == (bankTransaction.direction == Direction.In)

/**
 * Whether what [sender] wrote on [day] can also be about another payment than [bankTransaction], also about one that a
 * User has decided without it, or one whose Order says the same, because services can write twice. For some payments,
 * the bank names the Merchant and not the Payment Service.
 */
fun Ledger.fitsAnother(email: PaymentEmail, bankTransaction: BankTransaction, sender: Sender, day: LocalDate): Boolean {
    fun isAtItsSeller(it: BankTransaction) = it.id !in orders && email.sellers.any { seller -> isSimilarName(it.name, seller.name) }

    fun isSaidOf(it: BankTransaction) = orderVersions.any { order -> order.id == it.id && order.sellers == email.sellers && order.refundOf == email.refundOf }

    return bankTransactions.values.any {
        it.id != bankTransaction.id && it.direction == bankTransaction.direction && it.amount.compareTo(bankTransaction.amount) == 0 &&
            day in it.noticeDays && (mayBeAbout(it, sender) || isAtItsSeller(it) || isSaidOf(it))
    }
}

/** Nobody knows yet whether a payment through a Payment Service went to Allegro. */
fun Ledger.mayBeAbout(bankTransaction: BankTransaction, sender: Sender): Boolean {
    val senders = sendersAbout(bankTransaction)
    return sender in senders || sender.service == ALLEGRO && bankTransaction.direction == Direction.Out && senders.isNotEmpty()
}

/** The emails that already belong to a payment. */
val Ledger.usedSources: Set<String> get() = orders.values.flatMap { it.sources }.toSet()

/** What the emails with these [sources] say about a [bankTransaction], as its next Order. It keeps the notice that led to Allegro among its sources. */
fun Ledger.orderFrom(email: PaymentEmail, sources: Set<String>, bankTransaction: BankTransaction, user: String, now: Instant): Order {
    val before = orders[bankTransaction.id]
    return Order(
        id = bankTransaction.id,
        version = newId(),
        replaces = before?.version,
        addedAt = bankTransaction.addedAt,
        sellers = email.sellers,
        refundOf = email.refundOf,
        sources = before?.sources.orEmpty() + sources,
        savedBy = user,
        savedAt = if (before == null) now.truncatedTo(ChronoUnit.MILLIS) else listOf<Dated>(before).nextSavedAt(before.id, now),
    )
}

/** The next Order of a [bankTransaction] after a User has said that the [items] in the email of a shop, with this [source], were bought with it. */
fun Ledger.orderWith(items: List<Item>, source: String, bankTransaction: BankTransaction, user: String, now: Instant): Order {
    val seller = orders[bankTransaction.id]?.sellers?.singleOrNull() ?: Seller(nameOf(bankTransaction), bankTransaction.amount, emptyList())
    return orderFrom(PaymentEmail(bankTransaction.amount, listOf(seller.copy(items = items))), setOf(source), bankTransaction, user, now)
}

/**
 * The Expense that this money came back from, as an email says. Null if there is none, or more than one. The bank can
 * date a payment a few days later than the Payment Service.
 */
fun Ledger.refundedExpense(bankTransaction: BankTransaction): Expense? {
    val original = orders[bankTransaction.id]?.refundOf ?: return null
    val sameAmount = expenses.values.filter { it.amountPLN.compareTo(original.amountPLN) == 0 }
    return sameAmount.filter { it.date == original.date }
        .ifEmpty { sameAmount.filter { it.date in original.date.minusDays(1)..original.date.plusDays(3) } }
        .singleOrNull()
}
