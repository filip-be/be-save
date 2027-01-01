package io.github.filipbe.besave

import io.github.filipbe.besave.banks.suggesting.CODES
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.categories.TextWriter
import java.io.IOException

/** Stands in for the real model, and says what a test tells it to. */
class FakeModel : DecisionModel {
    /** The options that it finds likely, each with its probability. The others share what is left. */
    var likely: (state: String, options: List<String>) -> Map<String, Double> = { _, _ -> emptyMap() }

    /** Knows who belongs in which Category by a part of what it is asked about, and which are Payment Services or accounts of the Users. */
    fun knows(vararg categories: Pair<String, String>, services: Set<String> = emptySet(), own: Set<String> = emptySet(), chance: Double = 0.95) {
        likely = { state, options ->
            fun isAny(of: Set<String>) = of.any { state.contains(it, ignoreCase = true) }
            val answer = when {
                options.any { it.startsWith("Przeniesienie") } -> if (isAny(own)) "Przeniesienie" else options.last()
                options.any { it.startsWith("Platforma") } -> if (isAny(services)) "Platforma" else "Sklep"
                else -> categories.find { (part) -> state.contains(part, ignoreCase = true) }?.second
            }
            options.filter { answer != null && it.startsWith(answer) }.associateWith { chance }
        }
    }

    /** The states and the options of each question so far. */
    val asked = mutableListOf<Pair<String, List<String>>>()

    /** Whether it takes up memory. */
    var isLoaded = false
        private set

    /** Why it does not work. */
    var failure: IOException? = null

    override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> {
        failure?.let { throw it }
        isLoaded = true
        require(options.size <= CODES.size)
        asked += state to options
        val known = likely(state, options)
        val rest = (1 - known.filterKeys { it in options }.values.sum()) / (options.size - known.count { it.key in options }).coerceAtLeast(1)
        return options.map { known[it] ?: rest }
    }

    override suspend fun close() {
        isLoaded = false
    }
}

/** Stands in for Gemini Nano, which most phones do not have. */
class FakeTextWriter : TextWriter {
    var writes: ((prompt: String) -> String)? = null

    override suspend fun isAvailable() = writes != null
    override suspend fun write(prompt: String) = writes!!(prompt)
}
