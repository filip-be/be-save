package io.github.filipbe.besave.banks.suggesting

/** An amount with two decimals, such as 49,00 or 1 249.00. */
private val PRICE = Regex("""(?<![\d.,])\d[\d ]*[.,]\d{2}(?!\d)""")

/** In some emails, the colour and the number of a product stand between its name and its price. */
private const val LINES_TO_PRICE = 4

/** The lines of an email that can name a product, because a price is in them or follows soon, without that price. */
fun linesWithPrice(text: String): List<String> {
    val lines = text.lines().filter { it.isNotBlank() }
    return lines.mapIndexedNotNull { index, line ->
        val name = PRICE.find(line)?.let { line.take(it.range.first) } ?: line
        val hasPrice = lines.drop(index).take(LINES_TO_PRICE + 1).any(PRICE::containsMatchIn)
        name.trim(' ', '-', '–', ':', '€').takeIf { hasPrice && it.replace("szt", "").count(Char::isLetter) >= 3 } // Not "2 szt. x".
    }
}

/** Whether a [line] from the email of a shop names something that was bought. */
fun isProduct(line: String) = Question(
    state = "Wiersz potwierdzenia zamówienia: $line",
    text = "Czy ten wiersz nazywa kupiony produkt?",
    options = listOf(true to "Tak: konkretny towar", false to "Nie: dostawa, suma, rabat, płatność, ilość, nagłówek lub informacja"),
)
