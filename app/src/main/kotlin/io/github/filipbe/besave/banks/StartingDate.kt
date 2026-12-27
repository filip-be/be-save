@file:UseSerializers(InstantAsText::class, LocalDateAsText::class)

package io.github.filipbe.besave.banks

import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalDateAsText
import io.github.filipbe.besave.ledger.Version
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** There is only one, so all its versions have this id. */
const val STARTING_DATE_ID = "starting-date"

/** Nothing that a bank booked before this [day] is imported. */
@Serializable
data class StartingDate(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val day: LocalDate,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

/** Returns the new version, to be added to the Ledger. */
fun Ledger.startOn(day: LocalDate, user: String, now: Instant): Ledger {
    val savedAt = if (startingDate == null) now.truncatedTo(ChronoUnit.MILLIS) else startingDateVersions.nextSavedAt(STARTING_DATE_ID, now)
    return Ledger(startingDateVersions = setOf(StartingDate(STARTING_DATE_ID, newId(), startingDate?.version, day, user, savedAt)))
}
