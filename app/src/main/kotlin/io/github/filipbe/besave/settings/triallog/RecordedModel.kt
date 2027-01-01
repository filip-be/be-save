package io.github.filipbe.besave.settings.triallog

import io.github.filipbe.besave.banks.suggesting.DecisionModel

/** Records how long the [model] takes to answer. */
class RecordedModel(private val model: DecisionModel) : DecisionModel by model {
    override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> =
        TrialLog.timed(Work.Question, options.size, chars = state.length + question.length + options.sumOf { it.length }) {
            model.probabilities(state, question, options)
        }
}
