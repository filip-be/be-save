package io.github.filipbe.besave.banks.suggesting

/** Answers a question by saying how likely each option is. It never writes text of its own. */
interface DecisionModel {
    /** The probabilities of the options, in their order. Together they are 1. */
    suspend fun probabilities(state: String, question: String, options: List<String>): List<Double>

    /** Frees the memory, also for a caller that was cancelled, and returns then like for any other. Another question can take longer after it. */
    suspend fun close()
}
