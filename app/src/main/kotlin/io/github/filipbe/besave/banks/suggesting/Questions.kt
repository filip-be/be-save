package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.kindOfShop
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.OTHER_CATEGORY_ID
import io.github.filipbe.besave.categories.description
import io.github.filipbe.besave.categories.pickableCategories
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.merchants.merchantsIn
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.transactions.Direction

// What BeSave asks the model. The wording was measured with made-up payments, so any change needs a new check.

/** A question about a [state], with what each option means. What the model said is kept under its [id]. */
class Question<T>(val state: String, val text: String, val options: List<Pair<T, String>>, val id: String = idFrom(state, text))

/** What is longer is cut off. The options share their room, but each has at least [ROOM_FOR_EACH], however many there are. */
private const val LONGEST_STATE = 300
private const val LONGEST_OPTIONS = 1_300
private const val ROOM_FOR_EACH = 50

/**
 * What the model makes of a [question], the most likely option first, with the probabilities. It throws an
 * [IllegalArgumentException] if the question is too long, or has more options than the model has [CODES].
 */
suspend fun <T> DecisionModel.answer(question: Question<T>): List<Pair<T, Double>> {
    val options = question.options
    if (options.size < 2) return options.map { (option) -> option to 1.0 }

    suspend fun ask(shortenedBy: Int) = probabilities(
        state = question.state.take(LONGEST_STATE / shortenedBy),
        question = question.text,
        options = options.map { (_, meaning) -> meaning.take(maxOf(LONGEST_OPTIONS / options.size, ROOM_FOR_EACH) / shortenedBy) },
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

/** Whether who got the money sells for many others, or only takes the money for them. */
fun isPaymentService(bankTransaction: BankTransaction) = Question(
    state = describe(bankTransaction, withText = false),
    text = "Kim jest ten odbiorca?",
    options = listOf(
        false to "Sklep, lokal, firma usługowa lub osoba",
        true to "Platforma, na której sprzedaje wielu sprzedawców, np. Allegro",
        true to "Operator płatności internetowych, np. PayU",
    ),
)

/** The Category of an Expense or an Income. */
fun Ledger.categoryOf(bankTransaction: BankTransaction): Question<Category> = when (bankTransaction.direction) {
    Direction.Out -> categoryQuestion(
        // The text of a card payment only repeats the name between numbers.
        state = describe(bankTransaction, withText = !bankTransaction.isByCard || bankTransaction.name.isBlank()),
        text = "Co najpewniej sprzedaje ten odbiorca? Wybierz kategorię wydatku.",
        forIncome = false,
    )
    Direction.In -> categoryQuestion(
        state = describe(bankTransaction, withText = true),
        text = "Do której kategorii przychodów należy ten przelew?",
        forIncome = true,
    )
}

/** The Category of what was bought. It does not say who sold it, because the name of a seller can mislead. */
fun Ledger.categoryOf(items: List<Item>): Question<Category> = categoryQuestion(
    state = items.singleOrNull()?.let { "Kupiony przedmiot: ${it.name}" } ?: items.joinToString("\n", "Kupione przedmioty: ") { "- ${it.name}" },
    text = if (items.size == 1) "Do której kategorii wydatków należy ten przedmiot?" else "Do której kategorii wydatków należą te przedmioty?",
    forIncome = false,
)

/** The starter Category for all the rest would only draw answers away. A new Merchant in a Category does not make the question another one. */
private fun Ledger.categoryQuestion(state: String, text: String, forIncome: Boolean): Question<Category> {
    val categories = pickableCategories(forIncome).values.flatten().filter { it.id != OTHER_CATEGORY_ID }
    val id = idFrom(state, text, categories.map { listOf(it.id, it.name, it.description) })
    return Question(state, text, categories.map { it to meaningOf(it) }, id)
}

/** Without a text, a Category is known by the Merchants in it. */
private fun Ledger.meaningOf(category: Category): String {
    val what = category.description.ifBlank { merchantsIn(category).joinToString { it.name.lowercase() } }
    return if (what.isBlank()) category.name else "${category.name}: $what"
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
