package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.KINDS_OF_SHOPS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val NONE = "żadne z powyższych"

/** The model gets them in parts of this size. That was measured, so a change needs a new check. */
private const val AT_ONCE = 24

/** Less likely ones are mostly wrong. */
private const val LIKELY = 0.1
private const val MOST = 6

/** Kinds of shops that may belong in a Category called [name], the best first. The list grows with each question. */
fun DecisionModel.kindsOfShopsFor(name: String): Flow<List<String>> = flow {
    val found = mutableListOf<Pair<String, Double>>()
    for (kinds in KINDS_OF_SHOPS.chunked(AT_ONCE)) {
        val probabilities = probabilities("Kategoria wydatków: $name", "Które sklepy lub usługi należą do tej kategorii?", kinds + NONE)
        found += kinds.zip(probabilities).filter { (_, probability) -> probability >= LIKELY }
        emit(found.sortedByDescending { it.second }.take(MOST).map { it.first })
    }
}
