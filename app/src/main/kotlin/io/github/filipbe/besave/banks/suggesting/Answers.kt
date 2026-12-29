package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.categories.Category
import kotlinx.serialization.Serializable

/** What the model has said, by the ids of the questions. It holds no names, and nothing that a bank wrote. */
@Serializable
data class Answers(
    /** How likely the answer is yes. */
    val yes: Map<String, Double> = emptyMap(),
    /** The three most likely Categories, the best first, or none if the model cannot answer. */
    val categories: Map<String, List<LikelyCategory>> = emptyMap(),
)

@Serializable
data class LikelyCategory(val id: String, val probability: Double)

/** What BeSave asks the model about one Review. Null is what it need not ask, or what the bank says too little for. */
class Questions(
    val isSpentOrIncome: Question<Boolean>? = null,
    val isPaymentService: Question<Boolean>? = null,
    /** Several ways to ask about the Category. The first one counts, and BeSave is sure only if the others agree. */
    val categories: List<Question<Category>> = emptyList(),
) {
    val yesOrNo = listOfNotNull(isSpentOrIncome, isPaymentService)

    /** Whether nothing is left to ask. */
    fun areIn(answers: Answers) = yesOrNo.all { it.id in answers.yes } && categories.all { it.id in answers.categories }
}

/** Without those to other questions, such as from before a Category changed. */
fun Answers.only(questions: List<Questions>): Answers {
    val ids = questions.flatMap { one -> (one.yesOrNo + one.categories).map { it.id } }.toSet()
    return Answers(yes.filterKeys { it in ids }, categories.filterKeys { it in ids })
}

/** These with the next one that is missing, or null if none is. The model cannot answer what is too long for it. */
suspend fun Answers.withNext(questions: Questions, model: DecisionModel): Answers? {
    questions.yesOrNo.find { it.id !in yes }?.let { question ->
        val answers = model.answerOrNull(question)
        return copy(yes = yes + (question.id to (answers?.filter { it.first }?.sumOf { it.second } ?: 0.5)))
    }
    val question = questions.categories.find { it.id !in categories } ?: return null
    val likely = model.answerOrNull(question).orEmpty().take(3).map { (category, probability) -> LikelyCategory(category.id, probability) }
    return copy(categories = categories + (question.id to likely))
}

private suspend fun <T> DecisionModel.answerOrNull(question: Question<T>) = try {
    answer(question)
} catch (_: IllegalArgumentException) {
    null
}
