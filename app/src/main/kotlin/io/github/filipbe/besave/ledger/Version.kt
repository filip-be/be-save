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

fun newId() = UUID.randomUUID().toString()

/** Equal times are decided by the version, so that all phones choose the same one. */
private val latestLast = compareBy<Version>({ it.savedAt }, { it.version })

/** The version of each thing that counts, by id. */
fun <V : Version> Collection<V>.latest(): Map<String, V> = groupBy { it.id }.mapValues { (_, versions) -> versions.maxWith(latestLast) }

fun <V : Version> Collection<V>.historyOf(id: String): List<V> = filter { it.id == id }.sortedWith(latestLast)

/** Now, or right after the latest version if this phone's clock is behind. */
fun Collection<Version>.nextSavedAt(id: String, now: Instant): Instant {
    val latest = filter { it.id == id }.maxOf { it.savedAt }
    return maxOf(now.truncatedTo(ChronoUnit.MILLIS), latest.plusMillis(1))
}
