@file:UseSerializers(InstantAsText::class, LocalDateAsText::class, AmountAsNumber::class)

package io.github.filipbe.besave.banks

import io.github.filipbe.besave.ledger.AmountAsNumber
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.transactions.Direction
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** A decision about it is a Transaction with the same [id]. */
@Serializable
data class BankTransaction(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    override val addedAt: Instant,
    val bankAccountId: String,
    /** What the bank calls it, or null if it gives no number. */
    val reference: String?,
    val direction: Direction,
    val amount: BigDecimal,
    val currency: String,
    /** Null if there is no rate for [currency]. */
    val amountPLN: BigDecimal?,
    /** The day of the payment. */
    val date: LocalDate,
    val bookedOn: LocalDate,
    /** The other side, or empty if the bank does not say. */
    val name: String,
    /** The account of the other side, as [accountNumber] writes it. */
    val otherAccount: String?,
    val description: String,
    val dismissed: Boolean,
    override val savedBy: String,
    override val savedAt: Instant,
    /** What card payments call the kind of the shop, see [kindOfShop]. Null if the bank does not say. */
    val merchantCategoryCode: String? = null,
) : Dated

/** Whether two names mean the same Merchant or Payer. No name is never the same as another. */
fun isSameName(one: String, other: String) = one.isNotBlank() && one.trim().lowercase() == other.trim().lowercase()
