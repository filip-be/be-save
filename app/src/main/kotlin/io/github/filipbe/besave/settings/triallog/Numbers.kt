package io.github.filipbe.besave.settings.triallog

import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.replace
import java.io.File
import kotlinx.serialization.json.Json

enum class Thing { Payment, Merchant, Category }

/** The id of a starter Category, or "own-1" for the first one that Users added. */
class CategoryCode private constructor(val code: String) {
    companion object {
        fun of(id: String, numbers: Numbers) =
            CategoryCode(if (starterLedger.categoryVersions.any { it.id == id }) id else "own-${numbers.of(Thing.Category, id)}")
    }
}

/** Counts what the log is about, so that it need not name anything. The [file] stays on the phone, and holds no names either. */
class Numbers(private val file: File) {
    private val numbers: MutableMap<String, Int> by lazy { if (file.exists()) Json.decodeFromString(file.readText()) else mutableMapOf() }

    fun of(thing: Thing, key: String): Int {
        val id = "$thing ${idFrom(key)}"
        numbers[id]?.let { return it }
        val next = numbers.keys.count { it.startsWith("$thing ") } + 1
        numbers[id] = next
        replace(file, Json.encodeToString(numbers))
        return next
    }

    fun clear() {
        numbers.clear()
        file.delete()
    }
}
