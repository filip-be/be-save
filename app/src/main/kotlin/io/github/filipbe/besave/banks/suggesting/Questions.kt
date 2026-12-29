package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.kindOfShop
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.OTHER_CATEGORY_ID
import io.github.filipbe.besave.categories.description
import io.github.filipbe.besave.categories.pickableCategories
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.sortedMerchants
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.transactions.Direction

// What BeSave asks the model. The wording was measured with made-up payments, so any change needs a new check.

/** A question about a [state], with what each option means. */
class Question<T>(val state: String, val text: String, val options: List<Pair<T, String>>)

/** What the model makes of a [question], the most likely option first, with the probabilities. */
suspend fun <T> DecisionModel.answer(question: Question<T>): List<Pair<T, Double>> {
    // Of more options than the model takes at once, the best of each part meet in a last question.
    val parts = question.options.chunked(LETTERS.length)
    if (parts.size <= 1) return ask(question)
    val best = parts.flatMap { part -> ask(Question(question.state, question.text, part)).take(LETTERS.length / parts.size) }.map { it.first }
    return ask(Question(question.state, question.text, question.options.filter { it.first in best }))
}

/** More than this does not fit into a question. */
private const val LONGEST_STATE = 300
private const val LONGEST_OPTIONS = 1_300

private suspend fun <T> DecisionModel.ask(question: Question<T>): List<Pair<T, Double>> {
    val options = question.options
    if (options.size < 2) return options.map { (option) -> option to 1.0 }

    suspend fun ask(shortenedBy: Int) = probabilities(
        state = question.state.take(LONGEST_STATE / shortenedBy),
        question = question.text,
        options = options.map { (_, meaning) -> meaning.take(LONGEST_OPTIONS / options.size / shortenedBy) },
    )
    val probabilities = try {
        ask(shortenedBy = 1)
    } catch (_: IllegalArgumentException) {
        ask(shortenedBy = 5) // Emojis and rare letters take the model much more space than others.
    }
    return options.zip(probabilities) { (option), probability -> option to probability }.sortedByDescending { it.second }
}

/** Whether money that went out was spent, or money that came in is an Income. If not, the User only moved it. */
fun isSpentOrIncome(bankTransaction: BankTransaction): Question<Boolean> = when (bankTransaction.direction) {
    Direction.Out -> Question(
        state = describe(bankTransaction, withText = true),
        text = if (bankTransaction.isByCard) "Czym jest ta płatność?" else "Czym jest ten przelew?",
        options = listOf(
            false to "Przeniesienie własnych pieniędzy: między własnymi kontami, na oszczędności, wypłata gotówki",
            true to "Wydatek: zapłata za towar, usługę, rachunek albo dla innej osoby",
        ),
    )
    Direction.In -> Question(
        state = describe(bankTransaction, withText = true),
        text = "Czym jest ten przelew?",
        options = listOf(
            false to "Przeniesienie własnych pieniędzy: między własnymi kontami, z oszczędności, wpłata gotówki",
            true to "Przychód: wynagrodzenie, odsetki, sprzedaż albo pieniądze od innej osoby",
        ),
    )
}

/** The Category of an Expense or an Income. What is in the Categories already counts without the Merchant [except]. */
fun Ledger.categoryOf(bankTransaction: BankTransaction, except: Merchant? = null): Question<Category> = when (bankTransaction.direction) {
    Direction.Out -> Question(
        // The text of a card payment only repeats the name between numbers.
        state = describe(bankTransaction, withText = !bankTransaction.isByCard || bankTransaction.name.isBlank()),
        text = "Co najpewniej sprzedaje ten odbiorca? Wybierz kategorię wydatku.",
        options = meanings(forIncome = false, except),
    )
    Direction.In -> Question(
        state = describe(bankTransaction, withText = true),
        text = "Do której kategorii przychodów należy ten przelew?",
        options = meanings(forIncome = true, except),
    )
}

/** The Category of what was bought. It does not say who sold it, because the name of a seller can mislead. */
fun Ledger.categoryOf(items: List<Item>, except: Merchant? = null): Question<Category> = Question(
    state = items.singleOrNull()?.let { "Kupiony przedmiot: ${it.name}" } ?: items.joinToString("\n", "Kupione przedmioty: ") { "- ${it.name}" },
    text = if (items.size == 1) "Do której kategorii wydatków należy ten przedmiot?" else "Do której kategorii wydatków należą te przedmioty?",
    options = meanings(forIncome = false, except),
)

/** Without a text, a Category is known by the Merchants in it. The starter one for all the rest would only draw answers away. */
private fun Ledger.meanings(forIncome: Boolean, except: Merchant?): List<Pair<Category, String>> =
    pickableCategories(forIncome).values.flatten().filter { it.id != OTHER_CATEGORY_ID }.map { category ->
        val merchants = sortedMerchants().filter { it.categoryId == category.id && it.id != except?.id }
        val what = category.description.ifBlank { merchants.joinToString { it.name.lowercase() } }
        category to if (what.isBlank()) category.name else "${category.name}: $what"
    }

/** Banks report no account of the other side for a card payment. */
val BankTransaction.isByCard get() = direction == Direction.Out && otherAccount == null

/** In lowercase, because the model knows shops better that way than in the capitals of the banks. */
private fun describe(bankTransaction: BankTransaction, withText: Boolean): String {
    val (way, otherSide) = when {
        bankTransaction.isByCard -> "Płatność kartą" to "odbiorca"
        bankTransaction.direction == Direction.Out -> "Przelew wychodzący" to "odbiorca"
        else -> "Przelew przychodzący" to "nadawca"
    }
    val name = bankTransaction.name.trim().lowercase()
    val text = bankTransaction.description.replace('\n', ' ').trim().lowercase()
    return listOfNotNull(
        if (name.isEmpty()) way else "$way, $otherSide: $name",
        "Tytuł: $text".takeIf { withText && text.isNotEmpty() },
        kindOfShop(bankTransaction.merchantCategoryCode)?.let { "Rodzaj sklepu: $it" },
    ).joinToString("\n")
}
