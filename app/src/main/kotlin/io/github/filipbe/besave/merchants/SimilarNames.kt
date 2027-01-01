package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.ledger.Ledger
import java.text.Normalizer

/** More would be a list to search, not a question. */
private const val MOST_SIMILAR = 3

/** What is left of company forms such as "Sp. z o.o." without their single letters. */
private val COMPANY_FORMS = setOf("sp", "oo", "sa", "sc", "spolka", "ograniczona", "odpowiedzialnoscia", "se", "gmbh", "ltd", "inc")
private val ACCENT = Regex("""\p{Mn}""")
private val APOSTROPHE = Regex("""['’`]""")
private val BETWEEN_WORDS = Regex("""[^\p{L}\p{N}&]+""")

/** The words that tell who it is, without company forms, numbers and accents. */
private fun wordsOf(name: String): List<String> = Normalizer.normalize(name.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
    .replace(ACCENT, "")
    .replace(APOSTROPHE, "")
    .split(BETWEEN_WORDS)
    .filter { word -> word.length > 1 && word.none(Char::isDigit) && word !in COMPANY_FORMS }

/** Whether two names may mean one Merchant: they begin with the same word, or one has all the words of the other. */
fun isSimilarName(one: String, other: String): Boolean = areSimilar(wordsOf(one), wordsOf(other))

private fun areSimilar(words: List<String>, others: List<String>): Boolean {
    if (words.isEmpty() || others.isEmpty()) return false
    return words.first() == others.first() || words.containsAll(others) || others.containsAll(words)
}

/** Those that [name] may be another name of, the most similar first. Only a User can tell. */
fun Ledger.similarMerchants(name: String): List<Merchant> {
    val words = wordsOf(name).toSet()
    val atTheBanks = merchantNames.values.filter { isSimilarName(name, it.name) }.mapNotNull { known -> merchantNamed(known.name)?.let { known.name to it } }
    val called = sortedMerchants().filter { isSimilarName(name, it.name) }.map { it.name to it }
    return (called + atTheBanks)
        .sortedByDescending { (other) -> wordsOf(other).count(words::contains) }
        .map { (_, merchant) -> merchant }
        .distinct()
        .take(MOST_SIMILAR)
}

/** Those of the [names] that may belong to a Merchant that the Users know, or to one of the [new] ones with another name. */
fun Ledger.namesInDoubt(names: Collection<String>, new: Collection<String>): Set<String> {
    val known = merchantNames.values.map { it.name }.filter { merchantNamed(it) != null } + sortedMerchants().map { it.name }
    // Finding the words takes longest, and a whole year of names can wait.
    val wordsOfKnown = known.distinct().map(::wordsOf)
    val wordsOfNew = new.associateWith(::wordsOf)
    return names.filter { name ->
        val words = wordsOfNew[name] ?: wordsOf(name)
        wordsOfKnown.any { areSimilar(words, it) } || wordsOfNew.any { (other, others) -> other != name && areSimilar(words, others) }
    }.toSet()
}
