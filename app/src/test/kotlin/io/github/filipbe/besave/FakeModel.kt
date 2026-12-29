package io.github.filipbe.besave

import io.github.filipbe.besave.banks.suggesting.DecisionModel

/** Stands in for the real model, and says what a test tells it to. */
class FakeModel : DecisionModel {
    /** The options that it finds likely, each with its probability. The others share what is left. */
    var likely: (state: String, options: List<String>) -> Map<String, Double> = { _, _ -> emptyMap() }

    /** The states and the options of each question so far. */
    val asked = mutableListOf<Pair<String, List<String>>>()

    /** Whether it takes up memory. */
    var isLoaded = false
        private set

    override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> {
        isLoaded = true
        asked += state to options
        val known = likely(state, options)
        val rest = (1 - known.filterKeys { it in options }.values.sum()) / (options.size - known.count { it.key in options }).coerceAtLeast(1)
        return options.map { known[it] ?: rest }
    }

    override suspend fun close() {
        isLoaded = false
    }
}
