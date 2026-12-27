@file:UseSerializers(InstantAsText::class)

package io.github.filipbe.besave.banks

import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Version
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Its [id] comes from the account itself, so that it is one Bank Account whoever connects it. */
@Serializable
data class BankAccount(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val bank: String,
    val name: String,
    /** As [accountNumber] writes it, or null if the bank does not say. */
    val number: String?,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

/** Banks write the same Polish account number with or without spaces and the country. */
fun accountNumber(text: String): String = text.filterNot { it.isWhitespace() }.uppercase().replace(Regex("""^PL(?=\d{26}$)"""), "")
