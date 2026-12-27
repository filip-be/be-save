package io.github.filipbe.besave.ledger

import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** One saved version of something in the Ledger. An edit adds a version and never touches the earlier ones. */
interface Version {
    /** Shared by all versions of the same thing. */
    val id: String
    val version: String

    /** The version the User was looking at when they saved this one, or null if they added something new. */
    val replaces: String?
    val savedBy: String
    val savedAt: Instant
}

/** A version of something that happened on a day, kept with others from the month it was added. */
interface Dated : Version {
    /** When its first version was saved. It never changes. */
    val addedAt: Instant
}

/** Stands in [Version.savedBy] for what no User decided. */
const val BESAVE = "BeSave"

fun newId() = UUID.randomUUID().toString()

/** The same on every phone for the same [parts]. */
fun idFrom(vararg parts: Any?) = UUID.nameUUIDFromBytes(parts.joinToString("\n").toByteArray()).toString()

/** Equal times are decided by the version, so that all phones choose the same one. */
val latestLast = compareBy<Version>({ it.savedAt }, { it.version })

/** The version of each thing that counts, by id. */
fun <V : Version> Collection<V>.latest(): Map<String, V> = groupBy { it.id }.mapValues { (_, versions) -> versions.maxWith(latestLast) }

fun <V : Version> Collection<V>.historyOf(id: String): List<V> = filter { it.id == id }.sortedWith(latestLast)

/**
 * Now, or right after the latest version if this phone's clock is behind or a bank books ahead.
 * Three milliseconds leave room for what another phone knows already: a name that arrived later, and what BeSave decided.
 */
fun Collection<Version>.nextSavedAt(id: String, now: Instant): Instant {
    val latest = filter { it.id == id }.maxOf { it.savedAt }
    return maxOf(now.truncatedTo(ChronoUnit.MILLIS), latest.plusMillis(3))
}
