@file:UseSerializers(InstantAsText::class, LocalDateAsText::class, AmountAsNumber::class)

package io.github.filipbe.besave.orders

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.paymentServiceIn
import io.github.filipbe.besave.ledger.AmountAsNumber
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.merchants.nameId
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** What one online payment was for, as emails say, or which one the money came back from. It has the [id] of its Bank Transaction. */
@Serializable
data class Order(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    /** Who got the money. Their amounts add up to what was paid. Empty if money came back. */
    val sellers: List<Seller>,
    /** Null unless money came back. */
    val refundOf: OriginalPayment?,
    /** The emails that it comes from, see [Email.source]. Each email belongs to one payment. */
    val sources: Set<String>,
    override val savedBy: String,
    override val savedAt: Instant,
) : Dated

@Serializable
data class Seller(val name: String, val amountPLN: BigDecimal, val items: List<Item>)

/** What was bought, or what a Payment Notice says that the payment was for. */
@Serializable
data class Item(
    val name: String,
    val quantity: Int = 1,
    /** For all of them together. Null in a Payment Notice, which may give no more than the number of an order. */
    val amountPLN: BigDecimal? = null,
)

/** The payment that money came back from. */
@Serializable
data class OriginalPayment(val amountPLN: BigDecimal, val date: LocalDate)

/** Whether it lists the products, and not only what a Payment Notice says. */
val Order.saysWhatWasBought get() = sellers.any { seller -> seller.items.any { it.amountPLN != null } }

/** Whether it says no more than that Allegro got the money. Allegro's own email says who really did. */
val Order.namesOnlyAllegro get() = !saysWhatWasBought && sellers.size == 1 && paymentServiceIn(sellers.single().name) == ALLEGRO

/** The Order of each Bank Transaction. One that says more than Allegro's name wins, then one that a User picked, and then the latest. */
fun Ledger.latestOrders(): Map<String, Order> = orderVersions.groupBy { it.id }
    .mapValues { (_, versions) -> versions.maxWith(compareBy<Order>({ !it.namesOnlyAllegro }, { it.savedBy != BESAVE }).then(latestLast)) }

/** Who got or sent the money: the only seller in its Order, or else whom the bank names. */
fun Ledger.nameOf(bankTransaction: BankTransaction): String =
    orders[bankTransaction.id]?.sellers?.singleOrNull()?.name ?: bankTransaction.name

/** The sellers who share a payment, or none if one got all of it. */
fun Ledger.sellersSharing(bankTransaction: BankTransaction): List<Seller> {
    val sellers = orders[bankTransaction.id]?.sellers.orEmpty()
    val addUp = bankTransaction.amountPLN != null && sellers.sumOf { it.amountPLN }.compareTo(bankTransaction.amountPLN) == 0
    return if (sellers.size > 1 && addUp) sellers else emptyList()
}

/** The id of the Part that a [seller] gets of a payment. It tells later which seller the Part is about. */
fun partIdOf(bankTransactionId: String, seller: Seller) = idFrom("part", bankTransactionId, nameId(seller.name))

/** What the Order calls the seller that a Part is about, or empty if a User added the Part. */
fun Ledger.sellerOfPart(bankTransactionId: String?, partId: String): String =
    if (bankTransactionId == null) "" else orders[bankTransactionId]?.sellers?.find { partIdOf(bankTransactionId, it) == partId }?.name.orEmpty()
